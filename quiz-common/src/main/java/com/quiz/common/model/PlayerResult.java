package com.quiz.common.model;

import java.io.Serializable;

/**
 * Résultat final (ou intermédiaire) d'un joueur dans une partie.
 */
public record PlayerResult(String name,
                           int score,
                           int correct,
                           int answered,
                           int totalQuestions,
                           int bestStreak,
                           long avgResponseMs) implements Serializable {

    public int accuracyPercent() {
        return totalQuestions == 0 ? 0 : Math.round(100f * correct / totalQuestions);
    }
}
