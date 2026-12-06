package com.quiz.common.protocol;

import java.io.IOException;
import java.io.InputStream;
import java.io.ObjectInputFilter;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.OutputStream;

/**
 * Fabrique des flux objets utilisés sur le socket TCP.
 * <p>
 * Un filtre de désérialisation n'autorise que les classes du projet et du JDK
 * de base : on ne désérialise jamais un objet arbitraire reçu du réseau.
 */
public final class GameStreams {

    /** Limite le graphe d'objets accepté et la liste blanche des classes. */
    private static final ObjectInputFilter FILTER = ObjectInputFilter.Config.createFilter(
            "maxdepth=10;maxrefs=1000;maxbytes=1000000;"
                    + "com.quiz.common.**;java.base/*;!*");

    private GameStreams() {
    }

    public static ObjectOutputStream output(OutputStream raw) throws IOException {
        ObjectOutputStream out = new ObjectOutputStream(raw);
        out.flush(); // envoie l'en-tête tout de suite pour débloquer l'ObjectInputStream d'en face
        return out;
    }

    public static ObjectInputStream input(InputStream raw) throws IOException {
        ObjectInputStream in = new ObjectInputStream(raw);
        in.setObjectInputFilter(FILTER);
        return in;
    }
}
