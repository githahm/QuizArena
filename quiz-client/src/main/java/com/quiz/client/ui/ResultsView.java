package com.quiz.client.ui;

import com.quiz.client.QuizApp;
import com.quiz.common.model.PlayerResult;
import com.quiz.common.model.RoomInfo;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.List;
import java.util.function.Function;

/** Fin de partie : podium + statistiques détaillées par joueur. */
public final class ResultsView implements AppView {

    private final BorderPane root = new BorderPane();

    public ResultsView(QuizApp app, RoomInfo room, List<PlayerResult> ranking, String me, ChatPane chat) {
        root.getStyleClass().add("app-root");

        Label title = new Label("Résultats — " + (room == null ? "" : room.packName()));
        title.getStyleClass().add("logo-small");

        // podium : 2e, 1er, 3e
        HBox podium = new HBox(18);
        podium.setAlignment(Pos.BOTTOM_CENTER);
        int[] order = {1, 0, 2};
        int[] heights = {120, 170, 90};
        String[] medals = {"1er", "2e", "3e"};
        for (int k = 0; k < order.length; k++) {
            int idx = order[k];
            if (idx >= ranking.size()) {
                continue;
            }
            PlayerResult r = ranking.get(idx);
            Label medal = new Label(medals[idx]);
            medal.getStyleClass().add("medal");
            Label name = new Label(r.name());
            name.getStyleClass().add("pack-name");
            Label pts = new Label(r.score() + " pts");
            Region block = new Region();
            block.getStyleClass().addAll("podium-block", "podium-" + idx);
            block.setPrefSize(130, heights[k]);
            VBox col = new VBox(6, medal, name, pts, block);
            col.setAlignment(Pos.BOTTOM_CENTER);
            podium.getChildren().add(col);
        }

        int myRank = 0;
        for (int i = 0; i < ranking.size(); i++) {
            if (ranking.get(i).name().equals(me)) {
                myRank = i + 1;
            }
        }
        Label mine = new Label(myRank == 0 ? "" : "Vous terminez " + myRank + (myRank == 1 ? "er" : "e")
                + " sur " + ranking.size() + (myRank == 1 ? " — bravo !" : "."));
        mine.getStyleClass().add("section-title");

        TableView<PlayerResult> table = new TableView<>();
        table.getColumns().add(column("#", r -> String.valueOf(ranking.indexOf(r) + 1), 40));
        table.getColumns().add(column("Joueur", PlayerResult::name, 150));
        table.getColumns().add(column("Score", r -> String.valueOf(r.score()), 80));
        table.getColumns().add(column("Bonnes réponses", r -> r.correct() + " / " + r.totalQuestions()
                + "  (" + r.accuracyPercent() + " %)", 150));
        table.getColumns().add(column("Meilleure série", r -> String.valueOf(r.bestStreak()), 120));
        table.getColumns().add(column("Temps moyen", r -> String.format("%.1f s", r.avgResponseMs() / 1000.0), 110));
        table.getItems().setAll(ranking);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        VBox.setVgrow(table, Priority.ALWAYS);

        Button back = new Button("Retour au lobby");
        back.getStyleClass().add("primary");
        back.setOnAction(e -> app.showLobby());

        VBox center = new VBox(18, title, podium, mine, table, back);
        center.setPadding(new Insets(24));
        root.setCenter(center);
        if (chat != null) {
            root.setRight(chat);
        }
    }

    private static TableColumn<PlayerResult, String> column(String title, Function<PlayerResult, String> value,
                                                            double width) {
        TableColumn<PlayerResult, String> col = new TableColumn<>(title);
        col.setCellValueFactory(c -> new ReadOnlyStringWrapper(value.apply(c.getValue())));
        col.setPrefWidth(width);
        col.setSortable(false);
        return col;
    }

    @Override
    public Parent root() {
        return root;
    }
}
