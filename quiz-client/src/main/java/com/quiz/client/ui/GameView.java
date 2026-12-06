package com.quiz.client.ui;

import com.quiz.client.QuizApp;
import com.quiz.client.demo.Autopilot;
import com.quiz.common.model.PowerUp;
import com.quiz.common.model.RoomInfo;
import com.quiz.common.protocol.GameMessage;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.ProgressBar;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Écran de jeu. Le chrono affiché est local (fluide) ; le serveur reste seul juge
 * du temps et de la bonne réponse.
 */
public final class GameView implements AppView {

    private static final String[] LETTERS = {"A", "B", "C", "D"};

    private final QuizApp app;
    private final String me;
    private final BorderPane root = new BorderPane();

    private final Label progress = new Label();
    private final Label topic = new Label();
    private final Label difficulty = new Label();
    private final ProgressBar timerBar = new ProgressBar(1);
    private final Label timerText = new Label();
    private final Label question = new Label();
    private final List<Button> answers = new ArrayList<>();
    private final Label feedback = new Label();
    private final Label explanation = new Label();
    private final Label score = new Label("0 pt");
    private final Label streak = new Label();
    private final Button fiftyFifty = new Button("50/50");
    private final Button doublePoints = new Button("x2 points");
    private final ListView<String> leaderboard = new ListView<>();

    private final Set<PowerUp> usedPowerUps = EnumSet.noneOf(PowerUp.class);
    private Timeline timer;
    private int questionIndex = -1;
    private Integer selected;
    private boolean revealed = true;

    public GameView(QuizApp app, RoomInfo room, ChatPane chat, GameMessage.GameStarting starting) {
        this.app = app;
        this.me = app.server().nickname();
        root.getStyleClass().add("app-root");

        // --- barre du haut : progression + chrono
        progress.getStyleClass().add("section-title");
        topic.getStyleClass().add("chip");
        difficulty.getStyleClass().add("muted");
        timerBar.setMaxWidth(Double.MAX_VALUE);
        timerBar.getStyleClass().add("timer-bar");
        HBox.setHgrow(timerBar, Priority.ALWAYS);
        timerText.getStyleClass().add("timer-text");
        HBox top = new HBox(14, progress, topic, difficulty, timerBar, timerText);
        top.setAlignment(Pos.CENTER_LEFT);
        top.getStyleClass().add("top-bar");

        // --- question + réponses
        question.getStyleClass().add("question");
        question.setWrapText(true);
        question.setMaxWidth(Double.MAX_VALUE);

        GridPane grid = new GridPane();
        grid.setHgap(14);
        grid.setVgap(14);
        for (int i = 0; i < 4; i++) {
            final int choice = i;
            Button b = new Button();
            b.getStyleClass().addAll("answer", "answer-" + i);
            b.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
            b.setWrapText(true);
            b.setOnAction(e -> answer(choice));
            GridPane.setHgrow(b, Priority.ALWAYS);
            GridPane.setVgrow(b, Priority.ALWAYS);
            grid.add(b, i % 2, i / 2);
            answers.add(b);
        }
        VBox.setVgrow(grid, Priority.ALWAYS);

        feedback.getStyleClass().add("feedback");
        explanation.getStyleClass().add("explanation");
        explanation.setWrapText(true);

        // --- bonus + score
        fiftyFifty.getStyleClass().add("powerup");
        doublePoints.getStyleClass().add("powerup");
        fiftyFifty.setOnAction(e -> usePowerUp(PowerUp.FIFTY_FIFTY, fiftyFifty));
        doublePoints.setOnAction(e -> usePowerUp(PowerUp.DOUBLE_POINTS, doublePoints));
        score.getStyleClass().add("score");
        streak.getStyleClass().add("streak");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox bottom = new HBox(12, new Label("Bonus :"), fiftyFifty, doublePoints, spacer, streak, score);
        bottom.setAlignment(Pos.CENTER_LEFT);

        VBox center = new VBox(16, question, grid, feedback, explanation, bottom);
        center.setPadding(new Insets(24));

        // --- colonne de droite : classement live (JMS) + chat (JMS)
        Label lbTitle = new Label("Classement en direct");
        lbTitle.getStyleClass().add("section-title");
        leaderboard.setPrefHeight(220);
        leaderboard.setPlaceholder(new Label("—"));
        VBox lbBox = new VBox(8, lbTitle, leaderboard);
        lbBox.setPadding(new Insets(12, 12, 0, 12));
        VBox right = new VBox(lbBox, chat);
        VBox.setVgrow(chat, Priority.ALWAYS);
        right.getStyleClass().add("sidebar");
        right.setPrefWidth(310);

        root.setTop(top);
        root.setCenter(center);
        root.setRight(right);

        leaderboard.getItems().setAll(room.connected().stream().map(n -> n + " — 0").toList());
        showCountdown(starting);
    }

