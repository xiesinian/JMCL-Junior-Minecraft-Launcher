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

import org.jetbrains.annotations.NotNullByDefault;

/// 隐藏功能的解锁码与解锁状态。
///
/// 纸牌（斗地主）默认不出现在小游戏页面与联机大厅中，需要分别输入解锁码：
/// - 小游戏页面输入 [#CARDS_CODE] 解锁单机纸牌入口；
/// - 联机大厅输入 [#LOBBY_LANDLORD_CODE] 后，大厅才会显示斗地主房间与建房选项。
///
/// 解锁状态仅保存在内存中，重启启动器后需要重新输入。
@NotNullByDefault
public final class GameUnlocks {

    /// 小游戏页面解锁纸牌的口令。
    public static final String CARDS_CODE = "877f0292aa96401e327fea64f1d500e1";

    /// 联机大厅解锁斗地主的口令。
    public static final String LOBBY_LANDLORD_CODE = "90312f69c72897ec16e11b653ee0d425";

    /// 纸牌入口是否已解锁。
    private static volatile boolean cardsUnlocked;

    /// 大厅斗地主是否已解锁。
    private static volatile boolean lobbyLandlordUnlocked;

    private GameUnlocks() {
    }

    /// 纸牌入口是否已解锁。
    ///
    /// @return 已解锁返回 true
    public static boolean isCardsUnlocked() {
        return cardsUnlocked;
    }

    /// 大厅斗地主是否已解锁。
    ///
    /// @return 已解锁返回 true
    public static boolean isLobbyLandlordUnlocked() {
        return lobbyLandlordUnlocked;
    }

    /// 尝试用小游戏页面的口令解锁纸牌。
    ///
    /// @param input 用户输入
    /// @return 口令正确返回 true
    public static boolean tryUnlockCards(String input) {
        if (CARDS_CODE.equals(input == null ? null : input.trim())) {
            cardsUnlocked = true;
        }
        return cardsUnlocked;
    }

    /// 尝试用大厅口令解锁斗地主。
    ///
    /// @param input 用户输入
    /// @return 口令正确返回 true
    public static boolean tryUnlockLobbyLandlord(String input) {
        if (LOBBY_LANDLORD_CODE.equals(input == null ? null : input.trim())) {
            lobbyLandlordUnlocked = true;
        }
        return lobbyLandlordUnlocked;
    }
}
