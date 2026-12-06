package com.quiz.server.game;

import com.quiz.common.jms.JmsNames;
import com.quiz.common.model.PlayerResult;
import com.quiz.common.model.PowerUp;
import com.quiz.common.model.RoomInfo;
import com.quiz.common.model.RoomState;
import com.quiz.common.protocol.GameMessage;
import com.quiz.common.rmi.QuizException;
import com.quiz.server.data.PackData;
import com.quiz.server.data.QuestionData;
import com.quiz.server.jms.JmsPublisher;
import com.quiz.server.net.ClientHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;

/**
 * Une salle de jeu et sa boucle de partie.
 * <p>
 * Concurrence : l'état est protégé par le moniteur de l'objet ({@code synchronized}).
 * La boucle de jeu tourne dans son propre thread et attend les réponses avec
 * {@code wait()} ; chaque réponse reçue par un thread client fait un {@code notifyAll()}.
 * Les envois réseau se font toujours <em>hors</em> verrou, pour qu'un client lent
 * ne bloque pas la salle.
 */
public final class GameRoom {

    private static final Logger LOG = LoggerFactory.getLogger(GameRoom.class);

    public static final int MAX_PLAYERS = 12;
    private static final int COUNTDOWN_SECONDS = 3;
    private static final long REVEAL_PAUSE_MS = 4_000;
    /** Tolérance pour la latence réseau en fin de chrono. */
    private static final long NETWORK_GRACE_MS = 400;

    private final String code;
    private final PackData pack;
    private final int questionCount;
    private final int secondsPerQuestion;
    private final JmsPublisher jms;
    private final HallOfFame hallOfFame;
    private final Random random = new Random();

    // --- état protégé par "this"
    private final Map<String, PlayerState> players = new LinkedHashMap<>();
    private String host;
    private RoomState state = RoomState.WAITING;
    private List<RoundQuestion> rounds = List.of();
    private int currentIndex = -1;
    private long questionStartNanos;
    private boolean acceptingAnswers;
    private long lastActivity = System.currentTimeMillis();

    GameRoom(String code, PackData pack, String host, int questionCount, int secondsPerQuestion,
             JmsPublisher jms, HallOfFame hallOfFame) {
        this.code = code;
        this.pack = pack;
        this.host = host;
        this.questionCount = questionCount;
        this.secondsPerQuestion = secondsPerQuestion;
        this.jms = jms;
        this.hallOfFame = hallOfFame;
    }

    public String code() {
        return code;
    }

    // ================================================================ lobby (appels RMI)

    public void addPlayer(String name) throws QuizException {
        synchronized (this) {
            if (players.containsKey(name)) {
                return;
            }
            if (state != RoomState.WAITING) {
                throw new QuizException("La partie de la salle " + code + " a déjà commencé.");
            }
            if (players.size() >= MAX_PLAYERS) {
                throw new QuizException("La salle " + code + " est pleine.");
            }
            players.put(name, new PlayerState(name));
            touch();
        }
        jms.publishEvent(code, JmsNames.EVT_PLAYER_JOINED, name + " a rejoint la salle");
        broadcastRoomUpdate();
    }

    public void removePlayer(String name) {
        ClientHandler handler;
        synchronized (this) {
            PlayerState ps = players.remove(name);
            if (ps == null) {
                return;
            }
            handler = ps.handler;
            if (name.equals(host) && !players.isEmpty()) {
                host = players.keySet().iterator().next(); // l'hôte suivant prend la main
            }
            if (players.isEmpty()) {
                state = RoomState.FINISHED;
            }
            touch();
            notifyAll(); // la boucle de jeu ne doit plus attendre ce joueur
        }
        if (handler != null) {
            handler.close();
        }
        jms.publishEvent(code, JmsNames.EVT_PLAYER_LEFT, name + " a quitté la salle");
        broadcastRoomUpdate();
    }

    public void start(String requester, Executor executor) throws QuizException {
        synchronized (this) {
            if (!requester.equals(host)) {
                throw new QuizException("Seul l'hôte (" + host + ") peut lancer la partie.");
            }
            if (state != RoomState.WAITING) {
                throw new QuizException("La partie a déjà été lancée.");
            }
            // les joueurs sans connexion de jeu ouverte sont retirés
            players.values().removeIf(p -> !p.isConnected());
            if (players.isEmpty()) {
                throw new QuizException("Aucun joueur connecté au serveur de jeu.");
            }
            rounds = pickQuestions();
            state = RoomState.RUNNING;
            touch();
        }
        LOG.info("Salle {} : partie lancée ({} questions, pack {})", code, rounds.size(), pack.name());
        jms.publishEvent(code, JmsNames.EVT_GAME_STARTED, "La partie commence ! Pack : " + pack.name());
        broadcastRoomUpdate();
        executor.execute(this::runGame);
    }

