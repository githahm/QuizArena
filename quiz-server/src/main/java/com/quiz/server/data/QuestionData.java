package com.quiz.server.data;

import java.util.List;

/**
 * Question telle que stockée dans les fichiers JSON des packs.
 *
 * @param answer      indice (0..3) de la bonne réponse dans {@code choices}
 * @param difficulty  1 = facile, 2 = moyen, 3 = difficile
 */
public record QuestionData(String question,
                           List<String> choices,
                           int answer,
                           int difficulty,
                           String explanation) {

    void validate(String packId, int position) {
        String where = packId + "#" + position;
        if (question == null || question.isBlank()) {
            throw new IllegalStateException("Question vide : " + where);
        }
        if (choices == null || choices.size() != 4) {
            throw new IllegalStateException("4 choix attendus : " + where);
        }
        if (answer < 0 || answer >= choices.size()) {
            throw new IllegalStateException("Indice de réponse invalide : " + where);
        }
        if (choices.stream().distinct().count() != choices.size()) {
            throw new IllegalStateException("Choix en double : " + where);
        }
    }
}
