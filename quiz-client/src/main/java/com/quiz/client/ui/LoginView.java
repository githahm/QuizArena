package com.quiz.client.ui;

import com.quiz.client.QuizApp;
import com.quiz.client.demo.Autopilot;
import com.quiz.client.net.JmsClient;
import com.quiz.client.net.ServerConnection;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/** Écran de connexion : pseudo + adresse du serveur. */
public final class LoginView implements AppView {

    private record Connected(ServerConnection server, JmsClient jms) { }

    private final StackPane root = new StackPane();

    public LoginView(QuizApp app) {
        root.getStyleClass().add("login-root");

        Label logo = new Label("QuizArena");
        logo.getStyleClass().add("logo");
        Label tagline = new Label("Quiz multijoueur en temps réel — RMI · TCP · JMS · JNDI");
        tagline.getStyleClass().add("muted");

        TextField nickname = new TextField();
        nickname.setPromptText("Votre pseudo");
        TextField host = new TextField("localhost");
        host.setPromptText("Adresse du serveur");

        Label status = new Label();
        status.getStyleClass().add("error-text");
        status.setWrapText(true);

        Button play = new Button("Se connecter");
        play.getStyleClass().add("primary");
        play.setDefaultButton(true);
        play.setMaxWidth(Double.MAX_VALUE);

        play.setOnAction(e -> {
            String nick = nickname.getText().strip();
            String server = host.getText().strip().isEmpty() ? "localhost" : host.getText().strip();
            if (nick.length() < 2) {
                status.setText("Choisissez un pseudo (2 caractères minimum).");
                return;
            }
            play.setDisable(true);
            status.setText("Connexion…");
            Async.run(() -> {
                ServerConnection connection = ServerConnection.connect(server);
                connection.login(nick);
                try {
                    return new Connected(connection, new JmsClient(ServerConnection.brokerUrl(server)));
                } catch (Exception jmsError) {
                    connection.logout();
                    throw jmsError;
                }
            }, c -> app.onLoggedIn(c.server(), c.jms()), err -> {
                status.setText(err);
                play.setDisable(false);
            });
        });

        Autopilot auto = app.autopilot();
        if (auto != null) {
            // mode démo : tape le pseudo lettre par lettre puis se connecte
            host.setText(auto.host());
            String name = auto.name();
            for (int i = 1; i <= name.length(); i++) {
                String typed = name.substring(0, i);
                Autopilot.later(1.0 + i * 0.12, () -> nickname.setText(typed));
            }
            Autopilot.later(1.6 + name.length() * 0.12, play::fire);
        }

        VBox card = new VBox(14,
                logo, tagline,
                new Label("Pseudo"), nickname,
                new Label("Serveur"), host,
                play, status);
        card.getStyleClass().add("card");
        card.setMaxWidth(380);
        card.setMaxHeight(VBox.USE_PREF_SIZE);
        card.setAlignment(Pos.CENTER_LEFT);
        root.getChildren().add(card);
    }

    @Override
    public Parent root() {
        return root;
    }
}
