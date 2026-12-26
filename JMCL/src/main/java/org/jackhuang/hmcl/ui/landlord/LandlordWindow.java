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
package org.jackhuang.hmcl.ui.landlord;

import javafx.animation.PauseTransition;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.util.Duration;
import org.jackhuang.hmcl.ui.multiplayer.LobbyProtocol;
import org.jackhuang.hmcl.ui.multiplayer.MultiplayerGame;
import org.jackhuang.hmcl.ui.multiplayer.MultiplayerSession;
import org.jackhuang.hmcl.ui.multiplayer.PlayerNames;
import org.jetbrains.annotations.NotNullByDefault;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.jackhuang.hmcl.util.i18n.I18n.i18n;

/// 斗地主游戏窗口。
///
/// 两种模式：
/// - 单机：[#show]，本机为 0 号座位，两个电脑玩家自动行动；
/// - 联机：[#showMultiplayer]，由大厅在 START 时打开，所有端共享发牌种子，
///   行动通过大厅 EVENT 事件广播，各端收到回显后再应用到本地引擎，保证状态一致。
@NotNullByDefault
public final class LandlordWindow {

    /// 窗口。
    private final Stage stage = new Stage();

    /// 联机会话，单机为 null。
    private final @Nullable MultiplayerSession session;

    /// 三个座位的玩家名，顺序即座位号（房主为 0）。
    private final List<String> seatNames;

    /// 本机座位。
    private final int localSeat;

    /// 对局引擎。
    private final LandlordEngine engine;

    /// 当前选中的手牌。
    private final List<Integer> selected = new ArrayList<>();

    /// 手牌区。
    private final FlowPane handBox = new FlowPane(4, 4);

    /// 阶段 / 回合提示。
    private final Label statusLabel = new Label();

    /// 底牌与地主信息。
    private final Label bottomLabel = new Label();

    /// 上一手牌信息。
    private final Label lastPlayLabel = new Label();

    /// 两名对手的信息行。
    private final Label[] opponents = {new Label(), new Label()};

    /// 出牌按钮。
    private final Button playButton = new Button(i18n("landlord.play"));

    /// 不要按钮。
    private final Button passButton = new Button(i18n("landlord.pass"));

    /// 重选按钮。
    private final Button clearButton = new Button(i18n("landlord.clear"));

    /// 叫地主按钮。
    private final Button bidButton = new Button(i18n("landlord.bid"));

    /// 不叫按钮。
    private final Button noBidButton = new Button(i18n("landlord.nobid"));

    /// 对局日志与聊天显示区。
    private final TextArea logArea = new TextArea();

    /// AI 行动延时（单机）。
    private @Nullable PauseTransition aiTransition;

    /// 联机回调（用于关闭窗口时移除）。
    private @Nullable MultiplayerSession.Listener sessionListener;

    /// 是否已展示过结算。
    private boolean finished;

    private LandlordWindow(@Nullable MultiplayerSession session, long seed, List<String> seatNames) {
        this.session = session;
        this.seatNames = seatNames;
        this.engine = LandlordEngine.create(seed);
        String localName = session == null ? seatNames.get(0) : session.localName();
        int seat = seatNames.indexOf(localName);
        this.localSeat = Math.max(seat, 0);

        buildUi();
        refresh();
        stage.setOnHidden(event -> {
            if (aiTransition != null) {
                aiTransition.stop();
            }
            if (session != null && sessionListener != null) {
                session.removeListener(sessionListener);
            }
        });
    }

    /// 打开单机斗地主（两名电脑陪练）。
    public static void show() {
        List<String> seats = List.of(PlayerNames.current(), i18n("landlord.ai1"), i18n("landlord.ai2"));
        LandlordWindow window = new LandlordWindow(null, System.currentTimeMillis(), seats);
        window.stage.show();
    }

    /// 打开联机斗地主。
    ///
    /// @param session 联机会话
    /// @param config 大厅下发的配置串（发牌种子）
    /// @param seats 座位名单，房主在前，与成员加入顺序一致
    public static void showMultiplayer(MultiplayerSession session, String config, List<String> seats) {
        if (seats.size() != 3) {
            return;
        }
        long seed;
        try {
            seed = Long.parseLong(config);
        } catch (NumberFormatException e) {
            seed = System.currentTimeMillis();
        }
        LandlordWindow window = new LandlordWindow(session, seed, List.copyOf(seats));
        RoomListener listener = window.new RoomListener();
        window.sessionListener = listener;
        session.addListener(listener);
        window.stage.show();
    }