    private void showCountdown(GameMessage.GameStarting starting) {
        progress.setText("Prêt ?");
        topic.setText(starting.totalQuestions() + " questions");
        setAnswersVisible(false);
        int[] left = {starting.countdownSeconds()};
        question.setText("La partie commence dans " + left[0] + "…");
        timer = new Timeline(new KeyFrame(Duration.seconds(1), e -> {
            left[0]--;
            if (left[0] > 0) {
                question.setText("La partie commence dans " + left[0] + "…");
            }
        }));
        timer.setCycleCount(starting.countdownSeconds());
        timer.play();
    }

    public void showQuestion(GameMessage.Question q) {
        stopTimer();
        questionIndex = q.index();
        selected = null;
        revealed = false;

        progress.setText("Question " + (q.index() + 1) + " / " + q.total());
        topic.setText(q.topic());
        difficulty.setText("★".repeat(Math.max(1, q.difficulty())) + "☆".repeat(Math.max(0, 3 - q.difficulty())));
        question.setText(q.text());
        feedback.setText("");
        explanation.setText("");
        setAnswersVisible(true);
        for (int i = 0; i < answers.size(); i++) {
            Button b = answers.get(i);
            b.getStyleClass().removeAll("correct", "wrong", "selected", "removed");
            boolean exists = i < q.choices().size();
            b.setVisible(exists);
            b.setDisable(!exists);
            b.setText(exists ? LETTERS[i] + "   " + q.choices().get(i) : "");
        }
        fiftyFifty.setDisable(usedPowerUps.contains(PowerUp.FIFTY_FIFTY));
        doublePoints.setDisable(usedPowerUps.contains(PowerUp.DOUBLE_POINTS));
        startTimer(q.seconds());
        autoPlay(q);
    }

    /** Mode démo : utilise éventuellement un bonus, puis répond après un délai « humain ». */
    private void autoPlay(GameMessage.Question q) {
        Autopilot auto = app.autopilot();
        if (auto == null) {
            return;
        }
        int index = q.index();
        double delay = auto.answerDelay(q.seconds());
        if (index == auto.fiftyAt()) {
            Autopilot.later(delay * 0.4, () -> {
                if (questionIndex == index) {
                    fiftyFifty.fire();
                }
            });
        }
        if (index == auto.doubleAt()) {
            Autopilot.later(delay * 0.4, () -> {
                if (questionIndex == index) {
                    doublePoints.fire();
                }
            });
        }
        Autopilot.later(delay, () -> {
            if (questionIndex != index || selected != null || revealed) {
                return;
            }
            List<Integer> available = new ArrayList<>();
            for (int i = 0; i < answers.size(); i++) {
                Button b = answers.get(i);
                if (b.isVisible() && !b.getStyleClass().contains("removed")) {
                    available.add(i);
                }
            }
            if (!available.isEmpty()) {
                answer(auto.pick(available));
            }
        });
    }

