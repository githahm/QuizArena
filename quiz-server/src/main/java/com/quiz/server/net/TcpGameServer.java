package com.quiz.server.net;

import com.quiz.server.game.RoomManager;
import com.quiz.server.session.SessionManager;
import com.quiz.server.util.NamedThreadFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Serveur TCP du jeu temps réel : accepte les connexions et confie chacune
 * à un {@link ClientHandler} exécuté dans un pool de threads (plusieurs clients simultanés).
 */
public final class TcpGameServer implements AutoCloseable {

    private static final Logger LOG = LoggerFactory.getLogger(TcpGameServer.class);

    private final int port;
    private final SessionManager sessions;
    private final RoomManager rooms;
    private final ExecutorService clientPool = Executors.newCachedThreadPool(new NamedThreadFactory("tcp-client"));
    private ServerSocket serverSocket;

    public TcpGameServer(int port, SessionManager sessions, RoomManager rooms) {
        this.port = port;
        this.sessions = sessions;
        this.rooms = rooms;
    }

    public void start() throws IOException {
        serverSocket = new ServerSocket(port);
        Thread acceptor = new Thread(this::acceptLoop, "tcp-accept");
        acceptor.setDaemon(true);
        acceptor.start();
        LOG.info("Serveur de jeu TCP en écoute sur le port {}", port);
    }

    private void acceptLoop() {
        while (!serverSocket.isClosed()) {
            try {
                Socket socket = serverSocket.accept();
                socket.setTcpNoDelay(true); // petits messages, latence prioritaire
                clientPool.execute(new ClientHandler(socket, sessions, rooms));
            } catch (IOException e) {
                if (!serverSocket.isClosed()) {
                    LOG.warn("Erreur d'acceptation : {}", e.getMessage());
                }
            }
        }
    }

    public int port() {
        return port;
    }

    @Override
    public void close() {
        try {
            if (serverSocket != null) {
                serverSocket.close();
            }
        } catch (IOException ignored) {
            // arrêt
        }
        clientPool.shutdownNow();
    }
}
