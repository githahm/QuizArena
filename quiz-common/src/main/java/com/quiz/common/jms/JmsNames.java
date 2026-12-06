package com.quiz.common.jms;

/**
 * Noms partagés pour la messagerie JMS.
 * <p>
 * Les destinations sont résolues par JNDI (voir {@code jndi.properties}) : le code
 * ne manipule que des noms logiques, la configuration physique (URL du broker,
 * nom réel des topics) reste externe.
 */
public final class JmsNames {

    // Noms JNDI
    public static final String CONNECTION_FACTORY = "ConnectionFactory";
    public static final String TOPIC_CHAT = "chat";
    public static final String TOPIC_EVENTS = "events";
    public static final String TOPIC_LEADERBOARD = "leaderboard";

    // Propriétés de message (utilisées par les sélecteurs JMS)
    public static final String PROP_ROOM = "room";
    public static final String PROP_FROM = "from";
    public static final String PROP_TYPE = "type";

    // Types d'événements
    public static final String EVT_PLAYER_JOINED = "PLAYER_JOINED";
    public static final String EVT_PLAYER_LEFT = "PLAYER_LEFT";
    public static final String EVT_GAME_STARTED = "GAME_STARTED";
    public static final String EVT_STREAK = "STREAK";
    public static final String EVT_GAME_OVER = "GAME_OVER";

    public static final int DEFAULT_BROKER_PORT = 61616;
    public static final int DEFAULT_RMI_PORT = 1099;
    public static final int DEFAULT_GAME_PORT = 5000;

    private JmsNames() {
    }

    /** Sélecteur JMS limitant la réception aux messages d'une salle. */
    public static String roomSelector(String roomCode) {
        // les codes de salle sont générés par le serveur (lettres/chiffres), pas d'injection possible
        return PROP_ROOM + " = '" + roomCode.replaceAll("[^A-Z0-9]", "") + "'";
    }
}
