package com.quiz.client;

/**
 * Point d'entrée « classique » : nécessaire pour lancer JavaFX depuis un jar
 * exécutable (la classe principale ne doit pas hériter d'Application).
 */
public final class ClientLauncher {

    private ClientLauncher() {
    }

    public static void main(String[] args) {
        QuizApp.main(args);
    }
}
