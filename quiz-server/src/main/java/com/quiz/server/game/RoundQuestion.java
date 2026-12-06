package com.quiz.server.game;

import com.quiz.common.protocol.GameMessage;
import com.quiz.server.data.QuestionData;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Question préparée pour une partie : les choix sont mélangés à chaque partie,
 * la position de la bonne réponse change donc d'une partie à l'autre.
 */
record RoundQuestion(String topic, String text, List<String> choices, int correctIndex,
                     int difficulty, String explanation) {

    static RoundQuestion shuffled(QuestionData q, String topic, Random random) {
        List<String> choices = new ArrayList<>(q.choices());
        String good = choices.get(q.answer());
        Collections.shuffle(choices, random);
        return new RoundQuestion(topic, q.question(), List.copyOf(choices), choices.indexOf(good),
                q.difficulty(), q.explanation());
    }

    GameMessage.Question toMessage(int index, int total, int seconds) {
        return new GameMessage.Question(index, total, topic, text, choices, difficulty, seconds);
    }
}
