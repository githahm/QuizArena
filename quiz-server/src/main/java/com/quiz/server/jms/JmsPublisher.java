package com.quiz.server.jms;

import com.quiz.common.jms.JmsNames;
import com.quiz.common.jms.JndiConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jms.Connection;
import javax.jms.ConnectionFactory;
import javax.jms.DeliveryMode;
import javax.jms.JMSException;
import javax.jms.MapMessage;
import javax.jms.MessageProducer;
import javax.jms.Session;
import javax.jms.TextMessage;
import javax.jms.Topic;
import javax.naming.Context;
import javax.naming.InitialContext;
import javax.naming.NamingException;
import java.util.Map;

/**
 * Publication JMS (Publisher/Subscriber) des événements de jeu.
 * <p>
 * La {@link ConnectionFactory} et les {@link Topic}s sont obtenus par <b>lookup JNDI</b>.
 * Chaque message porte la propriété {@code room}, ce qui permet aux clients de
 * filtrer avec un sélecteur JMS pour ne recevoir que leur salle.
 * <p>
 * Une {@link Session} JMS n'est pas thread-safe : les méthodes d'envoi sont synchronisées.
 * Une panne du broker n'interrompt jamais la partie (les erreurs sont seulement journalisées).
 */
public final class JmsPublisher implements AutoCloseable {

    private static final Logger LOG = LoggerFactory.getLogger(JmsPublisher.class);
    private static final long TIME_TO_LIVE_MS = 60_000;

    private final Connection connection;
    private final Session session;
    private final MessageProducer eventsProducer;
    private final MessageProducer leaderboardProducer;

    public JmsPublisher(String brokerUrl) throws NamingException, JMSException {
        Context ctx = new InitialContext(JndiConfig.load(brokerUrl));
        try {
            ConnectionFactory factory = (ConnectionFactory) ctx.lookup(JmsNames.CONNECTION_FACTORY);
            Topic events = (Topic) ctx.lookup(JmsNames.TOPIC_EVENTS);
            Topic leaderboard = (Topic) ctx.lookup(JmsNames.TOPIC_LEADERBOARD);

            connection = factory.createConnection();
            connection.setClientID("quiz-server");
            session = connection.createSession(false, Session.AUTO_ACKNOWLEDGE);
            eventsProducer = producer(events);
            leaderboardProducer = producer(leaderboard);
            connection.start();
            LOG.info("JMS connecté à {} (topics {} et {})", brokerUrl, events.getTopicName(), leaderboard.getTopicName());
        } finally {
            ctx.close();
        }
    }

    private MessageProducer producer(Topic topic) throws JMSException {
        MessageProducer p = session.createProducer(topic);
        p.setDeliveryMode(DeliveryMode.NON_PERSISTENT); // événements temps réel : pas besoin de persistance
        p.setTimeToLive(TIME_TO_LIVE_MS);
        return p;
    }

    public synchronized void publishEvent(String room, String type, String text) {
        try {
            TextMessage msg = session.createTextMessage(text);
            msg.setStringProperty(JmsNames.PROP_ROOM, room);
            msg.setStringProperty(JmsNames.PROP_TYPE, type);
            eventsProducer.send(msg);
        } catch (JMSException e) {
            LOG.warn("Publication de l'événement {} impossible : {}", type, e.getMessage());
        }
    }

    /** Classement live : un MapMessage pseudo -> score. */
    public synchronized void publishLeaderboard(String room, Map<String, Integer> scores) {
        try {
            MapMessage msg = session.createMapMessage();
            for (Map.Entry<String, Integer> e : scores.entrySet()) {
                msg.setInt(e.getKey(), e.getValue());
            }
            msg.setStringProperty(JmsNames.PROP_ROOM, room);
            leaderboardProducer.send(msg);
        } catch (JMSException e) {
            LOG.warn("Publication du classement impossible : {}", e.getMessage());
        }
    }

    @Override
    public synchronized void close() {
        try {
            connection.close();
        } catch (JMSException e) {
            LOG.debug("Fermeture JMS", e);
        }
    }
}
