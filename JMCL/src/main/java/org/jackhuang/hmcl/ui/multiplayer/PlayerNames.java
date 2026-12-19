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

import org.jackhuang.hmcl.auth.Account;
import org.jackhuang.hmcl.setting.Accounts;
import org.jetbrains.annotations.NotNullByDefault;
import org.jetbrains.annotations.Nullable;

/// 解析本机玩家在联机房间里显示的名字。
///
/// 优先使用启动器里当前选中的游戏账号名（离线或正版），没有账号时才回退到系统用户名，
/// 避免联机列表里全是主机名。
@NotNullByDefault
public final class PlayerNames {

    /// 无可用名字时的兜底。
    public static final String FALLBACK = "Player";

    private PlayerNames() {
    }

    /// 返回当前应显示的玩家名。
    ///
    /// @return 游戏账号名，其次系统用户名，最后固定兜底
    public static String current() {
        Account selected = Accounts.getSelectedAccount();
        if (selected != null) {
            String profile = safe(selected.getProfileName());
            if (profile != null) {
                return profile;
            }
        }
        String system = safe(System.getProperty("user.name"));
        return system != null ? system : FALLBACK;
    }

    /// 把空字符串视为 null，并做协议安全过滤。
    ///
    /// @param raw 原始名字
    /// @return 过滤后的名字，空则 null
    private static @Nullable String safe(String raw) {
        if (raw == null) {
            return null;
        }
        String value = raw.trim();
        if (value.isEmpty()) {
            return null;
        }
        return LobbyProtocol.sanitize(value, null);
    }
}
