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
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;
import org.jackhuang.hmcl.ui.Controllers;
import org.jackhuang.hmcl.ui.FXUtils;
import org.jackhuang.hmcl.ui.craft.CraftPage;
import org.jackhuang.hmcl.ui.decorator.DecoratorAnimatedPage;
import org.jackhuang.hmcl.ui.decorator.DecoratorPage;
import org.jackhuang.hmcl.ui.games.TetrisGame;
import org.jetbrains.annotations.NotNullByDefault;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.jackhuang.hmcl.util.i18n.I18n.i18n;

/// 统一联机大厅页面。
///
/// 俄罗斯方块、贪吃蛇、工作台三款游戏的联机都从这里进入：创建房间或加入房间，房间内
/// 可以聊天，房主点开始后双方各自独立游玩并实时同步比分，都结束后按分数判胜负。
///
/// 本机玩家名默认取当前游戏账号名（离线 / 正版），可在顶部修改。
@NotNullByDefault
public final class MultiplayerLobbyPage extends DecoratorAnimatedPage implements DecoratorPage {

    /// 页面标题栏状态。
    private final ReadOnlyObjectWrapper<State> state =
            new ReadOnlyObjectWrapper<>(State.fromTitle(i18n("lobby.title"), -1));

    /// 根容器。
    private final BorderPane root = new BorderPane();

    /// 玩家名输入（默认账号名，可覆盖）。
    private final TextField nameField = new TextField(PlayerNames.current());

    /// 已发现的房间：键 `地址:端口`。
    private final Map<String, LobbyRoom> knownRooms = new LinkedHashMap<>();

    /// 房间列表的数据。
    private final ObservableList<LobbyRoom> roomList = FXCollections.observableArrayList();

    /// 房间发现器。
    private final @Nullable LobbyDiscovery discovery = new LobbyDiscovery();

    /// 当前会话（在房间中时非空）。
    private @Nullable MultiplayerSession session;

    /// 聊天显示区。
    private final TextArea chatArea = new TextArea();

    /// 成员列表显示区。
    private final VBox membersBox = new VBox(4);

    /// 开始按钮（仅房主可见）。
    private final Button startButton = new Button(i18n("lobby.room.start"));

    /// 最近一次成员名单的顺序（斗地主座位分配用，房主在前）。
    private final java.util.List<String> memberOrder = new java.util.ArrayList<>();

    /// 创建大厅页面并启动房间发现。
    public MultiplayerLobbyPage() {
        setCenter(root);
        showBrowseView();
        try {
            discovery.start(new LobbyDiscovery.Listener() {
                @Override
                public void onRoom(LobbyRoom room) {
                    Platform.runLater(() -> {
                        knownRooms.put(room.address().getHostAddress() + ":" + room.port(), room);
                        refreshRoomList();
                    });
                }

                @Override
                public void onRoomExpired(java.net.InetAddress address, int port) {
                    Platform.runLater(() -> {
                        knownRooms.remove(address.getHostAddress() + ":" + port);
                        refreshRoomList();
                    });
                }
            });
        } catch (IOException e) {
            Controllers.showToast(i18n("lobby.discovery_failed"));
        }
    }

