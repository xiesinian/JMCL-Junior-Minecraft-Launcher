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
import org.jetbrains.annotations.Unmodifiable;

import java.util.Arrays;
import java.util.Map;
import java.util.Random;

import static org.jackhuang.hmcl.util.i18n.I18n.i18n;

/// 内置的俄罗斯方块小游戏。
///
/// 方向键左右移动、向上旋转、向下软降，空格直落，`P` 暂停，`R` 重新开始，`ESC` 关闭窗口。
///
/// 所有方法都必须在 JavaFX 应用线程上调用。
@NotNullByDefault
public final class TetrisGame {

    /// 棋盘列数。
    private static final int COLUMNS = 10;

    /// 棋盘行数。
    private static final int ROWS = 20;

    /// 单个格子的边长（像素）。
    private static final int CELL_SIZE = 26;

    /// 七种方块的形状与颜色。
    private static final @Unmodifiable Shape @Unmodifiable [] SHAPES = {
            new Shape(Color.web("#4fd6e0"), new int[][]{
                    {0, 0, 0, 0},
                    {1, 1, 1, 1},
                    {0, 0, 0, 0},
                    {0, 0, 0, 0}}),
            new Shape(Color.web("#e8d44d"), new int[][]{
                    {0, 1, 1, 0},
                    {0, 1, 1, 0},
                    {0, 0, 0, 0},
                    {0, 0, 0, 0}}),
            new Shape(Color.web("#a35fd6"), new int[][]{
                    {0, 1, 0, 0},
                    {1, 1, 1, 0},
                    {0, 0, 0, 0},
                    {0, 0, 0, 0}}),
            new Shape(Color.web("#5fd66f"), new int[][]{
                    {0, 1, 1, 0},
                    {1, 1, 0, 0},
                    {0, 0, 0, 0},
                    {0, 0, 0, 0}}),
            new Shape(Color.web("#d65f5f"), new int[][]{
                    {1, 1, 0, 0},
                    {0, 1, 1, 0},
                    {0, 0, 0, 0},
                    {0, 0, 0, 0}}),
            new Shape(Color.web("#5f7fd6"), new int[][]{
                    {1, 0, 0, 0},
                    {1, 1, 1, 0},
                    {0, 0, 0, 0},
                    {0, 0, 0, 0}}),
            new Shape(Color.web("#d69a4f"), new int[][]{
                    {0, 0, 1, 0},
                    {1, 1, 1, 0},
                    {0, 0, 0, 0},
                    {0, 0, 0, 0}})
    };

    /// 用于随机选择方块。
    private static final Random RANDOM = new Random();

    private TetrisGame() {
    }

