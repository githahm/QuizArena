package com.quiz.client.net;

import com.quiz.common.protocol.GameMessage;
import com.quiz.common.protocol.GameStreams;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.function.Consumer;

/**
 * Canal TCP temps réel vers le serveur de jeu. Un thread démon lit en continu
 * les messages du serveur ; l'envoi est synchronisé.
 * <p>
 * Les callbacks sont appelés sur le thread de lecture : c'est à l'appelant
 * de repasser sur le thread JavaFX.
 */
public final class GameConnection implements AutoCloseable {

    private static final int CONNECT_TIMEOUT_MS = 5_000;

    private final Socket socket = new Socket();
    private ObjectOutputStream out;
    private volatile boolean closing;

    public void connect(String host, int port, String token, String roomCode,
                        Consumer<GameMessage> onMessage, Consumer<Exception> onClosed) throws IOException {
        socket.connect(new InetSocketAddress(host, port), CONNECT_TIMEOUT_MS);
        socket.setTcpNoDelay(true);
        out = GameStreams.output(socket.getOutputStream());
        ObjectInputStream in = GameStreams.input(socket.getInputStream());
        send(new GameMessage.Hello(token, roomCode));

        Thread reader = new Thread(() -> {
            try {
                while (!closing) {
                    Object obj = in.readObject();
                    if (obj instanceof GameMessage msg) {
                        onMessage.accept(msg);
                    }
                }
            } catch (IOException | ClassNotFoundException e) {
                if (!closing) {
                    onClosed.accept(e);
                }
            }
        }, "game-reader");
        reader.setDaemon(true);
        reader.start();
    }

    public synchronized void send(GameMessage message) {
        if (out == null || socket.isClosed()) {
            return;
        }
        try {
            out.writeObject(message);
            out.reset();
            out.flush();
        } catch (IOException e) {
            close();
        }
    }

    @Override
    public void close() {
        if (closing) {
            return;
        }
        send(new GameMessage.Bye());
        closing = true;
        try {
            socket.close();
        } catch (IOException ignored) {
            // déjà fermé
        }
    }
}
