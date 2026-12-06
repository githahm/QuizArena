package com.quiz.client.net;

import com.quiz.common.jms.JmsNames;
import com.quiz.common.jms.JndiConfig;

import javax.jms.Connection;
import javax.jms.ConnectionFactory;
import javax.jms.DeliveryMode;
import javax.jms.JMSException;
import javax.jms.MapMessage;
import javax.jms.Message;
import javax.jms.MessageConsumer;
import javax.jms.MessageProducer;
import javax.jms.Session;
import javax.jms.TextMessage;
import javax.jms.Topic;
import javax.naming.Context;
import javax.naming.InitialContext;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Côté client de JMS : abonnement (Subscriber) aux topics chat / événements /
 * classement de la salle courante, et publication (Publisher) des messages de chat.
 * <p>
 * Les abonnements utilisent un <b>sélecteur JMS</b> {@code room = 'CODE'} : le broker
 * ne transmet que les messages de la salle du joueur.
 */
public final class JmsClient implements AutoCloseable {

    /** Callbacks appelés sur un thread JMS. */
    public interface Listener {
        void onChat(String from, String text);

        void onEvent(String type, String text);

        void onLeaderboard(Map<String, Integer> scores);
    }

    private final Connection connection;
    private final Session publishSession;
    private final MessageProducer chatProducer;
    private final Topic chatTopic;
    private final Topic eventsTopic;
    private final Topic leaderboardTopic;
    private Session roomSession; // une session dédiée aux abonnements de la salle courante

    public JmsClient(String brokerUrl) throws Exception {
        ConnectionFactory factory;
        Context ctx = new InitialContext(JndiConfig.load(brokerUrl));
        try {
            factory = (ConnectionFactory) ctx.lookup(JmsNames.CONNECTION_FACTORY);
            chatTopic = (Topic) ctx.lookup(JmsNames.TOPIC_CHAT);
            eventsTopic = (Topic) ctx.lookup(JmsNames.TOPIC_EVENTS);
            leaderboardTopic = (Topic) ctx.lookup(JmsNames.TOPIC_LEADERBOARD);
        } finally {
            ctx.close();
        }
        connection = factory.createConnection();
        publishSession = connection.createSession(false, Session.AUTO_ACKNOWLEDGE);
        chatProducer = publishSession.createProducer(chatTopic);
        chatProducer.setDeliveryMode(DeliveryMode.NON_PERSISTENT);
        connection.start();
    }

    /** S'abonne aux messages d'une salle (remplace l'abonnement précédent). */
    public synchronized void subscribe(String roomCode, Listener listener) throws JMSException {
        unsubscribe();
        String selector = JmsNames.roomSelector(roomCode);
        roomSession = connection.createSession(false, Session.AUTO_ACKNOWLEDGE);

        MessageConsumer chat = roomSession.createConsumer(chatTopic, selector);
        chat.setMessageListener(m -> {
            if (m instanceof TextMessage tm) {
                listener.onChat(prop(m, JmsNames.PROP_FROM), text(tm));
            }
        });

        MessageConsumer events = roomSession.createConsumer(eventsTopic, selector);
        events.setMessageListener(m -> {
            if (m instanceof TextMessage tm) {
                listener.onEvent(prop(m, JmsNames.PROP_TYPE), text(tm));
            }
        });

        MessageConsumer leaderboard = roomSession.createConsumer(leaderboardTopic, selector);
        leaderboard.setMessageListener(m -> {
            if (m instanceof MapMessage mm) {
                listener.onLeaderboard(scores(mm));
            }
        });
    }

    public synchronized void unsubscribe() {
        if (roomSession != null) {
            try {
                roomSession.close();
            } catch (JMSException ignored) {
                // session déjà fermée
            }
            roomSession = null;
        }
    }

    public synchronized void sendChat(String roomCode, String from, String text) throws JMSException {
        TextMessage msg = publishSession.createTextMessage(text);
        msg.setStringProperty(JmsNames.PROP_ROOM, roomCode);
        msg.setStringProperty(JmsNames.PROP_FROM, from);
        chatProducer.send(msg);
    }

    private static String prop(Message m, String name) {
        try {
            return m.getStringProperty(name);
        } catch (JMSException e) {
            return "?";
        }
    }

    private static String text(TextMessage m) {
        try {
            return m.getText();
        } catch (JMSException e) {
            return "";
        }
    }

    private static Map<String, Integer> scores(MapMessage m) {
        Map<String, Integer> result = new LinkedHashMap<>();
        try {
            Enumeration<?> names = m.getMapNames();
            while (names.hasMoreElements()) {
                String name = (String) names.nextElement();
                result.put(name, m.getInt(name));
            }
        } catch (JMSException ignored) {
            // message incomplet : on garde ce qui a été lu
        }
        return result;
    }

    @Override
    public synchronized void close() {
        try {
            connection.close();
        } catch (JMSException ignored) {
            // broker indisponible
        }
    }
}
