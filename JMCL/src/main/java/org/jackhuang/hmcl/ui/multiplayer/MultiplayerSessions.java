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
import org.jetbrains.annotations.Nullable;

/// 当前活跃联机会话的全局持有者。
///
/// 联机大厅点开始后把会话放进这里，游戏窗口从这里取走会话；游戏结束或关闭时清理。
/// 同一时刻只允许一个活跃会话。
@NotNullByDefault
public final class MultiplayerSessions {

    /// 当前活跃会话。
    private static @Nullable MultiplayerSession active;

    private MultiplayerSessions() {
    }

    /// 激活一个会话（关闭旧的）。
    ///
    /// @param session 新会话
    public static synchronized void activate(MultiplayerSession session) {
        if (active != null && active != session) {
            active.close();
        }
        active = session;
    }

    /// 返回当前活跃会话。
    ///
    /// @return 会话，没有则 null
    public static synchronized @Nullable MultiplayerSession current() {
        return active;
    }

    /// 清理当前会话（不关闭，仅解除引用）。
    public static synchronized void clear() {
        active = null;
    }
}
