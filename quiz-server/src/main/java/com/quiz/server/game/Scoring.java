package com.quiz.server.game;

/**
 * Règles de calcul des points.
 * <ul>
 *   <li>Bonne réponse : 500 points + jusqu'à 500 points de bonus de rapidité.</li>
 *   <li>Série de 3 bonnes réponses ou plus : x1.5.</li>
 *   <li>Bonus « x2 » activé : x2.</li>
 *   <li>Mauvaise réponse ou pas de réponse : 0 et la série retombe à 0.</li>
 * </ul>
 */
public final class Scoring {

    public static final int BASE_POINTS = 500;
    public static final int MAX_SPEED_BONUS = 500;
    public static final int STREAK_THRESHOLD = 3;

    private Scoring() {
    }

    public static int points(boolean correct, long elapsedMs, long limitMs, int streakAfter, boolean doubled) {
        if (!correct) {
            return 0;
        }
        double remaining = Math.max(0, limitMs - elapsedMs) / (double) limitMs;
        double points = BASE_POINTS + MAX_SPEED_BONUS * remaining;
        if (streakAfter >= STREAK_THRESHOLD) {
            points *= 1.5;
        }
        if (doubled) {
            points *= 2;
        }
        return (int) Math.round(points);
    }
}
