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

import java.io.Closeable;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static org.jackhuang.hmcl.util.logging.Logger.LOG;

/// 联机大厅的局域网房间发现器。
///
/// 监听 UDP 广播端口，把收到的广播解析成 [#LobbyRoom] 交给回调；持续一段时间未收到
/// 广播的房间会触发过期回调。所有回调都在后台线程触发，调用方需切换到 JavaFX 应用线程。
@NotNullByDefault
public final class LobbyDiscovery implements Closeable {

    /// 发现回调。
    public interface Listener {
        /// 收到（或刷新）一个房间广播时调用。
        ///
        /// @param room 解析出的房间
        void onRoom(LobbyRoom room);

        /// 一个房间超时未再广播时调用。
        ///
        /// @param address 房间地址
        /// @param port 房间端口
        void onRoomExpired(InetAddress address, int port);
    }

    /// 监听用的 UDP 套接字。
    private DatagramSocket socket;

    /// 监听线程。
    private Thread thread;

    /// 是否正在监听。
    private volatile boolean running;

    /// 各房间最后一次广播的时间戳，键为 `地址:端口`。
    private final Map<String, Long> lastSeen = new ConcurrentHashMap<>();

    /// 开始监听房间广播。
    ///
    /// @param listener 房间发现与过期回调
    /// @throws IOException 当端口无法绑定时
    public void start(Listener listener) throws IOException {
        stop();
        lastSeen.clear();

        DatagramSocket newSocket = new DatagramSocket(null);
        newSocket.setReuseAddress(true);
        newSocket.bind(new InetSocketAddress(LobbyProtocol.DISCOVERY_PORT));
        newSocket.setSoTimeout(500);
        this.socket = newSocket;
        this.running = true;

        Thread newThread = new Thread(() -> loop(newSocket, listener), "JMCL lobby discovery");
        newThread.setDaemon(true);
        this.thread = newThread;
        newThread.start();
    }

    /// 接收循环：收包并定期清理过期房间。
    ///
    /// @param datagramSocket UDP 套接字
    /// @param listener 回调
    private void loop(DatagramSocket datagramSocket, Listener listener) {
        byte[] buffer = new byte[512];
        long lastPrune = 0L;
        while (running) {
            DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
            try {
                datagramSocket.receive(packet);
                handle(packet, listener);
            } catch (SocketTimeoutException ignored) {
                // 超时用于周期性检查 running 与清理过期房间
            } catch (IOException e) {
                if (running) {
                    LOG.warning("Failed to receive lobby broadcast", e);
                }
            }
            long now = System.currentTimeMillis();
            if (now - lastPrune > 1000L) {
                prune(now, listener);
                lastPrune = now;
            }
        }
    }

    /// 解析单个广播包。
    ///
    /// @param packet 收到的数据包
    /// @param listener 回调
    private void handle(DatagramPacket packet, Listener listener) {
        String message = new String(packet.getData(), 0, packet.getLength(), StandardCharsets.UTF_8);
        String[] parts = message.split("\\|", 5);
        if (parts.length < 5 || !LobbyProtocol.DISCOVERY_PREFIX.equals(parts[0])) {
            return;
        }
        MultiplayerGame game = MultiplayerGame.fromKey(parts[1]);
        if (game == null) {
            return;
        }
        int port;
        try {
            port = Integer.parseInt(parts[3]);
        } catch (NumberFormatException e) {
            return;
        }
        LobbyRoom room = new LobbyRoom(game, parts[2], parts[4], packet.getAddress(), port);
        lastSeen.put(packet.getAddress().getHostAddress() + ":" + port, System.currentTimeMillis());
        listener.onRoom(room);
    }

    /// 清理超时未广播的房间。
    ///
    /// @param now 当前时间戳
    /// @param listener 回调
    private void prune(long now, Listener listener) {
        for (Map.Entry<String, Long> entry : lastSeen.entrySet()) {
            if (now - entry.getValue() > LobbyProtocol.ROOM_TIMEOUT_MS) {
                lastSeen.remove(entry.getKey());
                int colon = entry.getKey().lastIndexOf(':');
                if (colon > 0) {
                    try {
                        InetAddress address = InetAddress.getByName(entry.getKey().substring(0, colon));
                        int port = Integer.parseInt(entry.getKey().substring(colon + 1));
                        listener.onRoomExpired(address, port);
                    } catch (Exception ignored) {
                        // 忽略无法解析的过期键
                    }
                }
            }
        }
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
