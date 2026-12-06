package com.quiz.client;

import com.quiz.client.demo.Autopilot;
import com.quiz.client.net.GameConnection;
import com.quiz.client.net.JmsClient;
import com.quiz.client.net.ServerConnection;
import com.quiz.client.ui.AppView;
import com.quiz.client.ui.Async;
import com.quiz.client.ui.ChatPane;
import com.quiz.client.ui.GameView;
import com.quiz.client.ui.LobbyView;
import com.quiz.client.ui.LoginView;
import com.quiz.client.ui.ResultsView;
import com.quiz.client.ui.RoomView;
import com.quiz.common.model.RoomInfo;
import com.quiz.common.protocol.GameMessage;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.transform.Scale;
import javafx.stage.Stage;

import java.util.Map;
import java.util.Objects;

/**
 * Application JavaFX : navigation entre les écrans et aiguillage des messages
 * reçus par les trois canaux (RMI = appels, TCP = jeu temps réel, JMS = diffusion).
 * <p>
 * Tous les callbacks réseau sont ramenés sur le thread JavaFX via {@link Platform#runLater}.
 */
public final class QuizApp extends Application {

    private Stage stage;
    private Scene scene;
    private AppView currentView;

    private ServerConnection server;
    private JmsClient jms;
    private GameConnection game;

    private RoomInfo room;
    private ChatPane chat;
    private RoomView roomView;
    private GameView gameView;

    // mode démo
    private Autopilot autopilot;
    private double zoom = 1.0;
    private final Pane shell = new Pane();

    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void start(Stage primaryStage) {
        this.stage = primaryStage;
        Map<String, String> params = getParameters().getNamed();
        autopilot = Autopilot.from(params);
        zoom = parseDouble(params.get("zoom"), 1.0);

        LoginView login = new LoginView(this);
        currentView = login;
        if (zoom == 1.0) {
            scene = new Scene(login.root(), 1180, 760);
        } else {
            shell.getStyleClass().add("app-root");
            scene = new Scene(shell, 1180, 760);
            attachZoomed(login.root());
        }
        scene.getStylesheets().add(Objects.requireNonNull(getClass().getResource("/style.css")).toExternalForm());
        stage.setTitle("QuizArena");
        if (autopilot == null) {
            stage.setMinWidth(980);
            stage.setMinHeight(640);
        } else {
            stage.setAlwaysOnTop(true); // démo : rester au-dessus des autres fenêtres pendant l'enregistrement
        }
        stage.setScene(scene);
        placeWindow(params);
        stage.show();
    }

    /** Position et taille de la fenêtre (mode démo : plusieurs fenêtres côte à côte). */
    private void placeWindow(Map<String, String> params) {
        if (params.containsKey("x")) {
            stage.setX(parseDouble(params.get("x"), 0));
            stage.setY(parseDouble(params.get("y"), 0));
            stage.setWidth(parseDouble(params.get("w"), 1180));
            stage.setHeight(parseDouble(params.get("h"), 760));
        }
    }

    private static double parseDouble(String value, double def) {
        try {
            return value == null ? def : Double.parseDouble(value);
        } catch (NumberFormatException e) {
            return def;
        }
    }

    /** Affiche un écran réduit (zoom < 1) : mis en page en grand puis mis à l'échelle. */
    private void attachZoomed(Parent root) {
        if (root instanceof Region region) {
            region.prefWidthProperty().bind(scene == null ? shell.widthProperty().divide(zoom)
                    : scene.widthProperty().divide(zoom));
            region.prefHeightProperty().bind(scene == null ? shell.heightProperty().divide(zoom)
                    : scene.heightProperty().divide(zoom));
        }
        root.getTransforms().setAll(new Scale(zoom, zoom, 0, 0));
        shell.getChildren().setAll(root);
    }

    public Autopilot autopilot() {
        return autopilot;
    }

    @Override
    public void stop() {
        leaveRoomQuietly();
        if (jms != null) {
            jms.close();
        }
        if (server != null) {
            server.logout();
        }
    }

    // ================================================================ navigation

    private void show(AppView view) {
        if (currentView != null) {
            currentView.dispose();
        }
        currentView = view;
        if (zoom == 1.0) {
            scene.setRoot(view.root());
        } else {
            attachZoomed(view.root());
        }
    }

    public void onLoggedIn(ServerConnection server, JmsClient jms) {
        this.server = server;
        this.jms = jms;
        stage.setTitle("QuizArena — " + server.nickname());
        showLobby();
    }

    public void showLobby() {
        leaveRoomQuietly();
        show(new LobbyView(this));
    }

    public void logout() {
        leaveRoomQuietly();
        ServerConnection s = server;
        JmsClient j = jms;
        server = null;
        jms = null;
        Async.run(() -> {
            j.close();
            s.logout();
        }, err -> { });
        stage.setTitle("QuizArena");
        show(new LoginView(this));
    }

