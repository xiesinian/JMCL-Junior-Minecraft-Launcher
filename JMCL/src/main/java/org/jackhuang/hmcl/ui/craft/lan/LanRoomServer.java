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
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.jackhuang.hmcl.util.logging.Logger.LOG;

/// 挑战模式的联机房间服务端。
///
/// 房主创建房间后，本类监听一个随机 TCP 端口，并通过 UDP 广播把房间名与端口发送到局域网。
/// 客户端连接后会收到相同的随机种子与挑战时长，从而得到完全一致的题目序列。
/// 每个玩家的得分会实时汇总并广播给房间内所有人，时间结束时由房主公布胜者。
@NotNullByDefault
public final class LanRoomServer implements Closeable {

    /// 房间名。
    private final String roomName;

    /// 房主玩家名。
    private final String playerName;

    /// 所有玩家共享的题目随机种子。
    private final long seed;

    /// 挑战时长（秒）。
    private final int durationSeconds;

    /// 玩家名到得分的映射。
    private final Map<String, Integer> scores = new ConcurrentHashMap<>();

    /// 已连接的客户端。
    private final List<ClientHandler> clients = new CopyOnWriteArrayList<>();

    /// 是否还能接受新消息。
    private final AtomicBoolean running = new AtomicBoolean();

    /// 是否已经公布过结果。
    private final AtomicBoolean finished = new AtomicBoolean();

    /// 接收客户端连接的套接字。
    private ServerSocket serverSocket;

    /// 发送 UDP 广播的套接字。
    private DatagramSocket beaconSocket;

    /// 接受连接的线程。
    private Thread acceptThread;

    /// 发送广播的线程。
    private Thread beaconThread;

    /// 创建一个房间服务端。
    ///
    /// @param roomName 房间名
    /// @param playerName 房主玩家名
    /// @param seed 题目随机种子
    /// @param durationSeconds 挑战时长（秒）
    public LanRoomServer(String roomName, String playerName, long seed, int durationSeconds) {
        this.roomName = sanitize(roomName);
        this.playerName = sanitize(playerName);
        this.seed = seed;
        this.durationSeconds = durationSeconds;
    }

    /// 启动房间服务端并开始广播。
    ///
    /// @throws IOException 当端口无法监听时
    public void start() throws IOException {
        serverSocket = new ServerSocket(0);
        scores.put(playerName, 0);
        running.set(true);

        acceptThread = new Thread(this::acceptLoop, "JMCL craft room server");
        acceptThread.setDaemon(true);
        acceptThread.start();

        beaconThread = new Thread(this::beaconLoop, "JMCL craft room beacon");
        beaconThread.setDaemon(true);
        beaconThread.start();
    }

    /// 返回监听的 TCP 端口。
    ///
    /// @return TCP 端口
    public int port() {
        ServerSocket socket = serverSocket;
        return socket != null ? socket.getLocalPort() : -1;
    }

    /// 返回房间名。
    ///
    /// @return 房间名
    public String roomName() {
        return roomName;
    }

    /// 更新房主自己的得分并广播记分板。
    ///
    /// @param score 房主当前得分
    public void updateLocalScore(int score) {
        scores.put(playerName, score);
        broadcastBoard();
    }

    /// 当前记分板快照。
    ///
    /// @return 玩家名到得分的映射，按得分从高到低排序
    public Map<String, Integer> scoreboard() {
        return buildBoard();
    }

    /// 接受客户端连接。
    private void acceptLoop() {
        while (running.get()) {
            try {
                Socket socket = serverSocket.accept();
                ClientHandler handler = new ClientHandler(socket);
                clients.add(handler);
                Thread thread = new Thread(handler, "JMCL craft room client");
                thread.setDaemon(true);
                thread.start();
            } catch (IOException e) {
                if (running.get()) {
                    LOG.warning("Failed to accept craft room client", e);
                }
            }
        }
    }

    /// 周期性发送房间广播。
    private void beaconLoop() {
        try {
            beaconSocket = new DatagramSocket();
            beaconSocket.setBroadcast(true);
            String message = LanDiscovery.MESSAGE_PREFIX + "|" + roomName + "|" + port();
            byte[] data = message.getBytes(StandardCharsets.UTF_8);
            InetAddress broadcast = InetAddress.getByName("255.255.255.255");
            InetAddress loopback = InetAddress.getByName("127.0.0.1");

            while (running.get()) {
                // 同时广播到局域网与本机回环，方便同一台电脑开两个实例测试
                beaconSocket.send(new DatagramPacket(data, data.length, broadcast, LanDiscovery.DISCOVERY_PORT));
                beaconSocket.send(new DatagramPacket(data, data.length, loopback, LanDiscovery.DISCOVERY_PORT));
                Thread.sleep(2000);
            }
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        } catch (IOException e) {
            if (running.get()) {
                LOG.warning("Failed to broadcast craft room", e);
            }
        }
    }

    /// 把一行协议文本发送给所有客户端。
    ///
    /// @param line 协议文本，不含换行
    public void broadcast(String line) {
        for (ClientHandler client : clients) {
            client.send(line);
        }
    }

