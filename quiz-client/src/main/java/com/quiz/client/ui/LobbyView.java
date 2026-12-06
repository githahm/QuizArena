package com.quiz.client.ui;

import com.quiz.client.QuizApp;
import com.quiz.client.demo.Autopilot;
import javafx.scene.Node;
import com.quiz.common.model.HallOfFameEntry;
import com.quiz.common.model.PackInfo;
import com.quiz.common.model.RoomInfo;
import com.quiz.common.rmi.QuizService;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

import java.util.List;

/** Lobby : choix d'un pack, création / liste des salles, classement global. */
public final class LobbyView implements AppView {

    private final QuizApp app;
    private final BorderPane root = new BorderPane();
    private final FlowPane packGrid = new FlowPane(14, 14);
    private final ToggleGroup packGroup = new ToggleGroup();
    private final ListView<RoomInfo> rooms = new ListView<>();
    private final ListView<HallOfFameEntry> hallOfFame = new ListView<>();
    private final Spinner<Integer> questionCount = new Spinner<>(3, 30, 10);
    private final Spinner<Integer> seconds = new Spinner<>(5, 60, 20, 5);
    private final Label status = new Label();
    private final Button create = new Button("Créer une salle");
    private final Timeline refresher;
    private Timeline autoTimer;
    private boolean autoDone;

    public LobbyView(QuizApp app) {
        this.app = app;
        root.getStyleClass().add("app-root");
        root.setTop(header());
        root.setCenter(packsSection());
        root.setRight(sidebar());

        loadPacks();
        refreshLists();
        refresher = new Timeline(new KeyFrame(Duration.seconds(5), e -> refreshLists()));
        refresher.setCycleCount(Timeline.INDEFINITE);
        refresher.play();

        Autopilot auto = app.autopilot();
        if (auto != null) {
            autoTimer = new Timeline(new KeyFrame(Duration.seconds(0.7), e -> autoStep(auto)));
            autoTimer.setCycleCount(Timeline.INDEFINITE);
            autoTimer.play();
        }
    }

    /** Mode démo : l'hôte choisit le pack et crée la salle, les autres rejoignent la première salle ouverte. */
    private void autoStep(Autopilot auto) {
        if (autoDone) {
            return;
        }
        if (auto.isHost()) {
            for (Node node : packGrid.getChildren()) {
                ToggleButton card = (ToggleButton) node;
                if (((PackInfo) card.getUserData()).id().equals(auto.createPack())) {
                    autoDone = true;
                    card.setSelected(true);
                    questionCount.getValueFactory().setValue(auto.questions());
                    seconds.getValueFactory().setValue(auto.seconds());
                    Autopilot.later(1.5, create::fire);
                    return;
                }
            }
        } else if (auto.joins()) {
            if (rooms.getItems().isEmpty()) {
                refreshLists();
                return;
            }
            autoDone = true;
            rooms.getSelectionModel().select(0);
            String code = rooms.getItems().get(0).code();
            Autopilot.later(1.0, () -> joinRoom(code));
        }
    }

    private HBox header() {
        Label logo = new Label("QuizArena");
        logo.getStyleClass().add("logo-small");
        Label who = new Label("Connecté : " + app.server().nickname() + " @ " + app.server().host());
        who.getStyleClass().add("muted");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        Button logout = new Button("Déconnexion");
        logout.setOnAction(e -> app.logout());
        HBox bar = new HBox(16, logo, who, spacer, logout);
        bar.getStyleClass().add("top-bar");
        bar.setAlignment(Pos.CENTER_LEFT);
        return bar;
    }

    private VBox packsSection() {
        Label title = new Label("1. Choisissez un pack de questions");
        title.getStyleClass().add("section-title");

        packGrid.setPadding(new Insets(4));
        ScrollPane scroll = new ScrollPane(packGrid);
        scroll.setFitToWidth(true);
        scroll.getStyleClass().add("transparent-scroll");
        VBox.setVgrow(scroll, Priority.ALWAYS);

        Label title2 = new Label("2. Réglez la partie");
        title2.getStyleClass().add("section-title");
        questionCount.setEditable(true);
        seconds.setEditable(true);
        questionCount.setPrefWidth(90);
        seconds.setPrefWidth(90);

        create.getStyleClass().add("primary");
        create.setOnAction(e -> createRoom());

        HBox settings = new HBox(12,
                new Label("Questions"), questionCount,
                new Label("Secondes / question"), seconds,
                create);
        settings.setAlignment(Pos.CENTER_LEFT);

        status.getStyleClass().add("error-text");
        VBox box = new VBox(12, title, scroll, title2, settings, status);
        box.setPadding(new Insets(20));
        return box;
    }