    private List<RoundQuestion> pickQuestions() {
        List<QuestionData> pool = new ArrayList<>(pack.questions());
        Collections.shuffle(pool, random);
        return pool.subList(0, Math.min(questionCount, pool.size())).stream()
                .map(q -> RoundQuestion.shuffled(q, pack.name(), random))
                .toList();
    }

    // ================================================================ connexion TCP

    public void attach(String name, ClientHandler handler) throws QuizException {
        ClientHandler previous;
        synchronized (this) {
            PlayerState ps = players.get(name);
            if (ps == null) {
                throw new QuizException("Vous n'avez pas rejoint la salle " + code + ".");
            }
            previous = ps.handler;
            ps.handler = handler;
            touch();
        }
        if (previous != null && previous != handler) {
            previous.close(); // une seule connexion de jeu par joueur
        }
    }

    public void detach(String name, ClientHandler handler) {
        synchronized (this) {
            PlayerState ps = players.get(name);
            if (ps == null || ps.handler != handler) {
                return;
            }
            ps.handler = null;
            notifyAll();
        }
        broadcastRoomUpdate();
    }

    // ================================================================ actions de jeu (threads clients)

    /** @return {@code true} si la réponse est acceptée */
    public synchronized boolean submitAnswer(String name, int questionIndex, int choice) {
        PlayerState ps = players.get(name);
        if (ps == null || !acceptingAnswers || questionIndex != currentIndex || ps.currentChoice != null) {
            return false;
        }
        if (choice < 0 || choice >= rounds.get(currentIndex).choices().size() || ps.removedChoices.contains(choice)) {
            return false;
        }
        ps.currentChoice = choice;
        ps.currentElapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - questionStartNanos);
        notifyAll(); // réveille la boucle de jeu : peut-être que tout le monde a répondu
        return true;
    }

    public synchronized GameMessage usePowerUp(String name, int questionIndex, PowerUp powerUp) {
        PlayerState ps = players.get(name);
        if (ps == null || !acceptingAnswers || questionIndex != currentIndex || ps.currentChoice != null) {
            return new GameMessage.ErrorMsg("Bonus utilisable uniquement avant de répondre.");
        }
        if (!ps.usedPowerUps.add(powerUp)) {
            return new GameMessage.ErrorMsg("Bonus " + powerUp.label() + " déjà utilisé.");
        }
        return switch (powerUp) {
            case FIFTY_FIFTY -> {
                RoundQuestion q = rounds.get(currentIndex);
                List<Integer> wrong = new ArrayList<>();
                for (int i = 0; i < q.choices().size(); i++) {
                    if (i != q.correctIndex()) {
                        wrong.add(i);
                    }
                }
                Collections.shuffle(wrong, random);
                List<Integer> removed = List.copyOf(wrong.subList(0, 2));
                ps.removedChoices.addAll(removed);
                yield new GameMessage.FiftyFifty(questionIndex, removed);
            }
            case DOUBLE_POINTS -> {
                ps.doubleActive = true;
                yield new GameMessage.PowerUpActivated(powerUp);
            }
        };
    }

    // ================================================================ boucle de jeu (thread dédié)

    private void runGame() {
        Thread.currentThread().setName("game-" + code);
        try {
            broadcast(new GameMessage.GameStarting(COUNTDOWN_SECONDS, rounds.size()));
            Thread.sleep(COUNTDOWN_SECONDS * 1000L);
            for (int i = 0; i < rounds.size(); i++) {
                if (!hasConnectedPlayers()) {
                    LOG.info("Salle {} : plus aucun joueur connecté, partie interrompue", code);
                    return;
                }
                playRound(i);
            }
            finishGame();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (RuntimeException e) {
            LOG.error("Salle {} : erreur dans la boucle de jeu", code, e);
            broadcast(new GameMessage.ErrorMsg("Erreur serveur, partie interrompue."));
        } finally {
            synchronized (this) {
                state = RoomState.FINISHED;
                acceptingAnswers = false;
                touch();
            }
        }
    }

    private void playRound(int index) throws InterruptedException {
        RoundQuestion question = rounds.get(index);
        long limitMs = secondsPerQuestion * 1000L;

        synchronized (this) {
            currentIndex = index;
            players.values().forEach(PlayerState::resetRound);
            questionStartNanos = System.nanoTime();
            acceptingAnswers = true;
        }
        broadcast(question.toMessage(index, rounds.size(), secondsPerQuestion));

        Map<ClientHandler, GameMessage.Reveal> reveals = new HashMap<>();
        Map<String, Integer> scores = new LinkedHashMap<>();
        List<String> streaks = new ArrayList<>();

        synchronized (this) {
            long deadline = questionStartNanos + TimeUnit.MILLISECONDS.toNanos(limitMs + NETWORK_GRACE_MS);
            while (!everyoneAnswered()) {
                long remainingMs = TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime());
                if (remainingMs <= 0) {
                    break;
                }
                wait(remainingMs);
            }
            acceptingAnswers = false;

            for (PlayerState ps : players.values()) {
                boolean answered = ps.currentChoice != null;
                boolean correct = answered && ps.currentChoice == question.correctIndex();
                if (answered) {
                    ps.answered++;
                    ps.totalResponseMs += ps.currentElapsedMs;
                }
                if (correct) {
                    ps.correct++;
                    ps.streak++;
                    ps.bestStreak = Math.max(ps.bestStreak, ps.streak);
                    if (ps.streak == Scoring.STREAK_THRESHOLD || ps.streak == 5 || ps.streak == 10) {
                        streaks.add(ps.name + " enchaîne " + ps.streak + " bonnes réponses !");
                    }
                } else {
                    ps.streak = 0;
                }
                int gained = Scoring.points(correct, ps.currentElapsedMs, limitMs, ps.streak, ps.doubleActive);
                ps.score += gained;
                scores.put(ps.name, ps.score);
                if (ps.handler != null) {
                    reveals.put(ps.handler, new GameMessage.Reveal(index, question.correctIndex(),
                            question.explanation(), correct, gained, ps.streak, ps.score));
                }
            }
        }

        reveals.forEach(ClientHandler::send);
        jms.publishLeaderboard(code, scores);
        streaks.forEach(msg -> jms.publishEvent(code, JmsNames.EVT_STREAK, msg));
        Thread.sleep(REVEAL_PAUSE_MS);
    }

    private void finishGame() {
        List<PlayerResult> ranking;
        synchronized (this) {
            ranking = players.values().stream()
                    .map(p -> p.toResult(rounds.size()))
                    .sorted(Comparator.comparingInt(PlayerResult::score).reversed())
                    .toList();
        }
        broadcast(new GameMessage.GameOver(ranking));
        ranking.forEach(r -> hallOfFame.record(r.name(), r.score(), pack.name()));
        if (!ranking.isEmpty()) {
            PlayerResult winner = ranking.get(0);
            jms.publishEvent(code, JmsNames.EVT_GAME_OVER,
                    "Partie terminée ! Victoire de " + winner.name() + " avec " + winner.score() + " points");
        }
        LOG.info("Salle {} : partie terminée", code);
    }

    // ================================================================ utilitaires

    private boolean everyoneAnswered() {
        return players.values().stream()
                .filter(PlayerState::isConnected)
                .allMatch(p -> p.currentChoice != null);
    }

    private synchronized boolean hasConnectedPlayers() {
        return players.values().stream().anyMatch(PlayerState::isConnected);
    }

    private void touch() {
        lastActivity = System.currentTimeMillis();
    }

    synchronized long lastActivity() {
        return lastActivity;
    }

    public synchronized RoomState state() {
        return state;
    }

    public synchronized RoomInfo snapshot() {
        List<String> names = List.copyOf(players.keySet());
        List<String> connected = players.values().stream()
                .filter(PlayerState::isConnected).map(p -> p.name).toList();
        return new RoomInfo(code, pack.id(), pack.name(), host, names, connected, state,
                Math.min(questionCount, pack.questions().size()), secondsPerQuestion);
    }

    private synchronized List<ClientHandler> handlers() {
        return players.values().stream()
                .filter(PlayerState::isConnected).map(p -> p.handler).toList();
    }

    public void broadcastRoomUpdate() {
        broadcast(new GameMessage.RoomUpdate(snapshot()));
    }

    /** Envoi hors verrou à tous les joueurs connectés. */
    private void broadcast(GameMessage message) {
        for (ClientHandler h : handlers()) {
            h.send(message);
        }
    }
}
