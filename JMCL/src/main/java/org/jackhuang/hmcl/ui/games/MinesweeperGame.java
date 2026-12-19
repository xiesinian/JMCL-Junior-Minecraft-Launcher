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

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.TextAlignment;
import javafx.stage.Modality;
import javafx.stage.Stage;
import org.jackhuang.hmcl.ui.Controllers;
import org.jetbrains.annotations.NotNullByDefault;
import org.jetbrains.annotations.Unmodifiable;

import java.util.ArrayDeque;
import java.util.Random;

import static org.jackhuang.hmcl.util.i18n.I18n.i18n;

/// 内置的扫雷小游戏。
///
/// 左键翻开格子，右键插旗，按 `R` 重新开始，按 `ESC` 关闭窗口。
/// 第一次点击永远不会踩到雷：布雷发生在第一次翻格之后，并避开点击位置及其周围八格。
///
/// 所有方法都必须在 JavaFX 应用线程上调用。
@NotNullByDefault
public final class MinesweeperGame {

    /// 棋盘列数。
    private static final int COLUMNS = 12;

    /// 棋盘行数。
    private static final int ROWS = 9;

    /// 单个格子的边长（像素）。
    private static final int CELL_SIZE = 34;

    /// 雷的数量。
    private static final int MINE_COUNT = 16;

    /// 用于布雷与随机装饰的随机数生成器。
    private static final Random RANDOM = new Random();

    /// 数字 1-8 的颜色，与 Minecraft 中的数字方块配色接近。
    private static final Color @Unmodifiable [] NUMBER_COLORS = {
            Color.web("#4a7ecb"), // 1
            Color.web("#3f8f4a"), // 2
            Color.web("#c0392b"), // 3
            Color.web("#2c3e8f"), // 4
            Color.web("#8e2f2f"), // 5
            Color.web("#1f8f8f"), // 6
            Color.web("#1b1b1b"), // 7
            Color.web("#5f5f5f")  // 8
    };

    private MinesweeperGame() {
    }

