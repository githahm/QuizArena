package com.quiz.client.ui;

import javafx.scene.Parent;

/** Un écran de l'application. */
public interface AppView {

    Parent root();

    /** Appelé quand on quitte l'écran (arrêt des timers...). */
    default void dispose() {
    }
}
