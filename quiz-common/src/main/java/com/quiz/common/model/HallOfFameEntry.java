package com.quiz.common.model;

import java.io.Serializable;

/**
 * Meilleur score enregistré sur le serveur (classement global).
 */
public record HallOfFameEntry(String name,
                              int score,
                              String packName,
                              long timestamp) implements Serializable {
}
