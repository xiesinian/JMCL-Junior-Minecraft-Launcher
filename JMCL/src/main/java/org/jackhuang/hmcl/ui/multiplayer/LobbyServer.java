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
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static org.jackhuang.hmcl.util.logging.Logger.LOG;

/// 联机大厅的服务端（房主）。
///
/// 职责：
/// 1. 随机占用一个 TCP 端口，并每秒广播一次 UDP 房间信标；
/// 2. 维护成员列表（房主自己 + 所有客户端），同步比分与结束状态；
/// 3. 转发聊天；
/// 4. 房主点开始时广播 START，所有成员都结束后判定胜负并广播 END。
///
/// 所有回调都通过 [fire] 切到 JavaFX 应用线程触发。
@NotNullByDefault
public final class LobbyServer implements Closeable {

    /// 服务端回调。
    public interface Listener {
        /// 成员列表或比分变化时调用。
        ///
        /// @param members 包含房主在内的成员状态
        void onMembers(Map<String, LobbyProtocol.MemberStatus> members);

        /// 收到任意成员（含房主自己发出的回显）的聊天时调用。
        ///
        /// @param sender 发送者名字
        /// @param text 聊天内容
        void onChat(String sender, String text);

        /// 房主点开始、START 已广播时调用，用于房主本地启动游戏。
        ///
        /// @param config 游戏配置串
        void onStart(String config);

        /// 本局结束（所有成员完成或有人掉线）时调用。
        ///
        /// @param winner 胜者名字，平局为 null
        /// @param members 最终记分板
        void onEnd(@Nullable String winner, Map<String, LobbyProtocol.MemberStatus> members);

        /// 收到任意成员（含房主自己）的游戏自定义事件时调用。
        ///
        /// @param sender 发送者名字
        /// @param payload 事件负载
        void onEvent(String sender, String payload);
    }

    /// 本局游戏类型。
    private final MultiplayerGame game;

    /// 房间名。
    private final String roomName;

    /// 房主玩家名。
    private final String hostName;

    /// 回调。
    private final Listener listener;

    /// TCP 服务套接字。
    private ServerSocket serverSocket;

    /// TCP 服务端口。
    private volatile int port;

    /// UDP 信标套接字。
    private DatagramSocket beaconSocket;

    /// 接收连接的线程。
    private Thread acceptThread;

    /// 发送信标的线程。
    private Thread beaconThread;

    /// 是否仍在运行。
    private volatile boolean running;

    /// 已连接的客户端：玩家名 -> 处理器。
    private final Map<String, ClientHandler> clients = new ConcurrentHashMap<>();

    /// 房主当前得分。
    private volatile int hostScore;

    /// 房主是否已结束本局。
    private volatile boolean hostDone;

    /// 游戏是否已开始。
    private volatile boolean started;

    /// 游戏是否已结算。
    private volatile boolean finished;

    /// 创建并启动服务端。
    ///
    /// @param game 游戏类型
    /// @param roomName 房间名
    /// @param hostName 房主玩家名
    /// @param listener 回调
    /// @throws IOException 当端口无法绑定时
    public LobbyServer(MultiplayerGame game, String roomName, String hostName, Listener listener) throws IOException {
        this.game = game;
        this.roomName = LobbyProtocol.sanitize(roomName, "Room");
        this.hostName = LobbyProtocol.sanitize(hostName, PlayerNames.FALLBACK);
        this.listener = listener;

        ServerSocket socket = new ServerSocket(0);
        this.serverSocket = socket;
        this.port = socket.getLocalPort();
        this.running = true;

        startBeacon();
        startAccept();
        emitMembers();
    }

    /// 返回 TCP 服务端口。
    ///
    /// @return 端口号
    public int getPort() {
        return port;
    }

    /// 返回房主玩家名。
    ///
    /// @return 房主名
    public String getHostName() {
        return hostName;
    }

    /// 返回房间名。
    ///
    /// @return 房间名
    public String getRoomName() {
        return roomName;
    }

    /// 房主更新自己的比分。
    ///
    /// @param score 当前得分
    public void updateHostScore(int score) {
        hostScore = score;
        emitMembers();
    }

    /// 房主报告自己本局结束。
    ///
    /// @param finalScore 最终得分
    public void hostDone(int finalScore) {
        hostScore = finalScore;
        hostDone = true;
        emitMembers();
        checkFinish();
    }

    /// 房主发送一条聊天，会回显给所有成员（含房主自己）。
    ///
    /// @param text 聊天内容
    public void hostChat(String text) {
        String safe = LobbyProtocol.sanitizeChat(text);
        if (safe.isEmpty()) {
            return;
        }
        broadcastChat(hostName, safe);
    }

