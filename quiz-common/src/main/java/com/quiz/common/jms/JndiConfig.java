package com.quiz.common.jms;

import javax.naming.Context;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Properties;

/**
 * Charge la configuration JNDI ({@code jndi.properties} du classpath) et permet
 * de surcharger l'URL du fournisseur (le broker JMS) sans toucher au code.
 */
public final class JndiConfig {

    private JndiConfig() {
    }

    /**
     * @param providerUrl URL du broker (ex. {@code tcp://192.168.1.10:61616}),
     *                    ou {@code null} pour garder celle du fichier
     */
    public static Properties load(String providerUrl) {
        Properties props = new Properties();
        try (InputStream in = JndiConfig.class.getClassLoader().getResourceAsStream("jndi.properties")) {
            if (in == null) {
                throw new IllegalStateException("jndi.properties introuvable dans le classpath");
            }
            props.load(in);
        } catch (IOException e) {
            throw new UncheckedIOException("Lecture de jndi.properties impossible", e);
        }
        if (providerUrl != null && !providerUrl.isBlank()) {
            props.setProperty(Context.PROVIDER_URL, providerUrl);
        }
        return props;
    }
}