    /// 显示浏览视图：左侧建房、右侧加入。
    private void showBrowseView() {
        Label header = new Label(i18n("lobby.subtitle"));
        header.setWrapText(true);
        header.getStyleClass().add("subtitle-label");

        // 玩家名
        Label nameLabel = new Label(i18n("lobby.player_name"));
        nameField.setPrefColumnCount(16);
        HBox nameRow = new HBox(8, nameLabel, nameField);
        nameRow.setAlignment(Pos.CENTER_LEFT);

        // 建房卡片
        VBox createCard = card(i18n("lobby.create.title"));
        Label gameLabel = new Label(i18n("lobby.create.game"));
        // 斗地主属于隐藏游戏，输入大厅解锁码后才出现
        java.util.List<MultiplayerGame> games = new java.util.ArrayList<>();
        for (MultiplayerGame game : MultiplayerGame.values()) {
            if (game == MultiplayerGame.LANDLORD && !org.jackhuang.hmcl.ui.games.GameUnlocks.isLobbyLandlordUnlocked()) {
                continue;
            }
            games.add(game);
        }
        ComboBox<MultiplayerGame> gameBox = new ComboBox<>(FXCollections.observableArrayList(games));
        gameBox.setConverter(new StringConverter<>() {
            @Override
            public String toString(MultiplayerGame game) {
                return game == null ? "" : i18n(game.titleKey());
            }

            @Override
            public MultiplayerGame fromString(String string) {
                return null;
            }
        });
        gameBox.getSelectionModel().select(0);
        Label roomLabel = new Label(i18n("lobby.create.name"));
        TextField roomField = new TextField();
        roomField.setPromptText(i18n("lobby.create.name.hint"));
        Button createButton = new Button(i18n("lobby.create.button"));
        createButton.setOnAction(e -> createRoom(gameBox.getValue(), roomField.getText()));
        createCard.getChildren().addAll(gameLabel, gameBox, roomLabel, roomField, createButton);

        // 加入卡片
        VBox joinCard = card(i18n("lobby.join.title"));
        ListView<LobbyRoom> roomListView = new ListView<>(roomList);
        roomListView.setPrefHeight(220);
        roomListView.setCellFactory(view -> new LobbyRoomCell());
        roomListView.setPlaceholder(new Label(i18n("lobby.join.empty")));
        Button refreshButton = new Button(i18n("lobby.join.refresh"));
        refreshButton.setOnAction(e -> refreshRoomList());
        Button joinButton = new Button(i18n("lobby.join.button"));
        joinButton.setOnAction(e -> {
            LobbyRoom selected = roomListView.getSelectionModel().getSelectedItem();
            if (selected != null) {
                joinRoom(selected);
            }
        });
        HBox joinActions = new HBox(8, refreshButton, joinButton);
        joinActions.setAlignment(Pos.CENTER_RIGHT);
        joinCard.getChildren().addAll(roomListView, joinActions);

        HBox columns = new HBox(16, createCard, joinCard);
        columns.setAlignment(Pos.TOP_LEFT);
        HBox.setHgrow(createCard, Priority.ALWAYS);
        HBox.setHgrow(joinCard, Priority.ALWAYS);

        // 隐藏联机游戏的解锁码输入
        TextField unlockField = new TextField();
        unlockField.setPromptText(i18n("lobby.unlock.hint"));
        unlockField.setPrefColumnCount(34);
        Button unlockButton = new Button(i18n("lobby.unlock.button"));
        Runnable unlock = () -> {
            if (org.jackhuang.hmcl.ui.games.GameUnlocks.tryUnlockLobbyLandlord(unlockField.getText())) {
                Controllers.showToast(i18n("lobby.unlock.success"));
                showBrowseView();
            } else {
                Controllers.showToast(i18n("lobby.unlock.failed"));
            }
        };
        unlockButton.setOnAction(e -> unlock.run());
        unlockField.setOnAction(e -> unlock.run());
        HBox unlockRow = new HBox(8, unlockField, unlockButton);
        unlockRow.setAlignment(Pos.CENTER_LEFT);

        VBox content = new VBox(12, header, nameRow, columns, unlockRow);
        content.setPadding(new Insets(20));
        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        FXUtils.smoothScrolling(scroll);
        root.setCenter(scroll);
    }

