package com.quiz.server.session;

import com.quiz.common.rmi.QuizException;

import java.security.SecureRandom;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Sessions des joueurs connectés : jeton aléatoire -> pseudo.
 * Les pseudos sont uniques (sans tenir compte de la casse).
 */
public final class SessionManager {

    private static final Pattern NICKNAME = Pattern.compile("[\\p{L}0-9_\\- ]{2,16}");

    private final SecureRandom random = new SecureRandom();
    private final Map<String, String> nameByToken = new HashMap<>();
    private final Map<String, String> tokenByName = new HashMap<>();

    public synchronized String open(String nickname) throws QuizException {
        String name = nickname == null ? "" : nickname.strip();
        if (!NICKNAME.matcher(name).matches()) {
            throw new QuizException("Pseudo invalide (2 à 16 lettres, chiffres, espaces, _ ou -).");
        }
        String key = name.toLowerCase(Locale.ROOT);
        if (tokenByName.containsKey(key)) {
            throw new QuizException("Le pseudo « " + name + " » est déjà utilisé.");
        }
        byte[] bytes = new byte[16];
        random.nextBytes(bytes);
        String token = HexFormat.of().formatHex(bytes);
        nameByToken.put(token, name);
        tokenByName.put(key, token);
        return token;
    }

    /** Ferme la session et renvoie le pseudo associé, s'il existait. */
    public synchronized Optional<String> close(String token) {
        String name = token == null ? null : nameByToken.remove(token);
        if (name != null) {
            tokenByName.remove(name.toLowerCase(Locale.ROOT));
        }
        return Optional.ofNullable(name);
    }

    public synchronized Optional<String> find(String token) {
        return Optional.ofNullable(token == null ? null : nameByToken.get(token));
    }

    public String require(String token) throws QuizException {
        return find(token).orElseThrow(() -> new QuizException("Session expirée, reconnectez-vous."));
    }
}
