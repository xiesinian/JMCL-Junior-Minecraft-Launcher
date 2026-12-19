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
import org.jetbrains.annotations.Nullable;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.jackhuang.hmcl.util.logging.Logger.LOG;

/// 挑战模式的联机房间客户端。
///
/// 连接房主后收到共享的随机种子与挑战时长，之后通过 [#sendScore(int)] 上报得分，
/// 并通过 [#close()] 断开连接。所有回调都在后台线程触发，调用方需要切换到 JavaFX 应用线程。
@NotNullByDefault
public final class LanRoomClient implements Closeable {

    /// 客户端回调。
    public interface Listener {

        /// 收到房主的欢迎消息后调用。
        ///
        /// @param seed 题目随机种子
        /// @param durationSeconds 挑战时长（秒）
        /// @param roomName 房间名
        void onWelcome(long seed, int durationSeconds, String roomName);

        /// 收到新的记分板时调用。
        ///
        /// @param scores 玩家名到得分的映射
        void onScoreboard(Map<String, Integer> scores);

        /// 收到比赛结果时调用。
        ///
        /// @param winner 胜者名称，平局时为 `null`
        /// @param scores 最终记分板
        void onEnd(@Nullable String winner, Map<String, Integer> scores);

        /// 连接断开时调用。
        void onDisconnected();
    }

    /// 与服务端的连接。
    private Socket socket;

    /// 向服务端写入协议文本的缓冲写入器。
    private BufferedWriter writer;

    /// 读取线程。
    private Thread readerThread;

    /// 是否仍在运行。
    private volatile boolean running;

    /// 连接房间并开始接收消息。
    ///
    /// @param room 要加入的房间
    /// @param playerName 玩家名
    /// @param listener 消息回调
    /// @throws IOException 当连接失败时
    public void connect(LanRoom room, String playerName, Listener listener) throws IOException {
        close();

        Socket newSocket = new Socket(room.address(), room.port());
        newSocket.setTcpNoDelay(true);
        this.socket = newSocket;
        this.writer = new BufferedWriter(new OutputStreamWriter(newSocket.getOutputStream(), StandardCharsets.UTF_8));
        this.running = true;

        send("HELLO|" + sanitize(playerName));

        Thread newThread = new Thread(() -> readLoop(listener), "JMCL craft room client reader");
        newThread.setDaemon(true);
        this.readerThread = newThread;
        newThread.start();
    }

    /// 上报当前得分。
    ///
    /// @param score 当前得分
    public void sendScore(int score) {
        send("SCORE|" + score);
    }

    /// 读取服务端消息并分发到回调。
    ///
    /// @param listener 消息回调
    private void readLoop(Listener listener) {
        Socket current = socket;
        if (current == null) {
            return;
        }
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(current.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while (running && (line = reader.readLine()) != null) {
                if (line.startsWith("WELCOME|")) {
                    String[] parts = line.split("\\|", 4);
                    if (parts.length == 4) {
                        listener.onWelcome(Long.parseLong(parts[1]), Integer.parseInt(parts[2]), parts[3]);
                    }
                } else if (line.startsWith("BOARD|")) {
                    listener.onScoreboard(parseBoard(line.substring("BOARD|".length())));
                } else if (line.startsWith("END|")) {
                    String[] parts = line.split("\\|", 3);
                    String winner = parts.length > 1 && !"-".equals(parts[1]) ? parts[1] : null;
                    Map<String, Integer> board = parts.length > 2 ? parseBoard(parts[2]) : Map.of();
                    listener.onEnd(winner, board);
                }
            }
        } catch (IOException | NumberFormatException e) {
            if (running) {
                LOG.warning("Craft room connection closed", e);
            }
        } finally {
            boolean wasRunning = running;
            close();
            if (wasRunning) {
                listener.onDisconnected();
            }
        }
    }

    /// 解析 `名字=分数` 的逗号分隔记分板。
    ///
    /// @param text 序列化文本
    /// @return 解析出的记分板
    private static Map<String, Integer> parseBoard(String text) {
        Map<String, Integer> board = new LinkedHashMap<>();
        if (text.isEmpty() || "-".equals(text)) {
            return board;
        }
        for (String part : text.split(",")) {
            int index = part.lastIndexOf('=');
            if (index <= 0) {
                continue;
            }
            try {
                board.put(part.substring(0, index), Integer.parseInt(part.substring(index + 1)));
            } catch (NumberFormatException ignored) {
                // 忽略格式错误的条目
            }
        }
        return board;
    }

    /// 发送一行协议文本。
    ///
    /// @param line 协议文本
    private synchronized void send(String line) {
        BufferedWriter current = writer;
        if (current == null || !running) {
            return;
        }
        try {
            current.write(line);
            current.write('\n');
            current.flush();
        } catch (IOException e) {
            close();
        }
    }

    /// 去掉协议分隔符。
    ///
    /// @param raw 原始文本
    /// @return 安全的文本
    private static String sanitize(String raw) {
        String value = raw.replace('|', '_').replace(',', '_').replace('=', '_').trim();
        return value.isEmpty() ? "Player" : value;
    }

    /// 断开连接。
    @Override
    public void close() {
        running = false;
        if (socket != null) {
            try {
                socket.close();
            } catch (IOException ignored) {
            }
            socket = null;
        }
        writer = null;
        if (readerThread != null) {
            readerThread.interrupt();
            readerThread = null;
        }
    }
}
