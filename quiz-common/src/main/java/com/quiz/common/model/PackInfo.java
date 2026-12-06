package com.quiz.common.model;

import java.io.Serializable;

/**
 * Description d'un pack de questions (sans les questions), envoyée au client via RMI.
 */
public record PackInfo(String id,
                       String name,
                       String description,
                       String icon,
                       String category,
                       int questionCount) implements Serializable {
}
