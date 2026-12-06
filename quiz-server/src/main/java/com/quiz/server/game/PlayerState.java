package com.quiz.server.game;

import com.quiz.common.model.PlayerResult;
import com.quiz.common.model.PowerUp;
import com.quiz.server.net.ClientHandler;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;

/**
 * État d'un joueur dans une salle. Toujours manipulé sous le verrou de la {@link GameRoom}.
 */
final class PlayerState {

    final String name;
    ClientHandler handler;           // null tant que la connexion TCP n'est pas ouverte

    int score;
    int streak;
    int bestStreak;
    int correct;
    int answered;
    long totalResponseMs;
    final Set<PowerUp> usedPowerUps = EnumSet.noneOf(PowerUp.class);

    // état de la question en cours
    Integer currentChoice;
    long currentElapsedMs;
    boolean doubleActive;
    final Set<Integer> removedChoices = new HashSet<>();

    PlayerState(String name) {
        this.name = name;
    }

    boolean isConnected() {
        return handler != null;
    }

    void resetRound() {
        currentChoice = null;
        currentElapsedMs = 0;
        doubleActive = false;
        removedChoices.clear();
    }

    PlayerResult toResult(int totalQuestions) {
        long avg = answered == 0 ? 0 : totalResponseMs / answered;
        return new PlayerResult(name, score, correct, answered, totalQuestions, bestStreak, avg);
    }
}
