package com.quiz.server.net;

import com.quiz.common.protocol.GameMessage;
import com.quiz.common.protocol.GameStreams;
import com.quiz.common.rmi.QuizException;
import com.quiz.server.game.GameRoom;
import com.quiz.server.game.RoomManager;
import com.quiz.server.session.SessionManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.EOFException;
import java.io.IOException;
import java.io.InvalidClassException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.Socket;
import java.net.SocketException;
import java.net.SocketTimeoutException;

/**
 * Gère une connexion TCP de jeu (un thread par client).
 * <p>
 * Lecture : boucle bloquante dans ce thread. Écriture : {@link #send} est
 * synchronisée car elle est appelée par le thread de la boucle de jeu
 * et par ce thread (accusés de réception).
 */
public final class ClientHandler implements Runnable {

    private static final Logger LOG = LoggerFactory.getLogger(ClientHandler.class);
    private static final int HELLO_TIMEOUT_MS = 10_000;

    private final Socket socket;
    private final SessionManager sessions;
    private final RoomManager rooms;

    private volatile ObjectOutputStream out;
    private String playerName;
    private GameRoom room;

    ClientHandler(Socket socket, SessionManager sessions, RoomManager rooms) {
        this.socket = socket;
        this.sessions = sessions;
        this.rooms = rooms;
    }

    @Override
    public void run() {
        try (socket) {
            out = GameStreams.output(socket.getOutputStream());
            ObjectInputStream in = GameStreams.input(socket.getInputStream());

            socket.setSoTimeout(HELLO_TIMEOUT_MS);
            if (!handshake(in.readObject())) {
                return;
            }
            socket.setSoTimeout(0);

            while (!socket.isClosed()) {
                Object obj = in.readObject();
                if (!(obj instanceof GameMessage msg)) {
                    continue;
                }
                switch (msg) {
                    case GameMessage.Answer a -> {
                        if (room.submitAnswer(playerName, a.questionIndex(), a.choiceIndex())) {
                            send(new GameMessage.AnswerAck(a.questionIndex(), a.choiceIndex()));
                        }
                    }
                    case GameMessage.UsePowerUp p -> send(room.usePowerUp(playerName, p.questionIndex(), p.powerUp()));
                    case GameMessage.Bye b -> {
                        return;
                    }
                    default -> LOG.debug("Message ignoré de {} : {}", playerName, msg);
                }
            }
        } catch (EOFException | SocketException e) {
            LOG.debug("Connexion fermée : {}", playerName);
        } catch (SocketTimeoutException e) {
            LOG.info("Client {} sans message Hello, connexion fermée", socket.getRemoteSocketAddress());
        } catch (InvalidClassException e) {
            LOG.warn("Objet refusé par le filtre de désérialisation ({}) : {}", socket.getRemoteSocketAddress(), e.getMessage());
        } catch (IOException | ClassNotFoundException e) {
            LOG.warn("Erreur sur la connexion de {} : {}", playerName, e.toString());
        } finally {
            if (room != null) {
                room.detach(playerName, this);
                LOG.info("{} déconnecté du jeu (salle {})", playerName, room.code());
            }
        }
    }

    private boolean handshake(Object first) {
        if (!(first instanceof GameMessage.Hello hello)) {
            send(new GameMessage.ErrorMsg("Protocole : Hello attendu."));
            return false;
        }
        try {
            String name = sessions.require(hello.token());
            GameRoom target = rooms.get(hello.roomCode());
            target.attach(name, this);
            playerName = name;
            room = target;
        } catch (QuizException e) {
            send(new GameMessage.ErrorMsg(e.getMessage()));
            return false;
        }
        LOG.info("{} connecté au jeu (salle {}) depuis {}", playerName, room.code(), socket.getRemoteSocketAddress());
        send(new GameMessage.Welcome(room.snapshot()));
        room.broadcastRoomUpdate();
        return true;
    }

    /** Envoi thread-safe ; renvoie {@code false} (et ferme) si le client est injoignable. */
    public synchronized boolean send(GameMessage message) {
        if (out == null || socket.isClosed()) {
            return false;
        }
        try {
            out.writeObject(message);
            out.reset();   // évite que le flux ne renvoie une référence vers un ancien objet en cache
            out.flush();
            return true;
        } catch (IOException e) {
            close();
            return false;
        }
    }

    public void close() {
        try {
            socket.close();
        } catch (IOException ignored) {
            // déjà fermé
        }
    }
}