    /// 切换到房间内视图。
    ///
    /// @param roomName 房间名
    /// @param hostName 房主名
    /// @param game 游戏类型
    /// @param activeSession 已建立的会话
    private void showRoomView(String roomName, String hostName, MultiplayerGame game,
                              MultiplayerSession activeSession) {
        this.session = activeSession;

        Label title = new Label(i18n("lobby.room.title", roomName, i18n(game.titleKey())));
        title.setStyle("-fx-font-size: 18px; -fx-text-fill: white;");
        Button leaveButton = new Button(i18n("lobby.room.leave"));
        leaveButton.setOnAction(e -> leaveRoom());
        HBox top = new HBox(12, title, leaveButton);
        top.setAlignment(Pos.CENTER_LEFT);

        // 成员列表
        Label membersTitle = new Label(i18n("lobby.room.members"));
        membersTitle.setStyle("-fx-text-fill: #bdbdbd;");
        membersBox.setPadding(new Insets(6));
        VBox membersCard = new VBox(4, membersTitle, membersBox);
        membersCard.setPadding(new Insets(10));
        membersCard.setStyle("-fx-background-color: #26262c; -fx-background-radius: 8;");

        // 聊天
        chatArea.setEditable(false);
        chatArea.setWrapText(true);
        chatArea.setPrefRowCount(10);
        chatArea.setStyle("-fx-control-inner-background: #1b1b1f; -fx-text-fill: white;");
        TextField chatInput = new TextField();
        chatInput.setPromptText(i18n("lobby.room.chat.hint"));
        Button sendButton = new Button(i18n("lobby.room.send"));
        Runnable sendChat = () -> {
            String text = chatInput.getText();
            if (text != null && !text.isBlank() && session != null) {
                session.sendChat(text);
                chatInput.clear();
            }
        };
        sendButton.setOnAction(e -> sendChat.run());
        chatInput.setOnAction(e -> sendChat.run());
        HBox chatRow = new HBox(8, chatInput, sendButton);
        HBox.setHgrow(chatInput, Priority.ALWAYS);
        Label chatTitle = new Label(i18n("lobby.room.chat"));
        chatTitle.setStyle("-fx-text-fill: #bdbdbd;");
        VBox chatCard = new VBox(6, chatTitle, chatArea, chatRow);
        chatCard.setPadding(new Insets(10));
        chatCard.setStyle("-fx-background-color: #26262c; -fx-background-radius: 8;");
        VBox.setVgrow(chatArea, Priority.ALWAYS);

        // 底部：房主开始按钮 / 等待提示
        startButton.setDisable(true);
        startButton.setOnAction(e -> {
            if (session != null && session.isHost()) {
                // 工作台与斗地主需要共享种子；方块与贪吃蛇的随机数各自独立即可，配置串留空
                String config = (game == MultiplayerGame.CRAFT || game == MultiplayerGame.LANDLORD)
                        ? String.valueOf(System.currentTimeMillis()) : "";
                session.startGame(config);
            }
        });
        Label waitingLabel = new Label(i18n("lobby.room.waiting"));
        waitingLabel.setStyle("-fx-text-fill: #bdbdbd;");
        HBox bottom = new HBox(12, session.isHost() ? startButton : waitingLabel);
        bottom.setAlignment(Pos.CENTER_RIGHT);

        BorderPane roomPane = new BorderPane();
        roomPane.setTop(top);
        VBox center = new VBox(12, membersCard, chatCard, bottom);
        center.setPadding(new Insets(16));
        VBox.setVgrow(chatCard, Priority.ALWAYS);
        roomPane.setCenter(center);
        root.setCenter(roomPane);
    }

    /// 房主创建房间。
    ///
    /// @param game 游戏类型
    /// @param requestedName 房间名
    private void createRoom(MultiplayerGame game, String requestedName) {
        String localName = localName();
        String roomName = requestedName == null || requestedName.isBlank()
                ? i18n("lobby.room_name_default", localName) : requestedName;
        try {
            SessionListener ui = new SessionListener();
            MultiplayerSession active = MultiplayerSession.asHost(localName, game, ui);
            LobbyServer server = new LobbyServer(game, roomName, localName, active);
            active.bindServer(server);
            MultiplayerSessions.activate(active);
            showRoomView(roomName, localName, game, active);
        } catch (IOException e) {
            Controllers.showToast(i18n("lobby.create.failed"));
        }
    }

    /// 客户端加入房间。
    ///
    /// @param room 选中的房间
    private void joinRoom(LobbyRoom room) {
        String localName = localName();
        try {
            LobbyClient client = new LobbyClient();
            MultiplayerSession active = MultiplayerSession.asGuest(localName, room.game(), new GuestSessionListener());
            this.session = active;
            client.connect(room, localName, active);
            active.bindClient(client);
        } catch (IOException e) {
            Controllers.showToast(i18n("lobby.join.failed"));
        }
    }

    /// 离开当前房间并回到浏览视图。
    private void leaveRoom() {
        MultiplayerSession current = session;
        session = null;
        if (current != null) {
            current.close();
        }
        chatArea.clear();
        membersBox.getChildren().clear();
        showBrowseView();
    }

    /// 刷新房间列表显示（未解锁时隐藏斗地主房间）。
    private void refreshRoomList() {
        java.util.List<LobbyRoom> visible = new java.util.ArrayList<>();
        for (LobbyRoom room : knownRooms.values()) {
            if (room.game() == MultiplayerGame.LANDLORD
                    && !org.jackhuang.hmcl.ui.games.GameUnlocks.isLobbyLandlordUnlocked()) {
                continue;
            }
            visible.add(room);
        }
        roomList.setAll(visible);
    }

    /// 创建一个统一样式的卡片。
    ///
    /// @param title 标题
    /// @return 卡片容器
    private VBox card(String title) {
        Label label = new Label(title);
        label.setStyle("-fx-font-size: 16px; -fx-text-fill: white;");
        VBox box = new VBox(8, label);
        box.setPadding(new Insets(14));
        box.setStyle("-fx-background-color: #26262c; -fx-background-radius: 8;");
        return box;
    }

    /// 返回当前玩家名（取输入框，兜底账号名）。
    ///
    /// @return 玩家名
    private String localName() {
        String text = nameField.getText();
        if (text == null || text.isBlank()) {
            return PlayerNames.current();
        }
        return LobbyProtocol.sanitize(text, PlayerNames.current());
    }

