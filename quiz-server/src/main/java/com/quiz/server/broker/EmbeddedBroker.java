package com.quiz.server.broker;

import org.apache.activemq.broker.BrokerService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;

/**
 * Broker ActiveMQ embarqué dans le serveur, pour pouvoir lancer le projet
 * sans installer de broker. Si un broker écoute déjà sur le port
 * (ex. conteneur Docker), on l'utilise au lieu d'en démarrer un.
 */
public final class EmbeddedBroker {

    private static final Logger LOG = LoggerFactory.getLogger(EmbeddedBroker.class);

    private EmbeddedBroker() {
    }

    /** @return le broker démarré, ou {@code null} si un broker externe est déjà actif */
    public static BrokerService startIfNeeded(int port) throws Exception {
        if (isListening(port)) {
            LOG.info("Un broker JMS écoute déjà sur le port {} : il sera utilisé.", port);
            return null;
        }
        BrokerService broker = new BrokerService();
        broker.setBrokerName("quiz-broker");
        broker.setPersistent(false);   // événements de jeu éphémères : pas de stockage disque
        broker.setUseJmx(false);
        broker.setUseShutdownHook(false);
        broker.addConnector("tcp://0.0.0.0:" + port);
        broker.start();
        broker.waitUntilStarted();
        LOG.info("Broker ActiveMQ embarqué démarré sur tcp://0.0.0.0:{}", port);
        return broker;
    }

    private static boolean isListening(int port) {
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress("localhost", port), 300);
            return true;
        } catch (IOException e) {
            return false;
        }
    }
}
