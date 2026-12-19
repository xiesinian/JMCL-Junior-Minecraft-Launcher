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
package org.jackhuang.hmcl.ui.craft.lan;

import org.jetbrains.annotations.NotNullByDefault;

import java.net.InetAddress;

/// 通过局域网广播发现的一个挑战房间。
///
/// @param name 房间名
/// @param address 房主地址
/// @param port 房主监听的 TCP 端口
@NotNullByDefault
public record LanRoom(String name, InetAddress address, int port) {

    /// 返回用于界面展示的地址文本。
    ///
    /// @return 形如 `192.168.1.5:34567` 的地址
    public String addressText() {
        return address.getHostAddress() + ":" + port;
    }
}