    /// 房间列表的单元渲染。
    private static final class LobbyRoomCell extends ListCell<LobbyRoom> {
        @Override
        protected void updateItem(LobbyRoom room, boolean empty) {
            super.updateItem(room, empty);
            if (empty || room == null) {
                setText(null);
                setGraphic(null);
            } else {
                setText(room.name() + "  ·  " + room.hostName() + "  ·  " + i18n(room.game().titleKey()));
            }
        }
    }

    /// 会话事件回调，驱动大厅 UI。
    private class SessionListener implements MultiplayerSession.Listener {
        @Override
        public void onMembers(Map<String, LobbyProtocol.MemberStatus> members) {
            membersBox.getChildren().clear();
            memberOrder.clear();
            memberOrder.addAll(members.keySet());
            MultiplayerSession current = session;
            int count = 0;
            for (Map.Entry<String, LobbyProtocol.MemberStatus> entry : members.entrySet()) {
                count++;
                String name = entry.getKey();
                String suffix;
                if (current != null && current.localName().equals(name)) {
                    suffix = " " + i18n("lobby.room.you");
                } else {
                    suffix = "";
                }
                Label row = new Label(name + suffix + "  —  " + entry.getValue().score());
                row.setStyle("-fx-text-fill: white;");
                membersBox.getChildren().add(row);
            }
            if (current != null && current.isHost()) {
                // 斗地主必须正好 3 人开局，其余游戏至少 2 人
                startButton.setDisable(current.game() == MultiplayerGame.LANDLORD ? count != 3 : count < 2);
            }
        }

        @Override
        public void onChat(String sender, String text) {
            chatArea.appendText(sender + ": " + text + "\n");
        }

        @Override
        public void onStart(String config) {
            MultiplayerSession current = session;
            if (current == null) {
                return;
            }
            Controllers.showToast(i18n("lobby.game_started", i18n(current.game().titleKey())));
            switch (current.game()) {
                case TETRIS -> TetrisGame.showMultiplayer(current);
                case SNAKE -> org.jackhuang.hmcl.ui.games.SnakeGame.showMultiplayer(current);
                case CRAFT -> {
                    CraftPage craftPage = Controllers.getCraftPage();
                    Controllers.navigate(craftPage);
                    craftPage.startMultiplayer(current, config);
                }
                case LANDLORD -> org.jackhuang.hmcl.ui.landlord.LandlordWindow.showMultiplayer(
                        current, config, java.util.List.copyOf(memberOrder));
            }
        }

        @Override
        public void onEnd(@Nullable String winner, Map<String, LobbyProtocol.MemberStatus> members) {
            MultiplayerSession current = session;
            String myName = current != null ? current.localName() : "";
            String message;
            if (winner == null) {
                message = i18n("lobby.game_tie");
            } else if (winner.equals(myName)) {
                message = i18n("lobby.game_win");
            } else {
                message = i18n("lobby.game_lose", winner);
            }
            StringBuilder board = new StringBuilder();
            for (Map.Entry<String, LobbyProtocol.MemberStatus> entry : members.entrySet()) {
                board.append(entry.getKey()).append(": ").append(entry.getValue().score()).append('\n');
            }
            Controllers.dialog(message + "\n" + board, i18n("lobby.title"),
                    org.jackhuang.hmcl.ui.construct.MessageDialogPane.MessageType.INFO);
        }

        @Override
        public void onDisconnected() {
            Controllers.showToast(i18n("lobby.disconnected"));
            if (session != null) {
                Platform.runLater(() -> leaveRoom());
            }
        }

        @Override
        public void onWelcome(MultiplayerGame game, String roomName, String hostName) {
            // 房主创建房间时已直接显示房间视图，此处无需处理
        }

        @Override
        public void onEvent(String sender, String payload) {
            // 斗地主等回合制游戏由各自的游戏窗口处理事件，大厅无需关心
        }
    }

    /// 客户端专用的会话回调：在收到欢迎消息后切到房间视图。
    private final class GuestSessionListener extends SessionListener {
        @Override
        public void onWelcome(MultiplayerGame game, String roomName, String hostName) {
            MultiplayerSession active = MultiplayerLobbyPage.this.session;
            if (active != null) {
                MultiplayerSessions.activate(active);
                showRoomView(roomName, hostName, game, active);
            }
        }
    }

    /// 返回页面标题栏状态。
    @Override
    public ReadOnlyObjectProperty<State> stateProperty() {
        return state.getReadOnlyProperty();
    }
}
