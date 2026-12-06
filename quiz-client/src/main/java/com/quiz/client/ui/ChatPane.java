package com.quiz.client.ui;

import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.util.function.Consumer;

/**
 * Chat de la salle (messages reçus par JMS). Le même composant est réutilisé
 * dans la salle d'attente puis pendant la partie.
 */
public final class ChatPane extends VBox {

    private static final int MAX_LINES = 200;

    private record Line(String from, String text, boolean system) { }

    private final ListView<Line> lines = new ListView<>();
    private final TextField input = new TextField();
    private final Button send = new Button("Envoyer");

    public ChatPane(Consumer<String> onSend) {
        getStyleClass().add("chat-pane");
        setSpacing(8);
        setPadding(new Insets(12));
        setPrefWidth(300);

        Label title = new Label("Chat de la salle");
        title.getStyleClass().add("section-title");

        lines.getStyleClass().add("chat-list");
        lines.setFocusTraversable(false);
        lines.setCellFactory(list -> new ListCell<>() {
            @Override
            protected void updateItem(Line line, boolean empty) {
                super.updateItem(line, empty);
                getStyleClass().remove("chat-system");
                if (empty || line == null) {
                    setText(null);
                } else if (line.system()) {
                    setText("» " + line.text());
                    getStyleClass().add("chat-system");
                } else {
                    setText(line.from() + " : " + line.text());
                }
                setWrapText(true);
                setPrefWidth(0);
            }
        });
        VBox.setVgrow(lines, Priority.ALWAYS);

        input.setPromptText("Votre message…");
        Runnable submit = () -> {
            String text = input.getText().strip();
            if (!text.isEmpty()) {
                onSend.accept(text.length() > 200 ? text.substring(0, 200) : text);
                input.clear();
            }
        };
        send.setOnAction(e -> submit.run());
        input.setOnAction(e -> submit.run());
        HBox.setHgrow(input, Priority.ALWAYS);
        HBox inputRow = new HBox(6, input, send);

        getChildren().addAll(title, lines, inputRow);
    }

    /** Mode démo : tape et envoie un message comme un joueur. */
    public void autoSend(String text) {
        input.setText(text);
        send.fire();
    }

    public void appendChat(String from, String text) {
        add(new Line(from, text, false));
    }

    public void appendSystem(String text) {
        add(new Line(null, text, true));
    }

    private void add(Line line) {
        lines.getItems().add(line);
        if (lines.getItems().size() > MAX_LINES) {
            lines.getItems().remove(0);
        }
        lines.scrollTo(lines.getItems().size() - 1);
    }
}
