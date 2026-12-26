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

import javafx.application.Platform;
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
import java.util.Map;

import static org.jackhuang.hmcl.util.logging.Logger.LOG;

/// 联机大厅的客户端（加入房间的一方）。
///
/// 连接成功后发送 HELLO，之后持续接收服务端广播的成员、聊天、开始与结束消息。
/// 所有回调都切到 JavaFX 应用线程触发。
@NotNullByDefault
public final class LobbyClient implements Closeable {

    /// 客户端回调。
    public interface Listener {
        /// 收到欢迎消息，房间信息确认。
        ///
        /// @param game 游戏类型
        /// @param roomName 房间名
        /// @param hostName 房主名
        void onWelcome(MultiplayerGame game, String roomName, String hostName);

        /// 成员列表或比分变化。
        ///
        /// @param members 成员状态
        void onMembers(Map<String, LobbyProtocol.MemberStatus> members);

        /// 收到聊天。
        ///
        /// @param sender 发送者
        /// @param text 内容
        void onChat(String sender, String text);

        /// 房主开始游戏。
        ///
        /// @param config 游戏配置串
        void onStart(String config);

        /// 本局结束。
        ///
        /// @param winner 胜者，平局为 null
        /// @param members 最终记分板
        void onEnd(@Nullable String winner, Map<String, LobbyProtocol.MemberStatus> members);

        /// 收到任意成员（含自己回显）的游戏自定义事件。
        ///
        /// @param sender 发送者
        /// @param payload 事件负载
        void onEvent(String sender, String payload);

        /// 连接断开。
        void onDisconnected();
    }

    /// 与服务端的连接。
    private Socket socket;

    /// 写入器。
    private BufferedWriter writer;

    /// 读取线程。
    private Thread readerThread;

    /// 是否仍在运行。
    private volatile boolean running;

    /// 连接房间并开始接收消息。
    ///
    /// @param room 要加入的房间
    /// @param playerName 本机玩家名
    /// @param listener 消息回调
    /// @throws IOException 当连接失败时
    public void connect(LobbyRoom room, String playerName, Listener listener) throws IOException {
        close();

        Socket newSocket = new Socket(room.address(), room.port());
        newSocket.setTcpNoDelay(true);
        this.socket = newSocket;
        this.writer = new BufferedWriter(new OutputStreamWriter(newSocket.getOutputStream(), StandardCharsets.UTF_8));
        this.running = true;

        send("HELLO|" + LobbyProtocol.sanitize(playerName, PlayerNames.FALLBACK));

        Thread thread = new Thread(() -> readLoop(listener), "JMCL lobby client reader");
        thread.setDaemon(true);
        this.readerThread = thread;
        thread.start();
    }

    /// 发送一条聊天。
    ///
    /// @param text 聊天内容
    public void sendChat(String text) {
        String safe = LobbyProtocol.sanitizeChat(text);
        if (!safe.isEmpty()) {
            send("CHAT|" + safe);
        }
    }

    /// 上报当前得分。
    ///
    /// @param score 当前得分
    public void sendScore(int score) {
        send("SCORE|" + score);
    }

    /// 报告本机本局结束。
    ///
    /// @param finalScore 最终得分
    public void sendDone(int finalScore) {
        send("DONE|" + finalScore);
    }

    /// 发送一条游戏自定义事件。
    ///
    /// @param payload 事件负载
    public void sendEvent(String payload) {
        String safe = LobbyProtocol.sanitizeEvent(payload);
        if (!safe.isEmpty()) {
            send("EVENT|" + safe);
        }
    }

    /// 读取服务端消息并分发。
    ///
    /// @param listener 回调
    private void readLoop(Listener listener) {
        Socket current = socket;
        if (current == null) {
            return;
        }
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(current.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while (running && (line = reader.readLine()) != null) {
                dispatch(line, listener);
            }
        } catch (IOException e) {
            if (running) {
                LOG.warning("Lobby client connection closed", e);
            }
        } finally {
            boolean wasRunning = running;
            close();
            if (wasRunning) {
                fire(listener::onDisconnected);
            }
        }
    }

    /// 分发一行服务端消息。
    ///
    /// @param line 协议文本
    /// @param listener 回调
    private void dispatch(String line, Listener listener) {
        if (line.startsWith("WELCOME|")) {
            String[] parts = line.split("\\|", 4);
            if (parts.length == 4) {
                MultiplayerGame game = MultiplayerGame.fromKey(parts[1]);
                if (game != null) {
                    fire(() -> listener.onWelcome(game, parts[2], parts[3]));
                }
            }
        } else if (line.startsWith("MEMBERS|")) {
            Map<String, LobbyProtocol.MemberStatus> members =
                    LobbyProtocol.parseMembers(line.substring("MEMBERS|".length()));
            fire(() -> listener.onMembers(members));
        } else if (line.startsWith("CHAT|")) {
            String rest = line.substring("CHAT|".length());
            int sep = rest.indexOf('|');
            if (sep >= 0) {
                String sender = rest.substring(0, sep);
                String text = rest.substring(sep + 1);
                fire(() -> listener.onChat(sender, text));
            }
        } else if (line.startsWith("EVENT|")) {
            String rest = line.substring("EVENT|".length());
            int sep = rest.indexOf('|');
            if (sep >= 0) {
                String sender = rest.substring(0, sep);
                String payload = rest.substring(sep + 1);
                fire(() -> listener.onEvent(sender, payload));
            }
        } else if (line.startsWith("START|")) {
            String config = line.length() > "START|".length() ? line.substring("START|".length()) : "";
            fire(() -> listener.onStart(config));
        } else if (line.startsWith("END|")) {
            String[] parts = line.split("\\|", 3);
            String winner = parts.length > 1 && !"-".equals(parts[1]) ? parts[1] : null;
            Map<String, LobbyProtocol.MemberStatus> board = parts.length > 2
                    ? LobbyProtocol.parseMembers(parts[2]) : Map.of();
            fire(() -> listener.onEnd(winner, board));
        }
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

    /// 把回调切到 JavaFX 应用线程。
    ///
    /// @param action 动作
    private void fire(Runnable action) {
        if (Platform.isFxApplicationThread()) {
            action.run();
        } else {
            Platform.runLater(action);
        }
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
