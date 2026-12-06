package com.quiz.server;

import com.quiz.common.rmi.QuizService;
import com.quiz.server.broker.EmbeddedBroker;
import com.quiz.server.data.PackRepository;
import com.quiz.server.game.HallOfFame;
import com.quiz.server.game.RoomManager;
import com.quiz.server.jms.JmsPublisher;
import com.quiz.server.net.TcpGameServer;
import com.quiz.server.rmi.QuizServiceImpl;
import com.quiz.server.session.SessionManager;
import org.apache.activemq.broker.BrokerService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.naming.Context;
import javax.naming.InitialContext;
import javax.naming.NamingException;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.rmi.server.UnicastRemoteObject;
import java.util.concurrent.CountDownLatch;

/**
 * Point d'entrée du serveur QuizArena.
 * <ol>
 *   <li>Broker JMS (ActiveMQ embarqué, ou externe)</li>
 *   <li>Publisher JMS (lookup JNDI de la ConnectionFactory et des topics)</li>
 *   <li>Serveur de jeu TCP</li>
 *   <li>Service RMI, enregistré dans le registre via JNDI</li>
 * </ol>
 */
public final class ServerMain {

    private static final Logger LOG = LoggerFactory.getLogger(ServerMain.class);

    private ServerMain() {
    }

    public static void main(String[] args) throws Exception {
        ServerConfig cfg = ServerConfig.fromArgs(args);
        // adresse que les stubs RMI annonceront aux clients
        System.setProperty("java.rmi.server.hostname", cfg.host());

        BrokerService broker = cfg.useEmbeddedBroker() ? EmbeddedBroker.startIfNeeded(cfg.brokerPort()) : null;

        PackRepository packs = PackRepository.loadFromClasspath();
        HallOfFame hallOfFame = new HallOfFame();
        SessionManager sessions = new SessionManager();
        JmsPublisher jms = new JmsPublisher(cfg.brokerUrl());
        RoomManager rooms = new RoomManager(packs, jms, hallOfFame);

        TcpGameServer gameServer = new TcpGameServer(cfg.gamePort(), sessions, rooms);
        gameServer.start();

        // objet RMI exporté sur un port fixe (rmi-port + 1) : plus simple à ouvrir dans un pare-feu
        QuizServiceImpl service = new QuizServiceImpl(cfg.rmiPort() + 1, sessions, rooms, packs, hallOfFame,
                cfg.gamePort());
        Registry registry = LocateRegistry.createRegistry(cfg.rmiPort());
        bind(registry, service, cfg.rmiPort());

        LOG.info("=== QuizArena prêt : {} packs | RMI {}:{} | TCP {} | JMS {} ===",
                packs.size(), cfg.host(), cfg.rmiPort(), cfg.gamePort(), cfg.brokerUrl());

        CountDownLatch stop = new CountDownLatch(1);
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            LOG.info("Arrêt du serveur...");
            try {
                registry.unbind(QuizService.SERVICE_NAME);
                UnicastRemoteObject.unexportObject(service, true);
                UnicastRemoteObject.unexportObject(registry, true);
            } catch (Exception e) {
                LOG.debug("Arrêt RMI", e);
            }
            gameServer.close();
            rooms.close();
            jms.close();
            if (broker != null) {
                try {
                    broker.stop();
                } catch (Exception e) {
                    LOG.debug("Arrêt broker", e);
                }
            }
            stop.countDown();
        }, "shutdown"));
        stop.await();
    }

    /** Enregistrement par JNDI (URL rmi://), avec repli sur l'API Registry. */
    private static void bind(Registry registry, QuizService service, int rmiPort) throws Exception {
        String url = "rmi://localhost:" + rmiPort + "/" + QuizService.SERVICE_NAME;
        try {
            Context ctx = new InitialContext();
            try {
                ctx.rebind(url, service);
            } finally {
                ctx.close();
            }
            LOG.info("Service RMI lié via JNDI : {}", url);
        } catch (NamingException e) {
            registry.rebind(QuizService.SERVICE_NAME, service);
            LOG.info("Service RMI lié via Registry ({}) : {}", e.getMessage(), QuizService.SERVICE_NAME);
        }
    }
}
