package com.quiz.client.demo;

import javafx.animation.PauseTransition;
import javafx.util.Duration;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Mode démo : pilote automatiquement un client à travers la vraie interface
 * (connexion, création ou entrée dans une salle, chat, réponses), pour enregistrer
 * une démonstration sans avoir à cliquer dans plusieurs fenêtres.
 * <p>
 * Activé par les paramètres de lancement, par exemple :
 * <pre>
 *   --name=Sami --create=reparti --questions=5 --seconds=12 --players=3
 *   --name=Ines --join=auto --chat="3:Salut !|40:Trop dur celle-là"
 *   --x=0 --y=0 --w=1200 --h=1032 --zoom=0.6
 * </pre>
 * Les réponses des robots sont choisies au hasard : le client ne connaît jamais
 * la bonne réponse avant la révélation (anti-triche du serveur).
 */
public final class Autopilot {

    /** Un message de chat programmé, {@code seconds} après l'entrée dans la salle. */
    public record ChatLine(double seconds, String text) { }

    private final String name;
    private final String host;
    private final String createPack;
    private final boolean join;
    private final int questions;
    private final int seconds;
    private final int players;
    private final int fiftyAt;
    private final int doubleAt;
    private final List<ChatLine> chat;
    private final Random random = new Random();

    private Autopilot(Map<String, String> p) {
        name = p.get("name");
        host = p.getOrDefault("host", "localhost");
        createPack = p.get("create");
        join = p.containsKey("join");
        questions = intParam(p, "questions", 5);
        seconds = intParam(p, "seconds", 12);
        players = intParam(p, "players", 2);
        fiftyAt = intParam(p, "fifty", -1);
        doubleAt = intParam(p, "double", -1);
        chat = parseChat(p.getOrDefault("chat", ""));
    }

    /** @return le pilote, ou {@code null} si aucun paramètre {@code --name} n'est fourni */
    public static Autopilot from(Map<String, String> named) {
        return named.containsKey("name") ? new Autopilot(named) : null;
    }

    private static int intParam(Map<String, String> p, String key, int def) {
        try {
            return p.containsKey(key) ? Integer.parseInt(p.get(key)) : def;
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static List<ChatLine> parseChat(String spec) {
        List<ChatLine> lines = new ArrayList<>();
        for (String part : spec.split("\\|")) {
            String[] kv = part.split(":", 2);
            if (kv.length == 2) {
                try {
                    lines.add(new ChatLine(Double.parseDouble(kv[0].strip()), kv[1].strip()));
                } catch (NumberFormatException ignored) {
                    // ligne mal formée : ignorée
                }
            }
        }
        return lines;
    }

    /** Exécute une action sur le thread JavaFX après un délai. */
    public static void later(double delaySeconds, Runnable action) {
        PauseTransition pause = new PauseTransition(Duration.seconds(delaySeconds));
        pause.setOnFinished(e -> action.run());
        pause.play();
    }

    /** Délai « humain » avant de répondre, toujours avant la fin du chrono. */
    public double answerDelay(int questionSeconds) {
        double max = Math.max(2.0, Math.min(6.5, questionSeconds - 2.5));
        return 1.5 + random.nextDouble() * (max - 1.5);
    }

    public int pick(List<Integer> available) {
        return available.get(random.nextInt(available.size()));
    }

    public String name() {
        return name;
    }

    public String host() {
        return host;
    }

    public boolean isHost() {
        return createPack != null;
    }

    public String createPack() {
        return createPack;
    }

    public boolean joins() {
        return join;
    }

    public int questions() {
        return questions;
    }

    public int seconds() {
        return seconds;
    }

    public int players() {
        return players;
    }

    public int fiftyAt() {
        return fiftyAt;
    }

    public int doubleAt() {
        return doubleAt;
    }

    public List<ChatLine> chat() {
        return chat;
    }
}
