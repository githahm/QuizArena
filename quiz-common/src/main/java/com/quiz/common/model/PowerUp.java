package com.quiz.common.model;

/**
 * Bonus utilisables une seule fois par partie.
 */
public enum PowerUp {
    /** Retire deux mauvaises réponses. */
    FIFTY_FIFTY("50/50"),
    /** Double les points de la question en cours. */
    DOUBLE_POINTS("x2");

    private final String label;

    PowerUp(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
