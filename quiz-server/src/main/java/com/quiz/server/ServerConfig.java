package com.quiz.server;

import com.quiz.common.jms.JmsNames;

/**
 * Paramètres de lancement du serveur, lus depuis la ligne de commande :
 * <pre>
 *   --host=192.168.1.10        adresse annoncée aux clients RMI (défaut : localhost)
 *   --rmi-port=1099            port du registre RMI
 *   --game-port=5000           port TCP du serveur de jeu
 *   --broker-port=61616        port du broker JMS embarqué
 *   --broker=tcp://h:61616     utiliser un broker externe (désactive le broker embarqué)
 * </pre>
 */
public record ServerConfig(String host,
                           int rmiPort,
                           int gamePort,
                           int brokerPort,
                           String externalBrokerUrl) {

    public static ServerConfig fromArgs(String[] args) {
        String host = "localhost";
        int rmiPort = JmsNames.DEFAULT_RMI_PORT;
        int gamePort = JmsNames.DEFAULT_GAME_PORT;
        int brokerPort = JmsNames.DEFAULT_BROKER_PORT;
        String broker = null;

        for (String arg : args) {
            String[] kv = arg.split("=", 2);
            if (kv.length != 2) {
                throw new IllegalArgumentException("Argument invalide : " + arg);
            }
            switch (kv[0]) {
                case "--host" -> host = kv[1];
                case "--rmi-port" -> rmiPort = Integer.parseInt(kv[1]);
                case "--game-port" -> gamePort = Integer.parseInt(kv[1]);
                case "--broker-port" -> brokerPort = Integer.parseInt(kv[1]);
                case "--broker" -> broker = kv[1];
                default -> throw new IllegalArgumentException("Option inconnue : " + kv[0]);
            }
        }
        return new ServerConfig(host, rmiPort, gamePort, brokerPort, broker);
    }

    public boolean useEmbeddedBroker() {
        return externalBrokerUrl == null;
    }

    public String brokerUrl() {
        return useEmbeddedBroker() ? "tcp://localhost:" + brokerPort : externalBrokerUrl;
    }
}