    private void startTimer(int seconds) {
        long end = System.nanoTime() + seconds * 1_000_000_000L;
        timerBar.getStyleClass().remove("timer-low");
        timer = new Timeline(new KeyFrame(Duration.millis(100), e -> {
            double remaining = Math.max(0, (end - System.nanoTime()) / 1e9);
            timerBar.setProgress(remaining / seconds);
            timerText.setText(String.format("%.0f s", Math.ceil(remaining)));
            if (remaining < 5 && !timerBar.getStyleClass().contains("timer-low")) {
                timerBar.getStyleClass().add("timer-low");
            }
            if (remaining <= 0) {
                stopTimer();
                if (selected == null && !revealed) {
                    lockAnswers();
                    feedback.setText("Temps écoulé !");
                }
            }
        }));
        timer.setCycleCount(Timeline.INDEFINITE);
        timer.play();
    }

    private void stopTimer() {
        if (timer != null) {
            timer.stop();
        }
    }

    private void answer(int choice) {
        if (selected != null || revealed) {
            return;
        }
        selected = choice;
        answers.get(choice).getStyleClass().add("selected");
        lockAnswers();
        feedback.setText("Réponse " + LETTERS[choice] + " envoyée…");
        app.send(new GameMessage.Answer(questionIndex, choice));
    }

    private void usePowerUp(PowerUp powerUp, Button button) {
        if (selected != null || revealed || usedPowerUps.contains(powerUp)) {
            return;
        }
        usedPowerUps.add(powerUp);
        button.setDisable(true);
        app.send(new GameMessage.UsePowerUp(questionIndex, powerUp));
    }

    public void onAnswerAccepted() {
        if (!revealed) {
            feedback.setText("Réponse enregistrée — en attente des autres joueurs…");
        }
    }

    public void applyFiftyFifty(GameMessage.FiftyFifty f) {
        if (f.questionIndex() != questionIndex) {
            return;
        }
        for (int i : f.removed()) {
            Button b = answers.get(i);
            b.getStyleClass().add("removed");
            b.setDisable(true);
        }
        feedback.setText("50/50 : deux mauvaises réponses retirées.");
    }

    public void onPowerUpActivated(PowerUp powerUp) {
        if (powerUp == PowerUp.DOUBLE_POINTS) {
            feedback.setText("x2 activé : cette question rapporte double !");
        }
    }

    public void showReveal(GameMessage.Reveal r) {
        if (r.questionIndex() != questionIndex) {
            return;
        }
        revealed = true;
        stopTimer();
        timerBar.setProgress(0);
        lockAnswers();
        answers.get(r.correctIndex()).getStyleClass().add("correct");
        if (selected != null && selected != r.correctIndex()) {
            answers.get(selected).getStyleClass().add("wrong");
        }
        if (r.correct()) {
            feedback.setText("Bonne réponse ! +" + r.pointsGained() + " points");
        } else if (selected == null) {
            feedback.setText("Pas de réponse… La bonne réponse était " + LETTERS[r.correctIndex()] + ".");
        } else {
            feedback.setText("Raté ! La bonne réponse était " + LETTERS[r.correctIndex()] + ".");
        }
        explanation.setText(r.explanation() == null ? "" : "Le saviez-vous ? " + r.explanation());
        score.setText(r.totalScore() + " pts");
        streak.setText(r.streak() >= 2 ? "⚡ Série de " + r.streak() : "");
    }

    public void updateLeaderboard(Map<String, Integer> scores) {
        List<String> rows = new ArrayList<>();
        int[] rank = {1};
        scores.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                .forEach(e -> rows.add(rank[0]++ + ". " + e.getKey() + (e.getKey().equals(me) ? " (vous)" : "")
                        + " — " + e.getValue()));
        leaderboard.getItems().setAll(rows);
    }

    public void showError(String message) {
        feedback.setText("⚠ " + message);
    }

    private void lockAnswers() {
        answers.forEach(b -> b.setDisable(true));
        fiftyFifty.setDisable(true);
        doublePoints.setDisable(true);
    }

    private void setAnswersVisible(boolean visible) {
        answers.forEach(b -> b.setVisible(visible));
    }

    @Override
    public Parent root() {
        return root;
    }

    @Override
    public void dispose() {
        stopTimer();
    }
}
