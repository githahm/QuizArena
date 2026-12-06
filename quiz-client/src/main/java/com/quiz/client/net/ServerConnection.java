package com.quiz.client.net;

import com.quiz.common.jms.JmsNames;
import com.quiz.common.jms.JndiConfig;
import com.quiz.common.rmi.QuizException;
import com.quiz.common.rmi.QuizService;

import javax.naming.Context;
import javax.naming.InitialContext;
import javax.naming.NamingException;
import java.rmi.Naming;
import java.rmi.RemoteException;

/**
 * Accès au service RMI du serveur. Le stub est obtenu par <b>lookup JNDI</b>
 * sur l'URL {@code rmi://hôte:1099/QuizService}.
 */
public final class ServerConnection {

    private final String host;
    private final QuizService service;
    private String token;
    private String nickname;

    private ServerConnection(String host, QuizService service) {
        this.host = host;
        this.service = service;
    }

    public static ServerConnection connect(String host) throws Exception {
        String url = "rmi://" + host + ":" + JmsNames.DEFAULT_RMI_PORT + "/" + QuizService.SERVICE_NAME;
        QuizService service;
        try {
            Context ctx = new InitialContext(JndiConfig.load(brokerUrl(host)));
            try {
                service = (QuizService) ctx.lookup(url);
            } finally {
                ctx.close();
            }
        } catch (NamingException e) {
            // repli sur l'API RMI directe si le fournisseur JNDI rmi:// n'est pas disponible
            service = (QuizService) Naming.lookup(url);
        }
        return new ServerConnection(host, service);
    }

    public static String brokerUrl(String host) {
        return "tcp://" + host + ":" + JmsNames.DEFAULT_BROKER_PORT;
    }

    public void login(String nickname) throws RemoteException, QuizException {
        this.token = service.login(nickname);
        this.nickname = nickname.strip();
    }

    public void logout() {
        try {
            service.logout(token);
        } catch (RemoteException ignored) {
            // serveur déjà arrêté
        }
    }

    public QuizService service() {
        return service;
    }

    public String host() {
        return host;
    }

    public String token() {
        return token;
    }

    public String nickname() {
        return nickname;
    }
}