    /// 大厅会话监听器。
    ///
    /// 只关心聊天与游戏事件，其余回调在斗地主中无意义。独立成具名内部类而非匿名类，
    /// 便于阅读与复用。
    private final class RoomListener implements MultiplayerSession.Listener {
        /// 房间欢迎消息：对局已经开始，无需处理。
        ///
        /// @param game 游戏类型
        /// @param roomName 房间名
        /// @param hostName 房主名
        @Override
        public void onWelcome(MultiplayerGame game, String roomName, String hostName) {
        }

        /// 成员比分变化：斗地主不按分数结算，忽略。
        ///
        /// @param members 成员状态
        @Override
        public void onMembers(Map<String, LobbyProtocol.MemberStatus> members) {
        }

        /// 游戏开始：已在对局中，忽略。
        ///
        /// @param config 配置串
        @Override
        public void onStart(String config) {
        }

        /// 大厅结算：斗地主自行判定胜负，忽略。
        ///
        /// @param winner 胜者
        /// @param members 最终记分板
        @Override
        public void onEnd(@Nullable String winner, Map<String, LobbyProtocol.MemberStatus> members) {
        }

        /// 收到聊天，追加到对局日志。
        ///
        /// @param sender 发送者
        /// @param text 内容
        @Override
        public void onChat(String sender, String text) {
            appendLog(sender + ": " + text);
        }

        /// 连接断开，记录到日志。
        @Override
        public void onDisconnected() {
            appendLog(i18n("lobby.disconnected"));
        }

        /// 收到其他玩家的行动事件。
        ///
        /// @param sender 发送者
        /// @param payload 事件负载
        @Override
        public void onEvent(String sender, String payload) {
            applyEvent(sender, payload);
        }
    }

    /// 构建界面。
    private void buildUi() {
        Label title = new Label(i18n("landlord.title"));
        title.setStyle("-fx-font-size: 18px; -fx-text-fill: white;");
        statusLabel.setStyle("-fx-text-fill: #ffd166;");
        bottomLabel.setStyle("-fx-text-fill: #bdbdbd;");
        lastPlayLabel.setStyle("-fx-text-fill: #bdbdbd;");
        for (Label opponent : opponents) {
            opponent.setStyle("-fx-text-fill: white;");
        }
        HBox opponentRow = new HBox(24, opponents[0], opponents[1]);
        opponentRow.setAlignment(Pos.CENTER_LEFT);

        bidButton.setOnAction(event -> sendLocal("BID|" + localSeat + "|1"));
        noBidButton.setOnAction(event -> sendLocal("BID|" + localSeat + "|0"));
        playButton.setOnAction(event -> onPlay());
        passButton.setOnAction(event -> sendLocal("PASS|" + localSeat));
        clearButton.setOnAction(event -> {
            selected.clear();
            refresh();
        });
        HBox actions = new HBox(8, bidButton, noBidButton, playButton, passButton, clearButton);
        actions.setAlignment(Pos.CENTER_LEFT);

        logArea.setEditable(false);
        logArea.setWrapText(true);
        logArea.setPrefRowCount(6);
        logArea.setStyle("-fx-control-inner-background: #1b1b1f; -fx-text-fill: white;");

        VBox root = new VBox(10, title, statusLabel, opponentRow, bottomLabel, lastPlayLabel,
                handBox, actions, logArea);
        root.setPadding(new Insets(12));
        root.setStyle("-fx-background-color: #1e1e24;");

        if (session != null) {
            TextField chatInput = new TextField();
            chatInput.setPromptText(i18n("landlord.chat.hint"));
            Button sendButton = new Button(i18n("lobby.room.send"));
            Runnable send = () -> {
                String text = chatInput.getText();
                if (text != null && !text.isBlank() && session != null) {
                    session.sendChat(text);
                    chatInput.clear();
                }
            };
            sendButton.setOnAction(event -> send.run());
            chatInput.setOnAction(event -> send.run());
            HBox chatRow = new HBox(8, chatInput, sendButton);
            HBox.setHgrow(chatInput, Priority.ALWAYS);
            root.getChildren().add(chatRow);
        } else {
            Label hint = new Label(i18n("landlord.singleplayer.hint"));
            hint.setStyle("-fx-text-fill: #8f8f98;");
            root.getChildren().add(hint);
        }

        ScrollPane scroll = new ScrollPane(root);
        scroll.setFitToWidth(true);
        stage.setScene(new Scene(scroll, 780, 660));
        stage.setTitle(i18n("landlord.title"));
    }