    /// 广播当前记分板。
    private void broadcastBoard() {
        broadcast("BOARD|" + serializeBoard(buildBoard()));
    }

    /// 公布比赛结果并停止广播。
    public void finish() {
        if (!finished.compareAndSet(false, true)) {
            return;
        }
        Map<String, Integer> board = buildBoard();
        String winner = winnerOf(board);
        broadcast("END|" + (winner != null ? winner : "-") + "|" + serializeBoard(board));
    }

    /// 计算胜者；最高分并列时返回 `null` 表示平局。
    ///
    /// @param board 记分板
    /// @return 胜者名称，平局时为 `null`
    private static @Nullable String winnerOf(Map<String, Integer> board) {
        if (board.isEmpty()) {
            return null;
        }
        int best = Integer.MIN_VALUE;
        int bestCount = 0;
        String bestName = null;
        for (Map.Entry<String, Integer> entry : board.entrySet()) {
            int score = entry.getValue();
            if (score > best) {
                best = score;
                bestCount = 1;
                bestName = entry.getKey();
            } else if (score == best) {
                bestCount++;
            }
        }
        return bestCount == 1 ? bestName : null;
    }

    /// 构建按得分降序排列的记分板。
    ///
    /// @return 新的有序记分板
    private Map<String, Integer> buildBoard() {
        List<Map.Entry<String, Integer>> entries = new ArrayList<>(scores.entrySet());
        entries.sort(Map.Entry.<String, Integer>comparingByValue(Comparator.reverseOrder())
                .thenComparing(Map.Entry.comparingByKey()));
        Map<String, Integer> board = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> entry : entries) {
            board.put(entry.getKey(), entry.getValue());
        }
        return board;
    }

    /// 把记分板序列化成 `名字=分数` 的逗号分隔文本。
    ///
    /// @param board 记分板
    /// @return 序列化文本，空记分板返回 `-`
    private static String serializeBoard(Map<String, Integer> board) {
        if (board.isEmpty()) {
            return "-";
        }
        StringBuilder builder = new StringBuilder();
        for (Map.Entry<String, Integer> entry : board.entrySet()) {
            if (builder.length() > 0) {
                builder.append(',');
            }
            builder.append(entry.getKey()).append('=').append(entry.getValue());
        }
        return builder.toString();
    }

    /// 去掉协议分隔符，避免玩家名破坏消息格式。
    ///
    /// @param raw 原始文本
    /// @return 安全的文本
    private static String sanitize(String raw) {
        String value = raw.replace('|', '_').replace(',', '_').replace('=', '_').trim();
        return value.isEmpty() ? "Player" : value;
    }

    /// 关闭房间并断开所有客户端。
    @Override
    public void close() {
        running.set(false);
        for (ClientHandler client : clients) {
            client.close();
        }
        clients.clear();
        if (serverSocket != null) {
            try {
                serverSocket.close();
            } catch (IOException ignored) {
            }
            serverSocket = null;
        }
        if (beaconSocket != null) {
            beaconSocket.close();
            beaconSocket = null;
        }
        if (acceptThread != null) {
            acceptThread.interrupt();
            acceptThread = null;
        }
        if (beaconThread != null) {
            beaconThread.interrupt();
            beaconThread = null;
        }
    }

    /// 单个客户端连接的处理逻辑。
    private final class ClientHandler implements Runnable {

        /// 客户端套接字。
        private final Socket socket;

        /// 向客户端写入协议文本的缓冲写入器。
        private BufferedWriter writer;

        /// 客户端玩家名。
        private String clientName = "?";

        /// 是否已关闭。
        private volatile boolean closed;

        /// 创建一个客户端处理器。
        ///
        /// @param socket 客户端套接字
        ClientHandler(Socket socket) {
            this.socket = socket;
        }

        /// 读取客户端消息直到连接关闭。
        @Override
        public void run() {
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8))) {
                writer = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));
                send("WELCOME|" + seed + "|" + durationSeconds + "|" + roomName);

                String line;
                while (!closed && (line = reader.readLine()) != null) {
                    if (line.startsWith("HELLO|")) {
                        clientName = sanitize(line.substring("HELLO|".length()));
                        scores.putIfAbsent(clientName, 0);
                        broadcastBoard();
                    } else if (line.startsWith("SCORE|")) {
                        try {
                            scores.put(clientName, Integer.parseInt(line.substring("SCORE|".length())));
                            broadcastBoard();
                        } catch (NumberFormatException ignored) {
                            // 忽略非法分数
                        }
                    }
                }
            } catch (IOException e) {
                if (running.get() && !closed) {
                    LOG.warning("Craft room client disconnected unexpectedly", e);
                }
            } finally {
                close();
                clients.remove(this);
                scores.remove(clientName);
                broadcastBoard();
            }
        }

        /// 向客户端发送一行文本。
        ///
        /// @param line 协议文本
        synchronized void send(String line) {
            if (writer == null || closed) {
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

        /// 关闭连接。
        void close() {
            closed = true;
            try {
                socket.close();
            } catch (IOException ignored) {
            }
        }
    }
}