    /// 房主发送一条游戏自定义事件，会广播给所有成员并回显给房主自己。
    ///
    /// @param payload 事件负载，不能包含 `|` 与换行
    public void hostEvent(String payload) {
        String safe = LobbyProtocol.sanitizeEvent(payload);
        if (safe.isEmpty()) {
            return;
        }
        broadcastEvent(hostName, safe);
    }

    /// 房主开始游戏，向所有成员广播 START。
    ///
    /// @param config 游戏配置串（如随机种子）
    public void startGame(String config) {
        if (started || finished) {
            return;
        }
        started = true;
        broadcastAll("START|" + (config == null ? "" : config));
        fire(() -> listener.onStart(config == null ? "" : config));
    }

    /// 启动 UDP 信标线程。
    private void startBeacon() throws IOException {
        DatagramSocket socket = new DatagramSocket();
        socket.setBroadcast(true);
        this.beaconSocket = socket;
        InetAddress broadcast = InetAddress.getByName("255.255.255.255");
        String payload = LobbyProtocol.DISCOVERY_PREFIX + "|" + game.name() + "|" + roomName
                + "|" + port + "|" + hostName;
        byte[] data = payload.getBytes(StandardCharsets.UTF_8);

        Thread thread = new Thread(() -> {
            while (running) {
                try {
                    socket.send(new DatagramPacket(data, data.length, broadcast, LobbyProtocol.DISCOVERY_PORT));
                    Thread.sleep(LobbyProtocol.BEACON_INTERVAL_MS);
                } catch (IOException e) {
                    if (running) {
                        LOG.warning("Failed to broadcast lobby beacon", e);
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
        }, "JMCL lobby beacon");
        thread.setDaemon(true);
        this.beaconThread = thread;
        thread.start();
    }

    /// 启动 TCP 连接接收线程。
    private void startAccept() {
        Thread thread = new Thread(() -> {
            while (running) {
                try {
                    Socket client = serverSocket.accept();
                    client.setTcpNoDelay(true);
                    new ClientHandler(client).start();
                } catch (IOException e) {
                    if (running) {
                        LOG.warning("Lobby server accept failed", e);
                    }
                }
            }
        }, "JMCL lobby server accept");
        thread.setDaemon(true);
        this.acceptThread = thread;
        thread.start();
    }

    /// 收集当前所有成员（含房主）的状态。
    ///
    /// @return 成员状态映射
    private Map<String, LobbyProtocol.MemberStatus> snapshot() {
        Map<String, LobbyProtocol.MemberStatus> map = new LinkedHashMap<>();
        map.put(hostName, new LobbyProtocol.MemberStatus(hostScore, hostDone));
        for (Map.Entry<String, ClientHandler> entry : clients.entrySet()) {
            map.put(entry.getKey(), new LobbyProtocol.MemberStatus(entry.getValue().score, entry.getValue().done));
        }
        return map;
    }

    /// 向客户端广播最新成员列表，并通知房主回调。
    private void emitMembers() {
        Map<String, LobbyProtocol.MemberStatus> members = snapshot();
        String serialized = LobbyProtocol.serializeMembers(members);
        broadcastAll("MEMBERS|" + serialized);
        fire(() -> listener.onMembers(members));
    }

    /// 广播一条聊天给所有客户端，并通知房主回调。
    ///
    /// @param sender 发送者
    /// @param text 内容
    private void broadcastChat(String sender, String text) {
        broadcastAll("CHAT|" + sender + "|" + text);
        fire(() -> listener.onChat(sender, text));
    }

    /// 广播一条游戏事件给所有客户端，并通知房主回调。
    ///
    /// @param sender 发送者
    /// @param payload 事件负载
    private void broadcastEvent(String sender, String payload) {
        broadcastAll("EVENT|" + sender + "|" + payload);
        fire(() -> listener.onEvent(sender, payload));
    }

    /// 向所有客户端写一行。
    ///
    /// @param line 协议文本
    private synchronized void broadcastAll(String line) {
        for (ClientHandler handler : clients.values()) {
            handler.send(line);
        }
    }

    /// 检查是否所有成员都已结束，若是则结算。
    private void checkFinish() {
        if (!started || finished) {
            return;
        }
        boolean allDone = hostDone;
        for (ClientHandler handler : clients.values()) {
            if (!handler.done) {
                allDone = false;
                break;
            }
        }
        if (allDone) {
            finish();
        }
    }

    /// 结算本局：按最高分判胜负并广播 END。
    private void finish() {
        if (finished) {
            return;
        }
        finished = true;
        Map<String, LobbyProtocol.MemberStatus> members = snapshot();
        int best = Integer.MIN_VALUE;
        String winner = null;
        boolean tie = false;
        for (Map.Entry<String, LobbyProtocol.MemberStatus> entry : members.entrySet()) {
            int score = entry.getValue().score();
            if (score > best) {
                best = score;
                winner = entry.getKey();
                tie = false;
            } else if (score == best) {
                tie = true;
            }
        }
        String finalWinner = tie ? null : winner;
        String board = LobbyProtocol.serializeMembers(members);
        broadcastAll("END|" + (finalWinner == null ? "-" : finalWinner) + "|" + board);
        fire(() -> listener.onEnd(finalWinner, members));
    }

    /// 把回调切到 JavaFX 应用线程执行。
    ///
    /// @param action 要执行的动作
    private void fire(Runnable action) {
        if (Platform.isFxApplicationThread()) {
            action.run();
        } else {
            Platform.runLater(action);
        }
    }

    /// 关闭服务端：停信标、关监听、断开所有客户端。
    @Override
    public void close() {
        running = false;
        if (beaconThread != null) {
            beaconThread.interrupt();
        }
        if (acceptThread != null) {
            acceptThread.interrupt();
        }
        if (beaconSocket != null) {
            beaconSocket.close();
        }
        if (serverSocket != null) {
            try {
                serverSocket.close();
            } catch (IOException ignored) {
            }
        }
        for (ClientHandler handler : clients.values()) {
            handler.close();
        }
        clients.clear();
    }

    /// 单个客户端连接的处理器。
    private final class ClientHandler {
        /// 客户端套接字。
        private final Socket socket;

        /// 写入器。
        private final BufferedWriter writer;

        /// 玩家名，握手完成前为 null。
        private volatile String name;

        /// 当前得分。
        private volatile int score;

        /// 是否已结束。
        private volatile boolean done;

        /// 读取线程。
        private final Thread readerThread;

        /// @param socket 客户端套接字
        ClientHandler(Socket socket) throws IOException {
            this.socket = socket;
            this.writer = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));
            this.readerThread = new Thread(this::readLoop, "JMCL lobby client reader");
            this.readerThread.setDaemon(true);
        }

        /// 启动读取线程并发送欢迎消息。
        void start() {
            send("WELCOME|" + game.name() + "|" + roomName + "|" + hostName);
            readerThread.start();
        }

        /// 读取客户端消息并分发。
        private void readLoop() {
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while (running && (line = reader.readLine()) != null) {
                    handle(line);
                }
            } catch (IOException e) {
                if (running) {
                    LOG.log(System.Logger.Level.DEBUG, "Lobby client disconnected", e);
                }
            } finally {
                onDisconnect();
            }
        }

        /// 处理一行客户端消息。
        ///
        /// @param line 协议文本
        private void handle(String line) {
            if (line.startsWith("HELLO|")) {
                register(LobbyProtocol.sanitize(line.substring("HELLO|".length()), PlayerNames.FALLBACK));
            } else if (line.startsWith("CHAT|")) {
                String player = name;
                if (player != null) {
                    broadcastChat(player, LobbyProtocol.sanitizeChat(line.substring("CHAT|".length())));
                }
            } else if (line.startsWith("EVENT|")) {
                String player = name;
                if (player != null) {
                    String safe = LobbyProtocol.sanitizeEvent(line.substring("EVENT|".length()));
                    if (!safe.isEmpty()) {
                        broadcastEvent(player, safe);
                    }
                }
            } else if (line.startsWith("SCORE|")) {
                try {
                    score = Integer.parseInt(line.substring("SCORE|".length()));
                    emitMembers();
                } catch (NumberFormatException ignored) {
                    // 忽略非法得分
                }
            } else if (line.startsWith("DONE|")) {
                try {
                    score = Integer.parseInt(line.substring("DONE|".length()));
                    done = true;
                    emitMembers();
                    checkFinish();
                } catch (NumberFormatException ignored) {
                    // 忽略非法得分
                }
            }
            // START 只能由房主通过服务端发起，客户端发来的 START 直接忽略
        }

        /// 完成握手：登记玩家名，冲突时加序号后缀。
        ///
        /// @param requested 客户端请求的名字
        private void register(String requested) {
            String candidate = requested;
            int suffix = 2;
            while (clients.containsKey(candidate) || hostName.equals(candidate)) {
                candidate = requested + suffix;
                suffix++;
            }
            name = candidate;
            clients.put(candidate, this);
            emitMembers();
        }

        /// 客户端断开：从成员表移除，若游戏进行中则立即结算。
        private void onDisconnect() {
            String player = name;
            close();
            if (player != null) {
                clients.remove(player);
                emitMembers();
                if (started && !finished) {
                    finish();
                }
            }
        }

        /// 写一行协议文本。
        ///
        /// @param line 协议文本
        synchronized void send(String line) {
            if (socket.isClosed()) {
                return;
            }
            try {
                writer.write(line);
                writer.write('\n');
                writer.flush();
            } catch (IOException e) {
                close();
            }
        }

        /// 关闭该客户端连接。
        void close() {
            try {
                socket.close();
            } catch (IOException ignored) {
            }
        }
    }
}