    /** Entre dans une salle : abonnement JMS puis ouverture du canal TCP de jeu. */
    public void enterRoom(RoomInfo info) {
        this.room = info;
        this.chat = new ChatPane(this::sendChat);
        this.roomView = new RoomView(this, info, chat);
        this.gameView = null;
        show(roomView);
        if (autopilot != null) {
            ChatPane roomChat = chat;
            for (Autopilot.ChatLine line : autopilot.chat()) {
                Autopilot.later(line.seconds(), () -> {
                    if (chat == roomChat) {
                        roomChat.autoSend(line.text());
                    }
                });
            }
        }

        String token = server.token();
        String host = server.host();
        Async.run(() -> {
            jms.subscribe(info.code(), new JmsBridge());
            int port = server.service().getGamePort();
            GameConnection connection = new GameConnection();
            connection.connect(host, port, token, info.code(),
                    msg -> Platform.runLater(() -> onGameMessage(msg)),
                    err -> Platform.runLater(() -> onGameConnectionLost(connection)));
            return connection;
        }, connection -> game = connection, err -> {
            error("Connexion à la salle impossible", err);
            showLobby();
        });
    }

    public void leaveRoom() {
        showLobby();
    }

    private void leaveRoomQuietly() {
        if (game != null) {
            game.close();
            game = null;
        }
        if (jms != null) {
            jms.unsubscribe();
        }
        if (room != null && server != null) {
            String code = room.code();
            String token = server.token();
            ServerConnection s = server;
            Async.run(() -> s.service().leaveRoom(token, code), err -> { });
        }
        room = null;
        roomView = null;
        gameView = null;
        chat = null;
    }

    // ================================================================ canal TCP

    private void onGameMessage(GameMessage message) {
        switch (message) {
            case GameMessage.Welcome w -> updateRoom(w.room());
            case GameMessage.RoomUpdate u -> updateRoom(u.room());
            case GameMessage.GameStarting s -> {
                gameView = new GameView(this, room, chat, s);
                show(gameView);
            }
            case GameMessage.Question q -> withGame(g -> g.showQuestion(q));
            case GameMessage.AnswerAck a -> withGame(GameView::onAnswerAccepted);
            case GameMessage.FiftyFifty f -> withGame(g -> g.applyFiftyFifty(f));
            case GameMessage.PowerUpActivated p -> withGame(g -> g.onPowerUpActivated(p.powerUp()));
            case GameMessage.Reveal r -> withGame(g -> g.showReveal(r));
            case GameMessage.GameOver o -> {
                gameView = null;
                show(new ResultsView(this, room, o.ranking(), server.nickname(), chat));
            }
            case GameMessage.ErrorMsg e -> {
                if (gameView != null) {
                    gameView.showError(e.message());
                } else {
                    error("Serveur", e.message());
                }
            }
            default -> { }
        }
    }

    private void withGame(java.util.function.Consumer<GameView> action) {
        if (gameView != null) {
            action.accept(gameView);
        }
    }

    private void updateRoom(RoomInfo info) {
        room = info;
        if (roomView != null && gameView == null) {
            roomView.update(info);
        }
    }

    private void onGameConnectionLost(GameConnection connection) {
        if (connection != game) {
            return; // ancienne connexion, fermée volontairement
        }
        game = null;
        if (currentView instanceof ResultsView) {
            return;
        }
        error("Connexion perdue", "La connexion au serveur de jeu a été interrompue.");
        showLobby();
    }

    public void send(GameMessage message) {
        GameConnection g = game;
        if (g != null) {
            Async.run(() -> g.send(message), err -> { });
        }
    }

    // ================================================================ JMS

    private void sendChat(String text) {
        if (room == null) {
            return;
        }
        String code = room.code();
        String from = server.nickname();
        Async.run(() -> jms.sendChat(code, from, text), err -> chat.appendSystem("Message non envoyé : " + err));
    }

    /** Pont JMS -> interface : repasse sur le thread JavaFX. */
    private final class JmsBridge implements JmsClient.Listener {
        @Override
        public void onChat(String from, String text) {
            Platform.runLater(() -> {
                if (chat != null) {
                    chat.appendChat(from, text);
                }
            });
        }

        @Override
        public void onEvent(String type, String text) {
            Platform.runLater(() -> {
                if (chat != null) {
                    chat.appendSystem(text);
                }
            });
        }

        @Override
        public void onLeaderboard(Map<String, Integer> scores) {
            Platform.runLater(() -> withGame(g -> g.updateLeaderboard(scores)));
        }
    }

    // ================================================================ accesseurs / utilitaires

    public ServerConnection server() {
        return server;
    }

    public void error(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR, message);
        alert.setHeaderText(title);
        alert.initOwner(stage);
        alert.show();
    }
}
