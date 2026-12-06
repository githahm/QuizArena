package com.quiz.common.model;

import java.io.Serializable;
import java.util.List;

/**
 * Instantané (immuable) de l'état d'une salle de jeu.
 *
 * @param players joueurs ayant rejoint la salle (via RMI)
 * @param connected joueurs dont la connexion TCP de jeu est ouverte
 */
public record RoomInfo(String code,
                       String packId,
                       String packName,
                       String host,
                       List<String> players,
                       List<String> connected,
                       RoomState state,
                       int questionCount,
                       int secondsPerQuestion) implements Serializable {

    public RoomInfo {
        players = List.copyOf(players);
        connected = List.copyOf(connected);
    }
}