    /// 打开扫雷窗口。
    public static void show() {
        Canvas canvas = new Canvas(COLUMNS * CELL_SIZE, ROWS * CELL_SIZE);
        Label statusLabel = new Label();
        statusLabel.setTextFill(Color.WHITE);

        Label hint = new Label(i18n("games.minesweeper.hint"));
        hint.setTextFill(Color.web("#bdbdbd"));

        HBox header = new HBox(12, statusLabel, hint);
        header.setAlignment(Pos.CENTER_LEFT);
        header.setPadding(new Insets(8, 10, 8, 10));

        VBox root = new VBox(header, canvas);
        root.setStyle("-fx-background-color: #1b1b1f;");

        Board board = new Board(canvas, statusLabel);
        canvas.setOnMousePressed(event -> {
            int column = (int) (event.getX() / CELL_SIZE);
            int row = (int) (event.getY() / CELL_SIZE);
            if (column < 0 || column >= COLUMNS || row < 0 || row >= ROWS) {
                return;
            }
            if (event.getButton() == MouseButton.SECONDARY) {
                board.toggleFlag(column, row);
            } else if (event.getButton() == MouseButton.PRIMARY) {
                board.reveal(column, row);
            }
        });

        Stage stage = new Stage();
        stage.initOwner(Controllers.getStage());
        stage.initModality(Modality.NONE);
        stage.setTitle(i18n("games.minesweeper.title"));
        stage.setResizable(false);

        Scene scene = new Scene(root);
        stage.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.ESCAPE) {
                stage.close();
            } else if (event.getCode() == KeyCode.R) {
                board.reset();
            }
            event.consume();
        });

        stage.setScene(scene);
        stage.show();
        stage.toFront();
        stage.requestFocus();
    }

    /// 扫雷棋盘的状态与绘制逻辑。
    private static final class Board {

        /// 绘制棋盘的画布。
        private final Canvas canvas;

        /// 显示剩余雷数与结果的状态标签。
        private final Label statusLabel;

        /// 每个格子是否有雷。
        private final boolean[] mines = new boolean[COLUMNS * ROWS];

        /// 每个格子是否已翻开。
        private final boolean[] revealed = new boolean[COLUMNS * ROWS];

        /// 每个格子是否已插旗。
        private final boolean[] flagged = new boolean[COLUMNS * ROWS];

        /// 已翻开的格子数量，用于判断胜利。
        private int revealedCount;

        /// 是否已经布雷。
        private boolean generated;

        /// 是否已经踩雷。
        private boolean gameOver;

        /// 是否已经扫雷成功。
        private boolean won;

        /// 踩中的雷所在格子的下标，未踩雷时为 `-1`。
        private int explodedIndex = -1;

        /// 创建一个空棋盘。
        ///
        /// @param canvas 绘制棋盘的画布
        /// @param statusLabel 显示状态的状态标签
        Board(Canvas canvas, Label statusLabel) {
            this.canvas = canvas;
            this.statusLabel = statusLabel;
            reset();
        }

        /// 清空棋盘并恢复初始状态。
        void reset() {
            java.util.Arrays.fill(mines, false);
            java.util.Arrays.fill(revealed, false);
            java.util.Arrays.fill(flagged, false);
            revealedCount = 0;
            generated = false;
            gameOver = false;
            won = false;
            explodedIndex = -1;
            updateStatus();
            draw();
        }

        /// 在第一次点击之后布雷，避开点击位置周围九格。
        ///
        /// @param safeColumn 第一次点击的列
        /// @param safeRow 第一次点击的行
        private void generateMines(int safeColumn, int safeRow) {
            int placed = 0;
            while (placed < MINE_COUNT) {
                int column = RANDOM.nextInt(COLUMNS);
                int row = RANDOM.nextInt(ROWS);
                // 第一次点击及其周围九格必须是安全的，否则玩家第一步就可能无解
                if (Math.abs(column - safeColumn) <= 1 && Math.abs(row - safeRow) <= 1) {
                    continue;
                }
                int index = row * COLUMNS + column;
                if (!mines[index]) {
                    mines[index] = true;
                    placed++;
                }
            }
            generated = true;
        }

        /// 切换指定格子的插旗状态。
        ///
        /// @param column 列
        /// @param row 行
        void toggleFlag(int column, int row) {
            if (gameOver || won) {
                return;
            }
            int index = row * COLUMNS + column;
            if (revealed[index]) {
                return;
            }
            flagged[index] = !flagged[index];
            updateStatus();
            draw();
        }

        /// 翻开指定格子；踩雷时结束游戏。
        ///
        /// @param column 列
        /// @param row 行
        void reveal(int column, int row) {
            if (gameOver || won) {
                return;
            }
            int index = row * COLUMNS + column;
            if (flagged[index] || revealed[index]) {
                return;
            }
            if (!generated) {
                generateMines(column, row);
            }
            if (mines[index]) {
                explodedIndex = index;
                gameOver = true;
                revealAllMines();
                updateStatus();
                draw();
                return;
            }
            floodReveal(column, row);
            checkWin();
            updateStatus();
            draw();
        }

        /// 从指定格子开始，连锁翻开所有相邻的空白格。
        ///
        /// @param column 起始列
        /// @param row 起始行
        private void floodReveal(int column, int row) {
            ArrayDeque<int[]> queue = new ArrayDeque<>();
            queue.add(new int[]{column, row});
            while (!queue.isEmpty()) {
                int[] current = queue.poll();
                int index = current[1] * COLUMNS + current[0];
                if (revealed[index] || flagged[index]) {
                    continue;
                }
                revealed[index] = true;
                revealedCount++;
                // 只有周围没有雷的空白格才会继续向外扩散
                if (countAdjacentMines(current[0], current[1]) == 0) {
                    for (int dy = -1; dy <= 1; dy++) {
                        for (int dx = -1; dx <= 1; dx++) {
                            if (dx == 0 && dy == 0) {
                                continue;
                            }
                            int nextColumn = current[0] + dx;
                            int nextRow = current[1] + dy;
                            if (nextColumn >= 0 && nextColumn < COLUMNS && nextRow >= 0 && nextRow < ROWS) {
                                queue.add(new int[]{nextColumn, nextRow});
                            }
                        }
                    }
                }
            }
        }

        /// 踩雷后显示所有雷。
        private void revealAllMines() {
            for (int index = 0; index < mines.length; index++) {
                if (mines[index]) {
                    revealed[index] = true;
                }
            }
        }

        /// 统计指定格子周围八格中的雷数。
        ///
        /// @param column 列
        /// @param row 行
        /// @return 周围雷的数量
        private int countAdjacentMines(int column, int row) {
            int count = 0;
            for (int dy = -1; dy <= 1; dy++) {
                for (int dx = -1; dx <= 1; dx++) {
                    if (dx == 0 && dy == 0) {
                        continue;
                    }
                    int nextColumn = column + dx;
                    int nextRow = row + dy;
                    if (nextColumn >= 0 && nextColumn < COLUMNS && nextRow >= 0 && nextRow < ROWS
                            && mines[nextRow * COLUMNS + nextColumn]) {
                        count++;
                    }
                }
            }
            return count;
        }

        /// 检查是否已翻开所有非雷格子。
        private void checkWin() {
            if (revealedCount == COLUMNS * ROWS - MINE_COUNT) {
                won = true;
            }
        }

        /// 刷新状态标签文字。
        private void updateStatus() {
            if (won) {
                statusLabel.setText(i18n("games.minesweeper.win"));
            } else if (gameOver) {
                statusLabel.setText(i18n("games.minesweeper.lose"));
            } else {
                int flags = 0;
                for (boolean value : flagged) {
                    if (value) {
                        flags++;
                    }
                }
                statusLabel.setText(i18n("games.minesweeper.mines") + " " + (MINE_COUNT - flags));
            }
        }

        /// 绘制整个棋盘。
        private void draw() {
            GraphicsContext gc = canvas.getGraphicsContext2D();
            gc.setTextAlign(TextAlignment.CENTER);

            for (int row = 0; row < ROWS; row++) {
                for (int column = 0; column < COLUMNS; column++) {
                    int index = row * COLUMNS + column;
                    double x = column * CELL_SIZE;
                    double y = row * CELL_SIZE;

                    if (!revealed[index]) {
                        // 未翻开的格子画成带高光与阴影的立体方块
                        gc.setFill(Color.web("#4c4c55"));
                        gc.fillRect(x, y, CELL_SIZE, CELL_SIZE);
                        gc.setFill(Color.web("#6a6a75"));
                        gc.fillPolygon(new double[]{x, x + CELL_SIZE, x + CELL_SIZE},
                                new double[]{y, y, y + CELL_SIZE}, 3);
                        gc.setFill(Color.web("#3a3a42"));
                        gc.fillPolygon(new double[]{x, x + CELL_SIZE, x},
                                new double[]{y, y + CELL_SIZE, y + CELL_SIZE}, 3);

                        if (flagged[index]) {
                            gc.setFill(Color.web("#d9534f"));
                            gc.fillOval(x + 10, y + 7, 12, 12);
                            gc.setFill(Color.web("#e8e8e8"));
                            gc.fillRect(x + 16, y + 8, 2, 16);
                        }
                    } else {
                        boolean exploded = index == explodedIndex;
                        gc.setFill(exploded ? Color.web("#8f2b2b") : Color.web("#24242b"));
                        gc.fillRect(x, y, CELL_SIZE, CELL_SIZE);
                        gc.setStroke(Color.web("#32323a"));
                        gc.strokeRect(x + 0.5, y + 0.5, CELL_SIZE - 1, CELL_SIZE - 1);

                        if (mines[index]) {
                            gc.setFill(Color.web("#151515"));
                            gc.fillOval(x + 8, y + 8, CELL_SIZE - 16, CELL_SIZE - 16);
                            gc.setStroke(Color.web("#151515"));
                            gc.setLineWidth(2);
                            gc.strokeLine(x + 7, y + CELL_SIZE / 2.0, x + CELL_SIZE - 7, y + CELL_SIZE / 2.0);
                            gc.strokeLine(x + CELL_SIZE / 2.0, y + 7, x + CELL_SIZE / 2.0, y + CELL_SIZE - 7);
                        } else {
                            int adjacent = countAdjacentMines(column, row);
                            if (adjacent > 0) {
                                gc.setFill(NUMBER_COLORS[Math.min(adjacent, NUMBER_COLORS.length) - 1]);
                                gc.setFont(Font.font("Consolas", 18));
                                gc.fillText(Integer.toString(adjacent),
                                        x + CELL_SIZE / 2.0, y + CELL_SIZE / 2.0 + 6);
                            }
                        }
                    }
                }
            }
        }
    }
}
