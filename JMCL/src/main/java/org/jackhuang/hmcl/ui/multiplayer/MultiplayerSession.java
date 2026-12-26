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

import java.io.Closeable;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

/// 统一的联机会话外观，屏蔽房主 / 客户端的差异。
///
/// 同时作为事件分发中心：底层服务端 / 客户端的事件先汇聚到这里，再分发给所有注册的
/// [Listener]（大厅 UI 与游戏内 HUD 各自注册一个）。所有回调都已在 JavaFX 应用线程。
@NotNullByDefault
public final class MultiplayerSession implements Closeable, LobbyServer.Listener, LobbyClient.Listener {

    /// 会话事件回调。
    public interface Listener {
        /// （仅客户端）收到欢迎消息，房间信息确认。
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

        /// 游戏开始（房主点了开始并已广播）。
        ///
        /// @param config 游戏配置串
        void onStart(String config);

        /// 本局结束。
        ///
        /// @param winner 胜者，平局为 null
        /// @param members 最终记分板
        void onEnd(@Nullable String winner, Map<String, LobbyProtocol.MemberStatus> members);

        /// 连接断开。
        void onDisconnected();

        /// 收到任意成员（含自己回显）的游戏自定义事件。
        ///
        /// 默认空实现：只有需要回合制同步的游戏（如斗地主）才需要关心。
        ///
        /// @param sender 发送者
        /// @param payload 事件负载
        default void onEvent(String sender, String payload) {
        }
    }

    /// 是否是房主。
    private final boolean host;

    /// 本机玩家名。
    private final String localName;

    /// 游戏类型。
    private final MultiplayerGame game;

    /// 服务端（仅房主，bind 后非空）。
    private @Nullable LobbyServer server;

    /// 客户端（仅加入方，bind 后非空）。
    private @Nullable LobbyClient client;

    /// 注册的监听者。
    private final List<Listener> listeners = new CopyOnWriteArrayList<>();

    private MultiplayerSession(boolean host, String localName, MultiplayerGame game) {
        this.host = host;
        this.localName = localName;
        this.game = game;
    }

    /// 以房主身份创建会话（服务端稍后通过 [#bindServer] 绑定）。
    ///
    /// @param localName 本机玩家名
    /// @param game 游戏类型
    /// @param listener 初始监听者（通常是大厅 UI）
    /// @return 房主会话
    public static MultiplayerSession asHost(String localName, MultiplayerGame game, Listener listener) {
        MultiplayerSession session = new MultiplayerSession(true, localName, game);
        session.listeners.add(listener);
        return session;
    }

    /// 以客户端身份创建会话（客户端稍后通过 [#bindClient] 绑定）。
    ///
    /// @param localName 本机玩家名
    /// @param game 游戏类型
    /// @param listener 初始监听者
    /// @return 客户端会话
    public static MultiplayerSession asGuest(String localName, MultiplayerGame game, Listener listener) {
        MultiplayerSession session = new MultiplayerSession(false, localName, game);
        session.listeners.add(listener);
        return session;
    }

    /// 绑定服务端（房主用）。
    ///
    /// @param lobbyServer 已启动的服务端
    public void bindServer(LobbyServer lobbyServer) {
        this.server = lobbyServer;
    }

    /// 绑定客户端（加入方用）。
    ///
    /// @param lobbyClient 已连接的客户端
    public void bindClient(LobbyClient lobbyClient) {
        this.client = lobbyClient;
    }

    /// 追加一个监听者。
    ///
    /// @param listener 监听者
    public void addListener(Listener listener) {
        listeners.add(listener);
    }

    /// 移除一个监听者。
    ///
    /// @param listener 监听者
    public void removeListener(Listener listener) {
        listeners.remove(listener);
    }

    /// 是否是房主。
    ///
    /// @return 房主返回 true
    public boolean isHost() {
        return host;
    }

    /// 本机玩家名。
    ///
    /// @return 玩家名
    public String localName() {
        return localName;
    }

    /// 游戏类型。
    ///
    /// @return 游戏类型
    public MultiplayerGame game() {
        return game;
    }

    /// 上报当前得分。
    ///
    /// @param score 当前得分
    public void sendScore(int score) {
        if (host) {
            if (server != null) {
                server.updateHostScore(score);
            }
        } else if (client != null) {
            client.sendScore(score);
        }
    }

    /// 报告本机本局结束。
    ///
    /// @param finalScore 最终得分
    public void sendDone(int finalScore) {
        if (host) {
            if (server != null) {
                server.hostDone(finalScore);
            }
        } else if (client != null) {
            client.sendDone(finalScore);
        }
    }

    /// 发送一条聊天。
    ///
    /// @param text 聊天内容
    public void sendChat(String text) {
        if (host) {
            if (server != null) {
                server.hostChat(text);
            }
        } else if (client != null) {
            client.sendChat(text);
        }
    }

    /// 房主开始游戏（仅房主有效）。
    ///
    /// @param config 游戏配置串
    public void startGame(String config) {
        if (host && server != null) {
            server.startGame(config);
        }
    }

    @Override
    public void onWelcome(MultiplayerGame game, String roomName, String hostName) {
        for (Listener listener : listeners) {
            listener.onWelcome(game, roomName, hostName);
        }
    }

    @Override
    public void onMembers(Map<String, LobbyProtocol.MemberStatus> members) {
        for (Listener listener : listeners) {
            listener.onMembers(members);
        }
    }

    @Override
    public void onChat(String sender, String text) {
        for (Listener listener : listeners) {
            listener.onChat(sender, text);
        }
    }

    @Override
    public void onStart(String config) {
        for (Listener listener : listeners) {
            listener.onStart(config);
        }
    }

    @Override
    public void onEnd(@Nullable String winner, Map<String, LobbyProtocol.MemberStatus> members) {
        for (Listener listener : listeners) {
            listener.onEnd(winner, members);
        }
    }

    /// 连接断开。
    public void onDisconnected() {
        for (Listener listener : listeners) {
            listener.onDisconnected();
        }
    }

    /// 发送一条游戏自定义事件（斗地主等回合制游戏用）。
    ///
    /// @param payload 事件负载，不能包含 `|` 与换行
    public void sendEvent(String payload) {
        if (host) {
            if (server != null) {
                server.hostEvent(payload);
            }
        } else if (client != null) {
            client.sendEvent(payload);
        }
    }

    @Override
    public void onEvent(String sender, String payload) {
        for (Listener listener : listeners) {
            listener.onEvent(sender, payload);
        }
    }

    /// 关闭会话。
    @Override
    public void close() {
        if (server != null) {
            server.close();
        }
        if (client != null) {
            client.close();
        }
        MultiplayerSessions.clear();
    }
}
