package com.quiz.client.ui;

import com.quiz.common.rmi.QuizException;
import javafx.application.Platform;

import java.rmi.ConnectException;
import java.rmi.RemoteException;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * Exécute les appels réseau (RMI, connexions) hors du thread JavaFX pour ne
 * jamais figer l'interface, puis renvoie le résultat sur le thread JavaFX.
 */
public final class Async {

    private static final ExecutorService POOL = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "async-io");
        t.setDaemon(true);
        return t;
    });

    private Async() {
    }

    public static <T> void run(Callable<T> task, Consumer<T> onSuccess, Consumer<String> onError) {
        POOL.execute(() -> {
            try {
                T result = task.call();
                Platform.runLater(() -> onSuccess.accept(result));
            } catch (Exception e) {
                String message = describe(e);
                Platform.runLater(() -> onError.accept(message));
            }
        });
    }

    public static void run(ThrowingRunnable task, Consumer<String> onError) {
        run(() -> {
            task.run();
            return null;
        }, ignored -> { }, onError);
    }

    /** Message lisible pour l'utilisateur. */
    public static String describe(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof QuizException) {
                return t.getMessage();
            }
            if (t instanceof ConnectException || t instanceof java.net.ConnectException
                    || t instanceof java.net.UnknownHostException || t instanceof RemoteException) {
                return "Serveur injoignable. Vérifiez l'adresse et que le serveur est lancé.";
            }
        }
        return e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
    }

    @FunctionalInterface
    public interface ThrowingRunnable {
        void run() throws Exception;
    }
}
