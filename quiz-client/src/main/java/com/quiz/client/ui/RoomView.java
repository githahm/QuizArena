package com.quiz.client.ui;

import com.quiz.client.QuizApp;
import com.quiz.client.demo.Autopilot;
import com.quiz.common.model.RoomInfo;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/** Salle d'attente : joueurs présents, chat, lancement par l'hôte. */
public final class RoomView implements AppView {

    private final QuizApp app;
    private final BorderPane root = new BorderPane();
    private final Label code = new Label();
    private final Label details = new Label();
    private final ListView<String> players = new ListView<>();
    private final Button start = new Button("Lancer la partie");
    private final Label status = new Label();
    private RoomInfo room;

    public RoomView(QuizApp app, RoomInfo initial, ChatPane chat) {
        this.app = app;
        root.getStyleClass().add("app-root");

        Label hint = new Label("Code de la salle — partagez-le avec vos amis");
        hint.getStyleClass().add("muted");
        code.getStyleClass().add("room-code");
        details.getStyleClass().add("muted");

        Label playersTitle = new Label("Joueurs");
        playersTitle.getStyleClass().add("section-title");
        players.setCellFactory(list -> new ListCell<>() {
            @Override
            protected void updateItem(String name, boolean empty) {
                super.updateItem(name, empty);
                if (empty || name == null || room == null) {
                    setText(null);
                    return;
                }
                boolean online = room.connected().contains(name);
                String host = name.equals(room.host()) ? "  ★ hôte" : "";
                String me = name.equals(app.server().nickname()) ? "  (vous)" : "";
                setText((online ? "● " : "○ ") + name + host + me);
            }
        });
        VBox.setVgrow(players, Priority.ALWAYS);

        start.getStyleClass().add("primary");
        start.setOnAction(e -> startGame());
        Button leave = new Button("Quitter la salle");
        leave.setOnAction(e -> app.leaveRoom());
        status.getStyleClass().add("muted");
        HBox actions = new HBox(12, start, leave, status);
        actions.setAlignment(Pos.CENTER_LEFT);

        VBox center = new VBox(12, hint, code, details, playersTitle, players, actions);
        center.setPadding(new Insets(28));
        root.setCenter(center);
        root.setRight(chat);

        update(initial);
    }

    public void update(RoomInfo info) {
        this.room = info;
        code.setText(info.code());
        details.setText(info.packName() + " · " + info.questionCount() + " questions · "
                + info.secondsPerQuestion() + " s par question");
        players.getItems().setAll(info.players());
        players.refresh();

        boolean isHost = app.server().nickname().equals(info.host());
        start.setVisible(isHost);
        start.setManaged(isHost);
        start.setDisable(info.connected().isEmpty());
        status.setText(isHost ? "Lancez quand tout le monde est là." : "En attente du lancement par " + info.host() + "…");

        // mode démo : l'hôte lance la partie quand assez de joueurs sont connectés
        Autopilot auto = app.autopilot();
        if (auto != null && auto.isHost() && isHost && !autoStarted
                && info.connected().size() >= auto.players()) {
            autoStarted = true;
            Autopilot.later(5.0, start::fire);
        }
    }

    private boolean autoStarted;

    private void startGame() {
        start.setDisable(true);
        String token = app.server().token();
        String roomCode = room.code();
        Async.run(() -> app.server().service().startGame(token, roomCode), err -> {
            status.setText(err);
            start.setDisable(false);
        });
    }

    @Override
    public Parent root() {
        return root;
    }
}
