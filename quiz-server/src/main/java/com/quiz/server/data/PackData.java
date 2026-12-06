package com.quiz.server.data;

import com.quiz.common.model.PackInfo;

import java.util.List;

/** Pack de questions complet (côté serveur uniquement). */
public record PackData(String id,
                       String name,
                       String description,
                       String icon,
                       String category,
                       List<QuestionData> questions) {

    public PackInfo toInfo() {
        return new PackInfo(id, name, description, icon, category, questions.size());
    }

    void validate() {
        if (id == null || name == null || questions == null || questions.isEmpty()) {
            throw new IllegalStateException("Pack incomplet : " + id);
        }
        for (int i = 0; i < questions.size(); i++) {
            questions.get(i).validate(id, i + 1);
        }
    }
}