    /// 打开俄罗斯方块窗口。
    public static void show() {
        Canvas canvas = new Canvas(COLUMNS * CELL_SIZE, ROWS * CELL_SIZE);
        Label statusLabel = new Label();
        statusLabel.setTextFill(Color.WHITE);

        Label hint = new Label(i18n("games.tetris.hint"));
        hint.setTextFill(Color.web("#bdbdbd"));

        HBox header = new HBox(12, statusLabel, hint);
        header.setAlignment(Pos.CENTER_LEFT);
        header.setPadding(new Insets(8, 10, 8, 10));

        VBox root = new VBox(header, canvas);
        root.setStyle("-fx-background-color: #1b1b1f;");

        Board board = new Board(canvas, statusLabel);

        Stage stage = new Stage();
        stage.initOwner(Controllers.getStage());
        stage.initModality(Modality.NONE);
        stage.setTitle(i18n("games.tetris.title"));
        stage.setResizable(false);

        Scene scene = new Scene(root);
        stage.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.ESCAPE) {
                board.stop();
                stage.close();
                return;
            }
            board.onKeyPressed(event.getCode());
            event.consume();
        });

        stage.setScene(scene);
        stage.setOnHidden(event -> board.stop());
        stage.show();
        stage.toFront();
        stage.requestFocus();
        board.start();
    }

    /// 打开俄罗斯方块联机窗口：实时上报本机比分、显示对手比分与游戏内聊天。
    ///
    /// 胜负结算由大厅统一弹窗，本窗口只负责 HUD 与输入。
    ///
    /// @param session 联机会话
    public static void showMultiplayer(MultiplayerSession session) {
        Canvas canvas = new Canvas(COLUMNS * CELL_SIZE, ROWS * CELL_SIZE);
        Label statusLabel = new Label();
        statusLabel.setTextFill(Color.WHITE);

        Label opponentLabel = new Label();
        opponentLabel.setTextFill(Color.web("#bdbdbd"));
        opponentLabel.setMinWidth(160);

        TextArea chatArea = new TextArea();
        chatArea.setEditable(false);
        chatArea.setWrapText(true);
        chatArea.setPrefRowCount(6);
        chatArea.setMaxWidth(280);
        TextField chatInput = new TextField();
        chatInput.setPromptText(i18n("lobby.room.chat"));
        chatInput.setMaxWidth(200);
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

        Label hint = new Label(i18n("games.tetris.hint"));
        hint.setTextFill(Color.web("#bdbdbd"));
        HBox header = new HBox(12, statusLabel, hint);
        header.setAlignment(Pos.CENTER_LEFT);
        header.setPadding(new Insets(8, 10, 8, 10));

        HBox body = new HBox(8, canvas, rightPanel);
        VBox root = new VBox(header, body);
        root.setStyle("-fx-background-color: #1b1b1f;");

        // HUD 监听者：只更新比分与聊天，胜负弹窗交给大厅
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

        Board board = new Board(canvas, statusLabel, session);

        Stage stage = new Stage();
        stage.initOwner(Controllers.getStage());
        stage.initModality(Modality.NONE);
        stage.setTitle(i18n("games.tetris.title"));
        stage.setResizable(false);

        Scene scene = new Scene(root);
        stage.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.ESCAPE) {
                board.stop();
                stage.close();
                return;
            }
            board.onKeyPressed(event.getCode());
            event.consume();
        });

        stage.setScene(scene);
        stage.setOnHidden(event -> {
            board.stop();
            session.removeListener(hud);
        });
        stage.show();
        stage.toFront();
        stage.requestFocus();
        board.start();
    }

    /// 方块形状定义。
    ///
    /// @param color 方块颜色
    /// @param matrix 4×4 的方块矩阵，`1` 表示该格有方块
    private record Shape(Color color, int[][] matrix) {
    }

    /// 俄罗斯方块的棋盘状态、下落循环与绘制逻辑。
    private static final class Board {

        /// 绘制棋盘的画布。
        private final Canvas canvas;

        /// 显示分数、行数与等级的状态标签。
        private final Label statusLabel;

        /// 联机会话（单机为 `null`），用于上报比分与结束。
        private final @Nullable MultiplayerSession session;

        /// 是否已上报过本局结束，避免重复发送。
        private boolean doneReported;

        /// 已固定的方块，存放方块颜色，`null` 表示空。
        private final Color[][] board = new Color[ROWS][COLUMNS];

        /// 下落循环使用的定时器。
        private final AnimationTimer timer;

        /// 当前方块的颜色。
        private Color currentColor = Color.WHITE;

        /// 当前方块的 4×4 矩阵。
        private int[][] currentMatrix = new int[4][4];

        /// 当前方块左上角所在的列。
        private int pieceX;

        /// 当前方块左上角所在的行。
        private int pieceY;

        /// 当前得分。
        private int score;

        /// 已经消除的行数。
        private int lines;

        /// 上一次自然下落的时间戳（纳秒）。
        private long lastDropNanos;

        /// 是否已经结束。
        private boolean gameOver;

        /// 是否处于暂停状态。
        private boolean paused;

        /// 创建一个单机棋盘。
        ///
        /// @param canvas 绘制棋盘的画布
        /// @param statusLabel 显示状态的状态标签
        Board(Canvas canvas, Label statusLabel) {
            this(canvas, statusLabel, null);
        }

        /// 创建一个棋盘。
        ///
        /// @param canvas 绘制棋盘的画布
        /// @param statusLabel 显示状态的状态标签
        /// @param session 联机会话，单机模式传 `null`
        Board(Canvas canvas, Label statusLabel, @Nullable MultiplayerSession session) {
            this.canvas = canvas;
            this.statusLabel = statusLabel;
            this.session = session;
            this.timer = new AnimationTimer() {
                @Override
                public void handle(long now) {
                    if (paused || gameOver) {
                        return;
                    }
                    if (lastDropNanos == 0) {
                        lastDropNanos = now;
                    }
                    if (now - lastDropNanos >= dropIntervalNanos()) {
                        lastDropNanos = now;
                        stepDown();
                    }
                }
            };
            reset();
        }

        /// 启动下落循环。
        void start() {
            timer.start();
        }

        /// 停止下落循环。
        void stop() {
            timer.stop();
        }

        /// 清空棋盘并生成第一个方块。
        void reset() {
            for (Color[] row : board) {
                Arrays.fill(row, null);
            }
            score = 0;
            lines = 0;
            gameOver = false;
            paused = false;
            doneReported = false;
            lastDropNanos = 0;
            spawn();
            updateStatus();
            draw();
        }

        /// 返回当前等级对应的自然下落间隔（纳秒）。
        ///
        /// @return 下落间隔
        private long dropIntervalNanos() {
            long millis = Math.max(100, 550 - level() * 45L);
            return millis * 1_000_000L;
        }

        /// 当前等级，由已消除的行数决定。
        ///
        /// @return 等级，从 1 开始
        private int level() {
            return lines / 10 + 1;
        }

        /// 随机生成一个新方块；若生成位置被占用则游戏结束。
        private void spawn() {
            Shape shape = SHAPES[RANDOM.nextInt(SHAPES.length)];
            currentColor = shape.color();
            currentMatrix = copyMatrix(shape.matrix());
            pieceX = COLUMNS / 2 - 2;
            pieceY = 0;
            if (collides(currentMatrix, pieceX, pieceY)) {
                gameOver = true;
            }
        }

        /// 处理键盘输入。
        ///
        /// @param code 按下的按键
        void onKeyPressed(KeyCode code) {
            switch (code) {
                case R -> reset();
                case P -> {
                    if (!gameOver) {
                        paused = !paused;
                        updateStatus();
                        draw();
                    }
                }
                case LEFT -> move(-1);
                case RIGHT -> move(1);
                case UP -> rotate();
                case DOWN -> {
                    if (!paused && !gameOver) {
                        if (moveDown()) {
                            score += 1;
                            updateStatus();
                        }
                        lastDropNanos = 0;
                        draw();
                    }
                }
                case SPACE -> hardDrop();
                default -> {
                }
            }
        }

        /// 水平移动当前方块。
        ///
        /// @param delta 移动方向，`-1` 向左、`1` 向右
        private void move(int delta) {
            if (paused || gameOver) {
                return;
            }
            if (!collides(currentMatrix, pieceX + delta, pieceY)) {
                pieceX += delta;
                draw();
            }
        }

        /// 顺时针旋转当前方块；旋转后越界时尝试左右微调。
        private void rotate() {
            if (paused || gameOver) {
                return;
            }
            int[][] rotated = rotateMatrix(currentMatrix);
            for (int offset : new int[]{0, -1, 1, -2, 2}) {
                if (!collides(rotated, pieceX + offset, pieceY)) {
                    currentMatrix = rotated;
                    pieceX += offset;
                    draw();
                    return;
                }
            }
        }

        /// 自然下落一格，落到底部时固定方块。
        private void stepDown() {
            if (!moveDown()) {
                lockPiece();
            }
            draw();
        }

        /// 尝试下落一格。
        ///
        /// @return 是否成功下落
        private boolean moveDown() {
            if (collides(currentMatrix, pieceX, pieceY + 1)) {
                return false;
            }
            pieceY++;
            return true;
        }

        /// 直接落到底部并固定。
        private void hardDrop() {
            if (paused || gameOver) {
                return;
            }
            while (!collides(currentMatrix, pieceX, pieceY + 1)) {
                pieceY++;
                score += 2;
            }
            lockPiece();
            updateStatus();
            draw();
        }

        /// 把当前方块固定到棋盘上，消除满行并生成下一个方块。
        private void lockPiece() {
            for (int y = 0; y < 4; y++) {
                for (int x = 0; x < 4; x++) {
                    if (currentMatrix[y][x] != 0) {
                        int boardX = pieceX + x;
                        int boardY = pieceY + y;
                        if (boardY >= 0 && boardY < ROWS && boardX >= 0 && boardX < COLUMNS) {
                            board[boardY][boardX] = currentColor;
                        }
                    }
                }
            }
            clearLines();
            spawn();
            if (gameOver) {
                updateStatus();
            }
        }

        /// 消除所有填满的行并累计得分。
        private void clearLines() {
            int cleared = 0;
            for (int y = ROWS - 1; y >= 0; y--) {
                boolean full = true;
                for (int x = 0; x < COLUMNS; x++) {
                    if (board[y][x] == null) {
                        full = false;
                        break;
                    }
                }
                if (full) {
                    // 把这一行以上的内容整体下移一行
                    for (int moveY = y; moveY > 0; moveY--) {
                        System.arraycopy(board[moveY - 1], 0, board[moveY], 0, COLUMNS);
                    }
                    Arrays.fill(board[0], null);
                    cleared++;
                    y++;
                }
            }
            if (cleared > 0) {
                lines += cleared;
                int[] baseScores = {0, 100, 300, 500, 800};
                score += baseScores[Math.min(cleared, 4)] * level();
                updateStatus();
            }
        }

        /// 判断方块在指定位置是否与边界或已固定方块冲突。
        ///
        /// @param matrix 方块矩阵
        /// @param x 左上角列
        /// @param y 左上角行
        /// @return 是否冲突
        private boolean collides(int[][] matrix, int x, int y) {
            for (int dy = 0; dy < 4; dy++) {
                for (int dx = 0; dx < 4; dx++) {
                    if (matrix[dy][dx] == 0) {
                        continue;
                    }
                    int boardX = x + dx;
                    int boardY = y + dy;
                    if (boardX < 0 || boardX >= COLUMNS || boardY >= ROWS) {
                        return true;
                    }
                    if (boardY >= 0 && board[boardY][boardX] != null) {
                        return true;
                    }
                }
            }
            return false;
        }

        /// 复制一个方块矩阵。
        ///
        /// @param matrix 原矩阵
        /// @return 逐行复制得到的新矩阵
        private static int[][] copyMatrix(int[][] matrix) {
            int[][] copy = new int[4][4];
            for (int y = 0; y < 4; y++) {
                System.arraycopy(matrix[y], 0, copy[y], 0, 4);
            }
            return copy;
        }

        /// 把矩阵顺时针旋转 90 度。
        ///
        /// @param matrix 原矩阵
        /// @return 旋转后的新矩阵
        private static int[][] rotateMatrix(int[][] matrix) {
            int[][] rotated = new int[4][4];
            for (int y = 0; y < 4; y++) {
                for (int x = 0; x < 4; x++) {
                    rotated[x][3 - y] = matrix[y][x];
                }
            }
            return rotated;
        }

        /// 刷新状态标签文字，并把最新比分同步给联机会话。
        private void updateStatus() {
            statusLabel.setText(i18n("games.tetris.score") + " " + score
                    + "   " + i18n("games.tetris.lines") + " " + lines
                    + "   " + i18n("games.tetris.level") + " " + level());
            if (session == null) {
                return;
            }
            // 游戏结束时上报最终得分并标记已结束，之后不再重复发送
            if (gameOver) {
                if (!doneReported) {
                    doneReported = true;
                    session.sendDone(score);
                }
            } else {
                session.sendScore(score);
            }
        }

        /// 绘制棋盘、当前方块与覆盖层提示。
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

            for (int y = 0; y < ROWS; y++) {
                for (int x = 0; x < COLUMNS; x++) {
                    if (board[y][x] != null) {
                        paintCell(gc, x, y, board[y][x]);
                    }
                }
            }

            for (int y = 0; y < 4; y++) {
                for (int x = 0; x < 4; x++) {
                    if (currentMatrix[y][x] != 0) {
                        int boardX = pieceX + x;
                        int boardY = pieceY + y;
                        if (boardY >= 0 && boardY < ROWS && boardX >= 0 && boardX < COLUMNS) {
                            paintCell(gc, boardX, boardY, currentColor);
                        }
                    }
                }
            }

            gc.setTextAlign(TextAlignment.CENTER);
            if (gameOver) {
                gc.setFill(Color.rgb(0, 0, 0, 0.6));
                gc.fillRect(0, 0, canvas.getWidth(), canvas.getHeight());
                gc.setFill(Color.WHITE);
                gc.setFont(Font.font(22));
                gc.fillText(i18n("games.tetris.game_over"), canvas.getWidth() / 2, canvas.getHeight() / 2 - 8);
                gc.setFont(Font.font(14));
                gc.fillText(i18n("games.tetris.restart"), canvas.getWidth() / 2, canvas.getHeight() / 2 + 22);
            } else if (paused) {
                gc.setFill(Color.rgb(0, 0, 0, 0.6));
                gc.fillRect(0, 0, canvas.getWidth(), canvas.getHeight());
                gc.setFill(Color.WHITE);
                gc.setFont(Font.font(20));
                gc.fillText(i18n("games.tetris.paused"), canvas.getWidth() / 2, canvas.getHeight() / 2 + 6);
            }
        }

        /// 绘制一个方块格。
        ///
        /// @param gc 绘图上下文
        /// @param x 列
        /// @param y 行
        /// @param color 方块颜色
        private static void paintCell(GraphicsContext gc, int x, int y, Color color) {
            double left = x * CELL_SIZE;
            double top = y * CELL_SIZE;
            gc.setFill(color);
            gc.fillRect(left + 1, top + 1, CELL_SIZE - 2, CELL_SIZE - 2);
            gc.setFill(Color.rgb(255, 255, 255, 0.25));
            gc.fillRect(left + 1, top + 1, CELL_SIZE - 2, 4);
            gc.setFill(Color.rgb(0, 0, 0, 0.2));
            gc.fillRect(left + 1, top + CELL_SIZE - 5, CELL_SIZE - 2, 4);
        }
    }
}
