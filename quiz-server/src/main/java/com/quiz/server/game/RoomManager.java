package com.quiz.server.game;

import com.quiz.common.model.RoomInfo;
import com.quiz.common.model.RoomState;
import com.quiz.common.rmi.QuizException;
import com.quiz.server.data.PackData;
import com.quiz.server.data.PackRepository;
import com.quiz.server.jms.JmsPublisher;
import com.quiz.server.util.NamedThreadFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.security.SecureRandom;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/** Création, recherche et nettoyage des salles de jeu. */
public final class RoomManager implements AutoCloseable {

    private static final Logger LOG = LoggerFactory.getLogger(RoomManager.class);
    private static final String CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"; // sans 0/O, 1/I
    private static final long IDLE_ROOM_TTL_MS = TimeUnit.MINUTES.toMillis(10);

    public static final int MIN_QUESTIONS = 3;
    public static final int MIN_SECONDS = 5;
    public static final int MAX_SECONDS = 60;

    private final Map<String, GameRoom> rooms = new ConcurrentHashMap<>();
    private final PackRepository packs;
    private final JmsPublisher jms;
    private final HallOfFame hallOfFame;
    private final SecureRandom random = new SecureRandom();
    private final ExecutorService gameLoops = Executors.newCachedThreadPool(new NamedThreadFactory("game"));
    private final ScheduledExecutorService janitor =
            Executors.newSingleThreadScheduledExecutor(new NamedThreadFactory("room-janitor"));

    public RoomManager(PackRepository packs, JmsPublisher jms, HallOfFame hallOfFame) {
        this.packs = packs;
        this.jms = jms;
        this.hallOfFame = hallOfFame;
        janitor.scheduleAtFixedRate(this::cleanup, 1, 1, TimeUnit.MINUTES);
    }

    public GameRoom create(String host, String packId, int questionCount, int seconds) throws QuizException {
        PackData pack = packs.find(packId)
                .orElseThrow(() -> new QuizException("Pack inconnu : " + packId));
        int count = Math.max(MIN_QUESTIONS, Math.min(questionCount, pack.questions().size()));
        int secs = Math.max(MIN_SECONDS, Math.min(seconds, MAX_SECONDS));
        while (true) {
            String code = newCode();
            GameRoom room = new GameRoom(code, pack, host, count, secs, jms, hallOfFame);
            if (rooms.putIfAbsent(code, room) == null) {
                LOG.info("Salle {} créée par {} (pack {}, {} questions, {} s)", code, host, pack.name(), count, secs);
                return room;
            }
        }
    }

    public GameRoom get(String code) throws QuizException {
        GameRoom room = code == null ? null : rooms.get(code.strip().toUpperCase(Locale.ROOT));
        if (room == null) {
            throw new QuizException("Salle introuvable : " + code);
        }
        return room;
    }

    public void start(GameRoom room, String requester) throws QuizException {
        room.start(requester, gameLoops);
    }

    public List<RoomInfo> openRooms() {
        return rooms.values().stream()
                .filter(r -> r.state() == RoomState.WAITING)
                .map(GameRoom::snapshot)
                .toList();
    }

    /** Retire un joueur de toutes les salles (déconnexion RMI). */
    public void removeEverywhere(String name) {
        rooms.values().forEach(r -> r.removePlayer(name));
    }

    private String newCode() {
        StringBuilder sb = new StringBuilder(4);
        for (int i = 0; i < 4; i++) {
            sb.append(CODE_ALPHABET.charAt(random.nextInt(CODE_ALPHABET.length())));
        }
        return sb.toString();
    }

    private void cleanup() {
        long now = System.currentTimeMillis();
        rooms.values().removeIf(r -> {
            boolean stale = r.state() == RoomState.FINISHED || now - r.lastActivity() > IDLE_ROOM_TTL_MS;
            boolean expired = stale && now - r.lastActivity() > TimeUnit.MINUTES.toMillis(2);
            if (expired) {
                LOG.info("Salle {} supprimée (inactive)", r.code());
            }
            return expired && r.state() != RoomState.RUNNING;
        });
    }

    @Override
    public void close() {
        janitor.shutdownNow();
        gameLoops.shutdownNow();
    }
}
