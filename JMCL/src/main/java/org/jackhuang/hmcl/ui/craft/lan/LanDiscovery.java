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

import java.io.Closeable;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;

import static org.jackhuang.hmcl.util.logging.Logger.LOG;

/// 局域网房间发现器。
///
/// 监听 UDP 广播端口，把收到的房间广播解析成 [#LanRoom] 并交给回调。回调运行在后台线程，
/// 调用方需要自行切换到 JavaFX 应用线程。
@NotNullByDefault
public final class LanDiscovery implements Closeable {

    /// 房间广播使用的 UDP 端口。
    public static final int DISCOVERY_PORT = 24567;

    /// 广播消息前缀。
    public static final String MESSAGE_PREFIX = "JMCL_CRAFT_ROOM";

    /// 监听用的 UDP 套接字。
    private DatagramSocket socket;

    /// 监听线程。
    private Thread thread;

    /// 是否正在监听。
    private volatile boolean running;

    /// 开始监听房间广播。
    ///
    /// @param listener 每发现一个房间广播时调用一次
    /// @throws IOException 当端口无法绑定时
    public void start(Consumer<LanRoom> listener) throws IOException {
        stop();

        DatagramSocket newSocket = new DatagramSocket(null);
        newSocket.setReuseAddress(true);
        newSocket.bind(new InetSocketAddress(DISCOVERY_PORT));
        newSocket.setSoTimeout(1000);
        this.socket = newSocket;
        this.running = true;

        Thread newThread = new Thread(() -> {
            byte[] buffer = new byte[512];
            while (running) {
                DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
                try {
                    newSocket.receive(packet);
                    String message = new String(packet.getData(), 0, packet.getLength(), StandardCharsets.UTF_8);
                    String[] parts = message.split("\\|");
                    if (parts.length >= 3 && MESSAGE_PREFIX.equals(parts[0])) {
                        int port = Integer.parseInt(parts[2]);
                        listener.accept(new LanRoom(parts[1], packet.getAddress(), port));
                    }
                } catch (SocketTimeoutException ignored) {
                    // 超时只是让线程有机会检查 running 标志
                } catch (NumberFormatException ignored) {
                    // 收到格式错误的广播时直接丢弃
                } catch (IOException e) {
                    if (running) {
                        LOG.warning("Failed to receive craft room broadcast", e);
                    }
                }
            }
        }, "JMCL craft room discovery");
        newThread.setDaemon(true);
        this.thread = newThread;
        newThread.start();
    }

    /// 停止监听并释放端口。
    public void stop() {
        running = false;
        DatagramSocket current = socket;
        socket = null;
        if (current != null) {
            current.close();
        }
        Thread currentThread = thread;
        thread = null;
        if (currentThread != null) {
            currentThread.interrupt();
        }
    }

    /// 释放资源，与 [#stop()] 等价。
    @Override
    public void close() {
        stop();
    }
}