    private VBox sidebar() {
        Label joinTitle = new Label("Rejoindre avec un code");
        joinTitle.getStyleClass().add("section-title");
        TextField code = new TextField();
        code.setPromptText("ex. K7QX");
        code.setPrefColumnCount(6);
        Button join = new Button("Rejoindre");
        join.setOnAction(e -> joinRoom(code.getText()));
        code.setOnAction(e -> joinRoom(code.getText()));
        HBox joinRow = new HBox(8, code, join);

        Label roomsTitle = new Label("Salles ouvertes");
        roomsTitle.getStyleClass().add("section-title");
        rooms.setPlaceholder(new Label("Aucune salle pour l'instant"));
        rooms.setPrefHeight(220);
        rooms.setCellFactory(list -> new ListCell<>() {
            @Override
            protected void updateItem(RoomInfo r, boolean empty) {
                super.updateItem(r, empty);
                setText(empty || r == null ? null
                        : r.code() + "  ·  " + r.packName() + "\n" + r.players().size() + " joueur(s) · hôte "
                        + r.host() + " · " + r.questionCount() + " q.");
            }
        });
        rooms.setOnMouseClicked(e -> {
            if (e.getClickCount() == 2 && rooms.getSelectionModel().getSelectedItem() != null) {
                joinRoom(rooms.getSelectionModel().getSelectedItem().code());
            }
        });
        Button joinSelected = new Button("Rejoindre la salle sélectionnée");
        joinSelected.setMaxWidth(Double.MAX_VALUE);
        joinSelected.disableProperty().bind(rooms.getSelectionModel().selectedItemProperty().isNull());
        joinSelected.setOnAction(e -> joinRoom(rooms.getSelectionModel().getSelectedItem().code()));

        Label hofTitle = new Label("Hall of Fame");
        hofTitle.getStyleClass().add("section-title");
        hallOfFame.setPlaceholder(new Label("Jouez pour entrer au classement !"));
        hallOfFame.setCellFactory(list -> new ListCell<>() {
            @Override
            protected void updateItem(HallOfFameEntry h, boolean empty) {
                super.updateItem(h, empty);
                setText(empty || h == null ? null
                        : (getIndex() + 1) + ". " + h.name() + " — " + h.score() + " pts (" + h.packName() + ")");
            }
        });
        VBox.setVgrow(hallOfFame, Priority.ALWAYS);

        VBox side = new VBox(10, joinTitle, joinRow, roomsTitle, rooms, joinSelected, hofTitle, hallOfFame);
        side.getStyleClass().add("sidebar");
        side.setPadding(new Insets(20));
        side.setPrefWidth(330);
        return side;
    }

    private void loadPacks() {
        QuizService service = app.server().service();
        Async.run(service::listPacks, this::showPacks, err -> status.setText(err));
    }

    private void showPacks(List<PackInfo> packs) {
        packGrid.getChildren().clear();
        for (PackInfo pack : packs) {
            Label icon = new Label(pack.icon());
            icon.getStyleClass().add("pack-icon");
            Label name = new Label(pack.name());
            name.getStyleClass().add("pack-name");
            Label meta = new Label(pack.category() + " · " + pack.questionCount() + " questions");
            meta.getStyleClass().add("muted");
            Label desc = new Label(pack.description());
            desc.setWrapText(true);
            desc.getStyleClass().add("pack-desc");
            VBox content = new VBox(4, icon, name, meta, desc);

            ToggleButton card = new ToggleButton();
            card.setGraphic(content);
            card.setUserData(pack);
            card.setToggleGroup(packGroup);
            card.getStyleClass().add("pack-card");
            card.setPrefSize(210, 150);
            packGrid.getChildren().add(card);
        }
        if (!packGrid.getChildren().isEmpty()) {
            ((ToggleButton) packGrid.getChildren().get(0)).setSelected(true);
        }
    }

    private void refreshLists() {
        QuizService service = app.server().service();
        Async.run(service::listOpenRooms, list -> {
            String selected = rooms.getSelectionModel().getSelectedItem() == null ? null
                    : rooms.getSelectionModel().getSelectedItem().code();
            rooms.getItems().setAll(list);
            rooms.getItems().stream().filter(r -> r.code().equals(selected)).findFirst()
                    .ifPresent(r -> rooms.getSelectionModel().select(r));
        }, err -> status.setText(err));
        Async.run(service::getHallOfFame, list -> hallOfFame.getItems().setAll(list), err -> { });
    }

    private void createRoom() {
        if (packGroup.getSelectedToggle() == null) {
            status.setText("Sélectionnez d'abord un pack.");
            return;
        }
        PackInfo pack = (PackInfo) packGroup.getSelectedToggle().getUserData();
        int count = questionCount.getValue();
        int secs = seconds.getValue();
        String token = app.server().token();
        Async.run(() -> app.server().service().createRoom(token, pack.id(), count, secs),
                app::enterRoom, status::setText);
    }

    private void joinRoom(String code) {
        if (code == null || code.isBlank()) {
            status.setText("Entrez un code de salle.");
            return;
        }
        String token = app.server().token();
        Async.run(() -> app.server().service().joinRoom(token, code.strip().toUpperCase()),
                app::enterRoom, status::setText);
    }

    @Override
    public Parent root() {
        return root;
    }

    @Override
    public void dispose() {
        refresher.stop();
        if (autoTimer != null) {
            autoTimer.stop();
        }
    }
}
