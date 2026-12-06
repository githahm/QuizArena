package com.quiz.common.rmi;

import java.io.Serial;

/**
 * Erreur métier renvoyée au client par le service RMI (pseudo pris, salle introuvable...).
 */
public class QuizException extends Exception {

    @Serial
    private static final long serialVersionUID = 1L;

    public QuizException(String message) {
        super(message);
    }
}