    /// 本机点击出牌：把选中的牌组装成事件。
    private void onPlay() {
        if (selected.isEmpty()) {
            statusLabel.setText(i18n("landlord.error.combo"));
            return;
        }
        sendLocal("PLAY|" + localSeat + "|" + csv(selected));
    }

    /// 发送本机行动。单机直接应用并联调 AI；联机走大厅广播，等回显再应用。
    ///
    /// @param payload 事件负载
    private void sendLocal(String payload) {
        if (session != null) {
            session.sendEvent(payload);
        } else {
            applyEvent(null, payload);
        }
    }

    /// 应用一条行动事件到本地引擎。
    ///
    /// @param sender 发送者名字，单机为 null；联机时校验其座位是否与事件一致
    /// @param payload 事件负载
    private void applyEvent(@Nullable String sender, String payload) {
        String[] parts = payload.split("\\|");
        if (parts.length < 2) {
            return;
        }
        int seat;
        try {
            seat = Integer.parseInt(parts[1]);
        } catch (NumberFormatException e) {
            return;
        }
        if (seat < 0 || seat > 2) {
            return;
        }
        if (sender != null && seatNames.indexOf(sender) != seat) {
            // 座位与发送者不符，忽略伪造事件
            return;
        }

        switch (parts[0]) {
            case "BID" -> {
                if (parts.length < 3) {
                    return;
                }
                boolean call = "1".equals(parts[2]);
                engine.bid(seat, call);
                appendLog(i18n(call ? "landlord.action.bid" : "landlord.action.nobid", seatNames.get(seat)));
            }
            case "PLAY" -> {
                if (parts.length < 3) {
                    return;
                }
                List<Integer> cards = parseCards(parts[2]);
                String error = engine.play(seat, cards);
                if (error != null) {
                    if (seat == localSeat) {
                        statusLabel.setText(i18n(error));
                    }
                    return;
                }
                appendLog(seatNames.get(seat) + ": " + displayCards(cards));
                if (seat == localSeat) {
                    selected.clear();
                }
            }
            case "PASS" -> {
                String error = engine.pass(seat);
                if (error != null) {
                    if (seat == localSeat) {
                        statusLabel.setText(i18n(error));
                    }
                    return;
                }
                appendLog(i18n("landlord.action.pass", seatNames.get(seat)));
            }
            default -> {
                return;
            }
        }

        refresh();
        if (engine.phase() == LandlordEngine.Phase.FINISHED && !finished) {
            finished = true;
            showResult();
            return;
        }
        maybeScheduleAi();
    }

    /// 刷新整个界面。
    private void refresh() {
        // 手牌
        List<Integer> hand = engine.hand(localSeat);
        selected.retainAll(hand);
        handBox.getChildren().clear();
        for (int card : hand) {
            ToggleButton button = new ToggleButton(LandlordCards.display(card));
            button.setStyle("-fx-background-color: #f5f5f0; -fx-text-fill: "
                    + (LandlordCards.isRed(card) ? "#c0392b" : "#222222") + "; -fx-font-size: 14px;");
            button.setSelected(selected.contains(card));
            button.setOnAction(event -> {
                if (button.isSelected()) {
                    selected.add(card);
                } else {
                    selected.remove((Integer) card);
                }
            });
            handBox.getChildren().add(button);
        }

        // 对手信息
        for (int i = 0; i < 2; i++) {
            int seat = (localSeat + i + 1) % 3;
            String name = seatNames.get(seat);
            String mark = seat == engine.landlord() ? " [" + i18n("landlord.landlord") + "]" : "";
            opponents[i].setText(name + mark + "  " + i18n("landlord.cards_left", engine.hand(seat).size()));
        }

        // 底牌与地主
        if (engine.landlord() >= 0) {
            bottomLabel.setText(i18n("landlord.landlord_is", seatNames.get(engine.landlord()))
                    + "    " + i18n("landlord.bottom", displayCards(engine.bottom())));
        } else {
            bottomLabel.setText("");
        }

        // 上一手
        if (engine.lastCombo() != null) {
            lastPlayLabel.setText(i18n("landlord.lastplay",
                    seatNames.get(engine.lastPlayer()) + ": " + displayCards(engine.lastCards())));
        } else {
            lastPlayLabel.setText(i18n("landlord.free"));
        }

        // 状态与按钮
        boolean myTurn = engine.turn() == localSeat;
        boolean bidding = engine.phase() == LandlordEngine.Phase.BIDDING;
        boolean playing = engine.phase() == LandlordEngine.Phase.PLAYING;
        if (bidding) {
            statusLabel.setText(myTurn ? i18n("landlord.status.bid_you")
                    : i18n("landlord.status.bidding", seatNames.get(engine.turn())));
        } else if (playing) {
            statusLabel.setText(myTurn ? i18n("landlord.status.you")
                    : i18n("landlord.status.playing", seatNames.get(engine.turn())));
        }
        bidButton.setVisible(bidding && myTurn);
        bidButton.setManaged(bidButton.isVisible());
        noBidButton.setVisible(bidButton.isVisible());
        noBidButton.setManaged(bidButton.isVisible());
        playButton.setVisible(playing && myTurn);
        playButton.setManaged(playButton.isVisible());
        passButton.setVisible(playButton.isVisible());
        passButton.setManaged(playButton.isVisible());
        clearButton.setVisible(playButton.isVisible());
        clearButton.setManaged(playButton.isVisible());
        passButton.setDisable(engine.lastCombo() == null || engine.lastPlayer() == localSeat);
    }

