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

import java.net.InetAddress;

/// 局域网里发现的一个联机房间。
///
/// @param game 房间游戏类型
/// @param name 房间名
/// @param hostName 房主的游戏用户名
/// @param address 房主的局域网地址
/// @param port 房主 TCP 服务端口
@NotNullByDefault
public record LobbyRoom(
        MultiplayerGame game,
        String name,
        String hostName,
        InetAddress address,
        int port
) {
}
