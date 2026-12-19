/*
 * JMCL Launcher
 * Copyright (C) 2026 xiesinian and liangchen
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package org.jackhuang.hmcl.ui.games;

import javafx.animation.AnimationTimer;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.TextAlignment;
import javafx.stage.Modality;
import javafx.stage.Stage;
import org.jackhuang.hmcl.ui.Controllers;
import org.jackhuang.hmcl.ui.multiplayer.LobbyProtocol;
import org.jackhuang.hmcl.ui.multiplayer.MultiplayerGame;
import org.jackhuang.hmcl.ui.multiplayer.MultiplayerSession;
import org.jetbrains.annotations.NotNullByDefault;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.Map;
import java.util.Random;

import static org.jackhuang.hmcl.util.i18n.I18n.i18n;

/// 内置的贪吃蛇小游戏。
///
/// 方向键 / WASD 控制方向，回车或空格在结束后重开，`ESC` 关闭窗口。
/// 从统一联机大厅进入时会实时上报比分、显示对手比分与游戏内聊天。
///
/// 所有方法都必须在 JavaFX 应用线程上调用。
@NotNullByDefault
public final class SnakeGame {

    /// 单个格子的边长（像素）。
    static final int CELL_SIZE = 20;

    /// 棋盘横向格子数。
    static final int COLUMNS = 24;

    /// 棋盘纵向格子数。
    static final int ROWS = 16;

    /// 随机放置食物用的随机数生成器。
    private static final Random RANDOM = new Random();

    private SnakeGame() {
    }

    /// 打开联机贪吃蛇窗口。
    ///
    /// 单机版贪吃蛇仍保留在 [org.jackhuang.hmcl.ui.EasterEggs] 彩蛋中，本类只提供
    /// 从统一联机大厅进入的入口。
    ///
    /// @param session 联机会话
    public static void showMultiplayer(MultiplayerSession session) {
        open(session);
    }

    /// 打开联机窗口。
    ///
    /// @param session 联机会话
    private static void open(MultiplayerSession session) {
        Canvas canvas = new Canvas(COLUMNS * CELL_SIZE, ROWS * CELL_SIZE);
        // Canvas 默认不可获得焦点，必须显式开启，否则收不到键盘事件
        canvas.setFocusTraversable(true);

        Label scoreLabel = new Label();
        scoreLabel.setTextFill(Color.WHITE);

        Label hint = new Label(i18n("easter_egg.snake.hint"));
        hint.setTextFill(Color.web("#bdbdbd"));
        HBox.setMargin(hint, new Insets(0, 0, 0, 12));

        HBox header = new HBox(8, scoreLabel, hint);
        header.setAlignment(Pos.CENTER_LEFT);
        header.setPadding(new Insets(8, 10, 8, 10));

        Label opponentLabel = new Label();
        opponentLabel.setTextFill(Color.web("#bdbdbd"));
        opponentLabel.setMinWidth(140);

        TextArea chatArea = new TextArea();
        chatArea.setEditable(false);
        chatArea.setWrapText(true);
        chatArea.setPrefRowCount(6);
        chatArea.setMaxWidth(260);
        TextField chatInput = new TextField();
        chatInput.setPromptText(i18n("lobby.room.chat"));
        chatInput.setMaxWidth(180);
        Button sendButton = new Button(i18n("lobby.room.send"));
        Runnable sendChat = () -> {
            String text = chatInput.getText();
            if (text != null && !text.isBlank()) {
                session.sendChat(text);
                chatInput.clear();
            }
        };
        sendButton.setOnAction(e -> sendChat.run());
        chatInput.setOnAction(e -> sendChat.run());
        HBox chatRow = new HBox(6, chatInput, sendButton);
        Label chatTitle = new Label(i18n("lobby.room.chat"));
        chatTitle.setTextFill(Color.web("#bdbdbd"));
        VBox chatBox = new VBox(4, chatTitle, chatArea, chatRow);
        VBox rightPanel = new VBox(10, opponentLabel, chatBox);
        rightPanel.setPadding(new Insets(0, 8, 8, 0));

        MultiplayerSession.Listener hud = new MultiplayerSession.Listener() {
            @Override
            public void onWelcome(MultiplayerGame game, String roomName, String hostName) {
            }

            @Override
            public void onMembers(Map<String, LobbyProtocol.MemberStatus> members) {
                StringBuilder sb = new StringBuilder();
                for (Map.Entry<String, LobbyProtocol.MemberStatus> entry : members.entrySet()) {
                    if (entry.getKey().equals(session.localName())) {
                        continue;
                    }
                    if (sb.length() > 0) {
                        sb.append("   ");
                    }
                    sb.append(entry.getKey()).append(": ").append(entry.getValue().score());
                }
                opponentLabel.setText(sb.length() == 0 ? "" : i18n("lobby.room.opponent", sb.toString()));
            }

            @Override
            public void onChat(String sender, String text) {
                chatArea.appendText(sender + ": " + text + "\n");
            }

            @Override
            public void onStart(String config) {
            }

            @Override
            public void onEnd(@Nullable String winner, Map<String, LobbyProtocol.MemberStatus> members) {
            }

            @Override
            public void onDisconnected() {
            }
        };
        session.addListener(hud);

        HBox body = new HBox(8, canvas, rightPanel);
        VBox root = new VBox(header, body);
        root.setStyle("-fx-background-color: #1b1b1f;");
        root.setFocusTraversable(true);

        Game game = new Game(canvas, scoreLabel, session);

        Stage stage = new Stage();
        stage.initOwner(Controllers.getStage());
        stage.initModality(Modality.NONE);
        stage.setTitle(i18n("easter_egg.snake.title"));
        stage.setResizable(false);

        MultiplayerSession.Listener finalHud = hud;
        Scene scene = new Scene(root);
        scene.setOnMousePressed(event -> canvas.requestFocus());

        // 在窗口级别捕获按键，避免焦点不在 Canvas 上时游戏收不到输入
        stage.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.ESCAPE) {
                game.stop();
                stage.close();
                return;
            }
            game.onKeyPressed(event.getCode());
            event.consume();
        });

        stage.setScene(scene);
        stage.setOnShown(event -> canvas.requestFocus());
        stage.setOnHidden(event -> {
            game.stop();
            session.removeListener(finalHud);
        });
        stage.show();
        stage.toFront();
        stage.requestFocus();
        Platform.runLater(canvas::requestFocus);
        game.start();
    }

    /// 贪吃蛇的游戏状态与绘制逻辑。
    private static final class Game {

        /// 绘制棋盘的画布。
        private final Canvas canvas;

        /// 显示当前得分的标签。
        private final Label scoreLabel;

        /// 联机会话，用于上报比分与结束。
        private final MultiplayerSession session;

        /// 蛇身，队首为蛇头。
        private final ArrayDeque<int[]> snake = new ArrayDeque<>();

        /// 推进循环使用的定时器。
        private final AnimationTimer timer;

        /// 当前移动方向（x 分量）。
        private int directionX = 1;

        /// 当前移动方向（y 分量）。
        private int directionY;

        /// 下一步待生效的方向（x 分量），禁止一步内掉头。
        private int pendingDirectionX = 1;

        /// 下一步待生效的方向（y 分量）。
        private int pendingDirectionY;

        /// 当前食物的格子坐标，`null` 表示尚未放置。
        private int @Nullable [] food;

        /// 当前得分。
        private int score;

        /// 是否已结束。
        private boolean gameOver;

        /// 是否已开始（按下方向键后开始移动）。
        private boolean started;

        /// 是否已向会话上报过结束，避免重复发送。
        private boolean doneReported;

        /// 上一次推进的时间戳（纳秒）。
        private long lastStepNanos;

        /// 创建一个贪吃蛇游戏。
        ///
        /// @param canvas 绘制棋盘的画布
        /// @param scoreLabel 显示得分的标签
        /// @param session 联机会话
        Game(Canvas canvas, Label scoreLabel, MultiplayerSession session) {
            this.canvas = canvas;
            this.scoreLabel = scoreLabel;
            this.session = session;
            this.timer = new AnimationTimer() {
                @Override
                public void handle(long now) {
                    if (lastStepNanos == 0) {
                        lastStepNanos = now;
                    }
                    if (now - lastStepNanos >= 130_000_000L) {
                        lastStepNanos = now;
                        step();
                    }
                }
            };
            reset();
        }

        /// 启动推进循环。
        void start() {
            timer.start();
        }

        /// 停止推进循环。
        void stop() {
            timer.stop();
        }

        /// 重新开始：清空蛇身并放置新的食物。
        private void reset() {
            snake.clear();
            int startX = COLUMNS / 2;
            int startY = ROWS / 2;
            // 蛇头必须位于最右端、蛇身向左延伸，否则初始向右移动会立刻撞上自己的身体
            snake.addFirst(new int[]{startX, startY});
            for (int i = 1; i < 4; i++) {
                snake.addLast(new int[]{startX - i, startY});
            }
            directionX = 1;
            directionY = 0;
            pendingDirectionX = 1;
            pendingDirectionY = 0;
            score = 0;
            gameOver = false;
            started = false;
            doneReported = false;
            lastStepNanos = 0;
            placeFood();
            updateScore();
            draw();
        }

        /// 处理方向键与 WASD 输入。
        ///
        /// @param code 按下的按键
        void onKeyPressed(KeyCode code) {
            switch (code) {
                case UP, W -> requestDirection(0, -1);
                case DOWN, S -> requestDirection(0, 1);
                case LEFT, A -> requestDirection(-1, 0);
                case RIGHT, D -> requestDirection(1, 0);
                case ENTER, SPACE -> {
                    if (gameOver) {
                        reset();
                    }
                }
                default -> {
                }
            }
        }

        /// 记录下一次移动方向，禁止一步之内掉头。
        ///
        /// @param x 方向 x 分量
        /// @param y 方向 y 分量
        private void requestDirection(int x, int y) {
            if (gameOver) {
                return;
            }
            if (directionX == -x && directionY == -y) {
                return;
            }
            pendingDirectionX = x;
            pendingDirectionY = y;
            started = true;
        }

        /// 推进一帧：移动蛇头，判断吃食物与碰撞。
        private void step() {
            if (gameOver || !started) {
                return;
            }

            directionX = pendingDirectionX;
            directionY = pendingDirectionY;

            int[] head = snake.peekFirst();
            int nextX = head[0] + directionX;
            int nextY = head[1] + directionY;

            boolean hitWall = nextX < 0 || nextX >= COLUMNS || nextY < 0 || nextY >= ROWS;
            boolean hitBody = false;
            for (int[] body : snake) {
                if (body[0] == nextX && body[1] == nextY) {
                    hitBody = true;
                    break;
                }
            }

            if (hitWall || hitBody) {
                gameOver = true;
                reportDone();
                draw();
                return;
            }

            snake.addFirst(new int[]{nextX, nextY});
            if (food != null && nextX == food[0] && nextY == food[1]) {
                score++;
                updateScore();
                placeFood();
            } else {
                snake.removeLast();
            }

            draw();
        }

        /// 在空白格子上放置食物。
        private void placeFood() {
            while (true) {
                int x = RANDOM.nextInt(COLUMNS);
                int y = RANDOM.nextInt(ROWS);
                boolean occupied = false;
                for (int[] body : snake) {
                    if (body[0] == x && body[1] == y) {
                        occupied = true;
                        break;
                    }
                }
                if (!occupied) {
                    food = new int[]{x, y};
                    return;
                }
            }
        }

        /// 刷新分数文字，并把最新比分同步给联机会话。
        private void updateScore() {
            scoreLabel.setText(i18n("easter_egg.snake.score") + " " + score);
            if (!gameOver && !doneReported) {
                session.sendScore(score);
            }
        }

        /// 游戏结束时向会话上报最终得分（仅一次）。
        private void reportDone() {
            if (!doneReported) {
                doneReported = true;
                session.sendDone(score);
            }
        }

        /// 绘制背景、食物、蛇身与结束 / 开始提示。
        private void draw() {
            GraphicsContext gc = canvas.getGraphicsContext2D();

            gc.setFill(Color.web("#26262c"));
            gc.fillRect(0, 0, canvas.getWidth(), canvas.getHeight());

            gc.setStroke(Color.web("#32323a"));
            gc.setLineWidth(1);
            for (int x = 0; x <= COLUMNS; x++) {
                gc.strokeLine(x * CELL_SIZE, 0, x * CELL_SIZE, canvas.getHeight());
            }
            for (int y = 0; y <= ROWS; y++) {
                gc.strokeLine(0, y * CELL_SIZE, canvas.getWidth(), y * CELL_SIZE);
            }

            if (food != null) {
                gc.setFill(Color.web("#d9534f"));
                gc.fillRoundRect(food[0] * CELL_SIZE + 2, food[1] * CELL_SIZE + 2,
                        CELL_SIZE - 4, CELL_SIZE - 4, 6, 6);
            }

            boolean isHead = true;
            for (int[] body : snake) {
                gc.setFill(isHead ? Color.web("#8bd66f") : Color.web("#6cbf59"));
                gc.fillRoundRect(body[0] * CELL_SIZE + 1, body[1] * CELL_SIZE + 1,
                        CELL_SIZE - 2, CELL_SIZE - 2, 5, 5);
                isHead = false;
            }

            if (gameOver) {
                gc.setFill(Color.rgb(0, 0, 0, 0.55));
                gc.fillRect(0, 0, canvas.getWidth(), canvas.getHeight());
                gc.setFill(Color.WHITE);
                gc.setFont(Font.font(22));
                gc.setTextAlign(TextAlignment.CENTER);
                gc.fillText(i18n("easter_egg.snake.game_over"), canvas.getWidth() / 2, canvas.getHeight() / 2 - 8);
                gc.setFont(Font.font(14));
                gc.fillText(i18n("easter_egg.snake.restart"), canvas.getWidth() / 2, canvas.getHeight() / 2 + 22);
            } else if (!started) {
                gc.setFill(Color.WHITE);
                gc.setFont(Font.font(16));
                gc.setTextAlign(TextAlignment.CENTER);
                gc.fillText(i18n("easter_egg.snake.start"), canvas.getWidth() / 2, canvas.getHeight() / 2 + 6);
            }
        }
    }
}
