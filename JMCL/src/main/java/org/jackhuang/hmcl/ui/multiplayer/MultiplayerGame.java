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
package org.jackhuang.hmcl.ui.multiplayer;

import org.jetbrains.annotations.NotNullByDefault;

/// 联机大厅支持的游戏类型。
///
/// 每个枚举值同时是网络协议里的游戏标识，不能随意改名。
@NotNullByDefault
public enum MultiplayerGame {

    /// 俄罗斯方块。
    TETRIS("games.tetris"),

    /// 贪吃蛇。
    SNAKE("games.snake"),

    /// 模拟工作台（挑战模式）。
    CRAFT("craft.title"),

    /// 斗地主（隐藏游戏，需在大厅输入解锁码）。
    LANDLORD("games.landlord");

    /// 对应 i18n 里的标题 key。
    private final String titleKey;

    /// @param titleKey 标题的 i18n key
    MultiplayerGame(String titleKey) {
        this.titleKey = titleKey;
    }

    /// 返回游戏标题的 i18n key。
    ///
    /// @return 标题 key
    public String titleKey() {
        return titleKey;
    }

    /// 按协议字符串解析游戏类型。
    ///
    /// @param key 协议字符串
    /// @return 匹配的枚举值，无法识别时返回 null
    public static MultiplayerGame fromKey(String key) {
        for (MultiplayerGame game : values()) {
            if (game.name().equals(key)) {
                return game;
            }
        }
        return null;
    }
}