    /// 单机模式：若当前轮到电脑，延时执行一步 AI 行动。
    private void maybeScheduleAi() {
        if (session != null || finished) {
            return;
        }
        if (engine.phase() == LandlordEngine.Phase.FINISHED || engine.turn() == localSeat) {
            return;
        }
        if (aiTransition != null) {
            aiTransition.stop();
        }
        PauseTransition transition = new PauseTransition(Duration.millis(700));
        transition.setOnFinished(event -> {
            int seat = engine.turn();
            if (engine.phase() == LandlordEngine.Phase.BIDDING) {
                boolean call = LandlordAI.shouldBid(engine.hand(seat));
                applyEvent(null, "BID|" + seat + "|" + (call ? "1" : "0"));
            } else if (engine.phase() == LandlordEngine.Phase.PLAYING) {
                boolean free = engine.lastCombo() == null || engine.lastPlayer() == seat;
                List<Integer> cards = LandlordAI.choose(engine.hand(seat), free ? null : engine.lastCombo());
                if (cards.isEmpty()) {
                    applyEvent(null, "PASS|" + seat);
                } else {
                    applyEvent(null, "PLAY|" + seat + "|" + csv(cards));
                }
            }
        });
        aiTransition = transition;
        transition.play();
    }

    /// 展示结算。
    private void showResult() {
        boolean selfWin = engine.landlordWon() == (localSeat == engine.landlord());
        String winnerText = engine.landlordWon() ? i18n("landlord.win.landlord") : i18n("landlord.win.peasant");
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle(i18n("landlord.title"));
        alert.setHeaderText(selfWin ? i18n("landlord.win.self") : i18n("landlord.win.lose"));
        alert.setContentText(winnerText + "\n" + i18n("landlord.win.winner", seatNames.get(engine.winner())));
        alert.initOwner(stage);
        alert.show();
    }

    /// 向日志区追加一行。
    ///
    /// @param text 文本
    private void appendLog(String text) {
        logArea.appendText(text + "\n");
    }

    /// 把牌列表拼成 CSV。
    ///
    /// @param cards 牌
    /// @return 逗号分隔文本
    private static String csv(List<Integer> cards) {
        StringBuilder builder = new StringBuilder();
        for (int card : cards) {
            if (builder.length() > 0) {
                builder.append(',');
            }
            builder.append(card);
        }
        return builder.toString();
    }

    /// 解析 CSV 牌列表。
    ///
    /// @param text 逗号分隔文本
    /// @return 牌列表
    private static List<Integer> parseCards(String text) {
        List<Integer> cards = new ArrayList<>();
        for (String part : text.split(",")) {
            try {
                cards.add(Integer.parseInt(part.trim()));
            } catch (NumberFormatException ignored) {
                // 忽略非法片段
            }
        }
        return cards;
    }

    /// 把一手牌转成显示文本。
    ///
    /// @param cards 牌
    /// @return 空格分隔的牌面
    private static String displayCards(List<Integer> cards) {
        StringBuilder builder = new StringBuilder();
        for (int card : LandlordCards.sorted(cards)) {
            if (builder.length() > 0) {
                builder.append(' ');
            }
            builder.append(LandlordCards.display(card));
        }
        return builder.toString();
    }
}
