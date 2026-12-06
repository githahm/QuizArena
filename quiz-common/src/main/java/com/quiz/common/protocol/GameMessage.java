package com.quiz.common.protocol;

import com.quiz.common.model.PlayerResult;
import com.quiz.common.model.PowerUp;
import com.quiz.common.model.RoomInfo;

import java.io.Serializable;
import java.util.List;

/**
 * Protocole du canal TCP temps réel : objets sérialisés échangés entre
 * le client et le serveur de jeu pendant une partie.
 * <p>
 * Remarque anti-triche : {@link Question} ne contient jamais l'indice de la bonne
 * réponse ; elle n'est révélée qu'à la fin du temps imparti via {@link Reveal}.
 */
public sealed interface GameMessage extends Serializable {

    // ---------------------------------------------------------------- client -> serveur

    /** Premier message : rattache la connexion TCP à une session et une salle. */
    record Hello(String token, String roomCode) implements GameMessage { }

    record Answer(int questionIndex, int choiceIndex) implements GameMessage { }

    record UsePowerUp(int questionIndex, PowerUp powerUp) implements GameMessage { }

    record Bye() implements GameMessage { }

    // ---------------------------------------------------------------- serveur -> client

    record Welcome(RoomInfo room) implements GameMessage { }

    record RoomUpdate(RoomInfo room) implements GameMessage { }

    record GameStarting(int countdownSeconds, int totalQuestions) implements GameMessage { }

    record Question(int index,
                    int total,
                    String topic,
                    String text,
                    List<String> choices,
                    int difficulty,
                    int seconds) implements GameMessage {
        public Question {
            choices = List.copyOf(choices);
        }
    }

    record AnswerAck(int questionIndex, int choiceIndex) implements GameMessage { }

    /** Résultat du bonus 50/50 : indices des réponses retirées. */
    record FiftyFifty(int questionIndex, List<Integer> removed) implements GameMessage {
        public FiftyFifty {
            removed = List.copyOf(removed);
        }
    }

    record PowerUpActivated(PowerUp powerUp) implements GameMessage { }

    record Reveal(int questionIndex,
                  int correctIndex,
                  String explanation,
                  boolean correct,
                  int pointsGained,
                  int streak,
                  int totalScore) implements GameMessage { }

    record GameOver(List<PlayerResult> ranking) implements GameMessage {
        public GameOver {
            ranking = List.copyOf(ranking);
        }
    }

    record ErrorMsg(String message) implements GameMessage { }
}
