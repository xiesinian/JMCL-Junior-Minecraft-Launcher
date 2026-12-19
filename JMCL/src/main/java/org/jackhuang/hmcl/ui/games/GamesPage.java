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

import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.geometry.Insets;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.VBox;
import org.jackhuang.hmcl.ui.EasterEggs;
import org.jackhuang.hmcl.ui.FXUtils;
import org.jackhuang.hmcl.ui.SVG;
import org.jackhuang.hmcl.ui.construct.ComponentList;
import org.jackhuang.hmcl.ui.construct.LineButton;
import org.jackhuang.hmcl.ui.decorator.DecoratorAnimatedPage;
import org.jackhuang.hmcl.ui.decorator.DecoratorPage;
import org.jetbrains.annotations.NotNullByDefault;

import static org.jackhuang.hmcl.util.i18n.I18n.i18n;

/// 小游戏页面：列出内置的扫雷、俄罗斯方块，以及隐藏的贪吃蛇彩蛋。
///
/// 每个条目都会打开一个独立的游戏窗口，关闭窗口即可回到启动器。
@NotNullByDefault
public final class GamesPage extends DecoratorAnimatedPage implements DecoratorPage {

    /// 页面标题栏状态。
    private final ReadOnlyObjectWrapper<State> state =
            new ReadOnlyObjectWrapper<>(State.fromTitle(i18n("games.title"), -1));

    /// 创建小游戏页面。
    public GamesPage() {
        Label header = new Label(i18n("games.subtitle"));
        header.setWrapText(true);
        header.getStyleClass().add("subtitle-label");

        ComponentList gameList = new ComponentList();
        gameList.getContent().setAll(
                createGameEntry(SVG.FORT, i18n("games.minesweeper"), i18n("games.minesweeper.desc"),
                        MinesweeperGame::show),
                createGameEntry(SVG.SCHEMA, i18n("games.tetris"), i18n("games.tetris.desc"),
                        TetrisGame::show),
                createGameEntry(SVG.GAMEPAD, i18n("games.snake"), i18n("games.snake.desc"),
                        EasterEggs::showSnakeGame));

        VBox content = new VBox(12, header, gameList);
        content.setPadding(new Insets(20));

        ScrollPane scrollPane = new ScrollPane(content);
        scrollPane.setFitToWidth(true);
        FXUtils.smoothScrolling(scrollPane);
        setCenter(scrollPane);
    }

    /// 创建一个游戏入口按钮。
    ///
    /// @param icon 条目左侧图标
    /// @param title 游戏名称
    /// @param description 游戏说明
    /// @param action 点击后执行的动作
    /// @return 配置好的入口按钮
    private static LineButton createGameEntry(SVG icon, String title, String description, Runnable action) {
        LineButton button = new LineButton();
        button.setLargeTitle(true);
        button.setLeading(icon, 24);
        button.setTitle(title);
        button.setSubtitle(description);
        button.setTrailingIcon(SVG.ARROW_FORWARD);
        button.setOnAction(event -> action.run());
        return button;
    }

    /// 返回页面标题栏状态。
    @Override
    public ReadOnlyObjectProperty<State> stateProperty() {
        return state.getReadOnlyProperty();
    }
}
