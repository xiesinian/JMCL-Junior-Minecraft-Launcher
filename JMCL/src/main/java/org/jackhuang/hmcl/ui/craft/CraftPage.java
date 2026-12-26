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
package org.jackhuang.hmcl.ui.craft;

import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.PauseTransition;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.image.ImageView;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.Dragboard;
import javafx.scene.input.MouseButton;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.util.Duration;
import org.jackhuang.hmcl.ui.Controllers;
import org.jackhuang.hmcl.ui.FXUtils;
import org.jackhuang.hmcl.ui.construct.MessageDialogPane;
import org.jackhuang.hmcl.ui.craft.lan.LanDiscovery;
import org.jackhuang.hmcl.ui.craft.lan.LanRoom;
import org.jackhuang.hmcl.ui.craft.lan.LanRoomClient;
import org.jackhuang.hmcl.ui.craft.lan.LanRoomServer;
import org.jackhuang.hmcl.ui.decorator.DecoratorAnimatedPage;
import org.jackhuang.hmcl.ui.decorator.DecoratorPage;
import org.jackhuang.hmcl.ui.multiplayer.LobbyProtocol;
import org.jackhuang.hmcl.ui.multiplayer.MultiplayerGame;
import org.jackhuang.hmcl.ui.multiplayer.MultiplayerSession;
import org.jackhuang.hmcl.ui.multiplayer.PlayerNames;
import org.jetbrains.annotations.NotNullByDefault;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;

import static org.jackhuang.hmcl.util.i18n.I18n.i18n;

/// 模拟工作台页面。
///
/// 页面包含三种模拟设备与一个 Minecraft 风格的物品栏：
///
/// - 工作台：把材料拖进 3×3 格子合成，再从产物格取走成品；
/// - 熔炉：把可烧炼的原料与燃料放进熔炉，等待片刻得到产物；
/// - 铁砧：合并两个同类工具或重命名物品；
/// - 物品栏：27 格背包加 9 格快捷栏，支持拖拽与合并。
///
/// 页面有两种模式：
///
/// - 合成模式：从创造模式物品库无限取用基础材料，自由合成；
/// - 挑战模式：限时合成指定物品获得分数，可在局域网创建房间或搜索房间进行联机对抗，
///   房间内所有玩家共享同一题目序列，时间结束时得分最高者获胜。
@NotNullByDefault
public final class CraftPage extends DecoratorAnimatedPage implements DecoratorPage {

    /// 背包格数（3 行 × 9 列）。
    private static final int MAIN_SLOTS = 27;

    /// 快捷栏格数。
    private static final int HOTBAR_SLOTS = 9;

    /// 物品栏总格数。
    private static final int INVENTORY_SLOTS = MAIN_SLOTS + HOTBAR_SLOTS;

    /// 单个物品格子可堆叠的最大数量。
    private static final int MAX_STACK = 64;

    /// 挑战模式默认时长（秒）。
    private static final int CHALLENGE_SECONDS = 180;

    /// 单个物品格子的边长（像素），与 [ItemSlot] 的尺寸保持一致。
    private static final int SLOT_PIXELS = 44;

    /// 相邻格子的间距（像素）。
    private static final int SLOT_GAP = 4;

    /// 卡片内边距（像素），左右各一份。
    private static final int CARD_PADDING = 12;

    /// 快捷栏整行宽度：9 个格子、8 个间隙加卡片左右内边距，左侧设备栏按此宽度对齐。
    private static final int HOTBAR_WIDTH =
            HOTBAR_SLOTS * SLOT_PIXELS + (HOTBAR_SLOTS - 1) * SLOT_GAP + CARD_PADDING * 2;

    /// 熔炉每次烧炼所需时间（秒）。
    private static final int FURNACE_SECONDS = 4;

    /// 页面标题栏状态。
    private final ReadOnlyObjectWrapper<State> state =
            new ReadOnlyObjectWrapper<>(State.fromTitle(i18n("craft.title"), -1));

    /// 背包与快捷栏的物品。
    private final CraftStack @Nullable [] inventory = new CraftStack[INVENTORY_SLOTS];

    /// 工作台 3×3 格子。
    private final CraftStack @Nullable [] grid = new CraftStack[9];

    /// 熔炉的三个格子：原料、燃料、产物。
    private final CraftStack @Nullable [] furnace = new CraftStack[3];

    /// 铁砧的三个格子：两个输入与一个产物。
    private final CraftStack @Nullable [] anvil = new CraftStack[3];

    /// 工作台产物格的数据访问器。
    private final ArraySlot resultData = new ArraySlot(new CraftStack[1], 0);

    /// 背包与快捷栏的格子控件。
    private final ItemSlot[] inventorySlots = new ItemSlot[INVENTORY_SLOTS];

    /// 工作台格子的控件。
    private final ItemSlot[] gridSlots = new ItemSlot[9];

    /// 熔炉格子的控件。
    private final ItemSlot[] furnaceSlots = new ItemSlot[3];

    /// 铁砧格子的控件。
    private final ItemSlot[] anvilSlots = new ItemSlot[3];

    /// 工作台产物格。
    private final ItemSlot resultSlot = new ItemSlot(resultData, true, () -> {
    });

    /// 当前正在拖动的物品。
    private @Nullable CraftStack draggingStack;

    /// 拖动来源格子，来自物品库时为 `null`。
    private @Nullable ItemSlot draggingSource;

    /// 拖动是否来自产物格。
    private boolean draggingFromResult;

    /// 当前匹配到的配方。
    private @Nullable CraftRecipe matchedRecipe;

    /// 合成模式按钮。
    private final ToggleButton creativeModeButton = new ToggleButton(i18n("craft.mode.creative"));

    /// 挑战模式按钮。
    private final ToggleButton challengeModeButton = new ToggleButton(i18n("craft.mode.challenge"));

    /// 合成模式面板。
    private final VBox creativeCard = new VBox(8);

    /// 物品库的搜索框。
    private final TextField itemSearchField = new TextField();

    /// 物品库的物品格子容器。
    private final FlowPane palette = new FlowPane(4, 4);

    /// 物品库的匹配数量标签。
    private final Label paletteCountLabel = new Label();

    /// 挑战模式面板。
    private final VBox challengeCard = new VBox(8);

    /// 熔炉状态文字。
    private final Label furnaceStatus = new Label(i18n("craft.furnace.idle"));

    /// 铁砧重命名输入框。
    private final TextField anvilNameField = new TextField();

    /// 熔炉烧炼动画。
    private final PauseTransition furnaceBurn = new PauseTransition(Duration.seconds(FURNACE_SECONDS));

    /// 熔炉当前是否正在烧炼。
    private boolean furnaceBusy;

    /// 挑战题目标签。
    private final Label targetLabel = new Label();

    /// 挑战材料标签。
    private final Label materialsLabel = new Label();

    /// 挑战计时标签。
    private final Label timerLabel = new Label();

    /// 挑战得分标签。
    private final Label scoreLabel = new Label();

    /// 联机状态标签。
    private final Label lanStatusLabel = new Label();

    /// 联机记分板标签。
    private final Label boardLabel = new Label();

    /// 搜索到的房间列表容器。
    private final VBox roomListBox = new VBox(4);

    /// 挑战会话。
    private final CraftSession session = new CraftSession(CHALLENGE_SECONDS);

    /// 挑战计时器。
    private final Timeline challengeTicker = new Timeline();

    /// 是否处于挑战模式。
    private boolean challengeMode;

    /// 上一道题目的产物 id，用于判断是否需要重新发放材料。
    private @Nullable String lastTargetId;

    /// 房间服务端，仅房主持有。
    private @Nullable LanRoomServer server;

    /// 房间客户端，仅加入者持有。
    private @Nullable LanRoomClient client;

    /// 局域网房间发现器。
    private @Nullable LanDiscovery discovery;

    /// 统一联机大厅的会话，从大厅进入挑战时为非空。
    private @Nullable MultiplayerSession lobbySession;

    /// 大厅会话的记分板监听者，离开挑战时注销。
    private @Nullable MultiplayerSession.Listener lobbyListener;

    /// 联机玩家名。
    private final String playerName = PlayerNames.current();

    /// 已展示过的房间地址，避免重复添加。
    private final Set<String> knownRooms = new HashSet<>();

    /// 创建模拟工作台页面。
    public CraftPage() {
        // 先扫描客户端 jar，尽量把原版物品都放进物品库
        VanillaItemCatalog.ensureLoaded();

        ToggleGroup modeGroup = new ToggleGroup();
        creativeModeButton.setToggleGroup(modeGroup);
        challengeModeButton.setToggleGroup(modeGroup);
        creativeModeButton.setSelected(true);
        creativeModeButton.setOnAction(event -> {
            if (!creativeModeButton.isSelected()) {
                creativeModeButton.setSelected(true);
                return;
            }
            setChallengeMode(false);
        });
        challengeModeButton.setOnAction(event -> {
            if (!challengeModeButton.isSelected()) {
                challengeModeButton.setSelected(true);
                return;
            }
            setChallengeMode(true);
        });

        Label modeHint = new Label(i18n("craft.mode.creative.hint"));
        modeHint.getStyleClass().add("subtitle-label");
        HBox modeBar = new HBox(8, creativeModeButton, challengeModeButton, modeHint);
        modeBar.setAlignment(Pos.CENTER_LEFT);

        HBox main = new HBox(16, createDeviceColumn(), createInventoryColumn());
        main.setAlignment(Pos.TOP_LEFT);

        VBox content = new VBox(12, modeBar, main);
        content.setPadding(new Insets(16));

        ScrollPane scrollPane = new ScrollPane(content);
        scrollPane.setFitToWidth(true);
        FXUtils.smoothScrolling(scrollPane);
        setCenter(scrollPane);

        session.setListener(this::onSessionChanged);
        furnaceBurn.setOnFinished(event -> finishFurnaceBurn());
        anvilNameField.textProperty().addListener((observable, oldValue, newValue) -> updateAnvil());

        modeHint.textProperty().bind(Bindings.createStringBinding(
                () -> challengeModeButton.isSelected()
                        ? i18n("craft.mode.challenge.hint")
                        : i18n("craft.mode.creative.hint"),
                challengeModeButton.selectedProperty()));

        refreshCrafting();
        refreshInventory();
    }

    // ==== 布局 ====

    /// 创建左侧设备栏：工作台、快捷栏、熔炉与铁砧。
    ///
    /// 快捷栏紧贴工作台下方，取走产物后可以直接往下拖进 1–9 格。
    ///
    /// @return 设备栏容器
    private VBox createDeviceColumn() {
        VBox column = new VBox(12, createWorkbenchCard(), createHotbarCard(),
                createFurnaceCard(), createAnvilCard());
        column.setPrefWidth(HOTBAR_WIDTH);
        column.setMinWidth(HOTBAR_WIDTH);
        return column;
    }

    /// 创建工作台面板。
    ///
    /// @return 工作台面板
    private VBox createWorkbenchCard() {
        GridPane gridPane = new GridPane();
        gridPane.setHgap(4);
        gridPane.setVgap(4);
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 3; column++) {
                int index = row * 3 + column;
                ItemSlot slot = new ItemSlot(new ArraySlot(grid, index), false, this::refreshCrafting);
                gridSlots[index] = slot;
                gridPane.add(slot, column, row);
            }
        }

        resultSlot.setOnMouseClicked(event -> takeCraftResult());

        Label arrow = new Label("→");
        arrow.setFont(Font.font(20));
        HBox row = new HBox(10, gridPane, arrow, resultSlot);
        row.setAlignment(Pos.CENTER_LEFT);

        Label hint = new Label(i18n("craft.workbench.hint"));
        hint.getStyleClass().add("subtitle-label");
        hint.setWrapText(true);

        VBox card = createCard(i18n("craft.workbench"), row, hint);
        card.setPrefWidth(HOTBAR_WIDTH);
        return card;
    }

    /// 创建熔炉面板。
    ///
    /// @return 熔炉面板
    private VBox createFurnaceCard() {
        furnaceSlots[0] = new ItemSlot(new ArraySlot(furnace, 0), false, this::updateFurnace);
        furnaceSlots[1] = new ItemSlot(new ArraySlot(furnace, 1), false, this::updateFurnace);
        furnaceSlots[2] = new ItemSlot(new ArraySlot(furnace, 2), true, () -> {
        });
        furnaceSlots[2].setOnMouseClicked(event -> takeFurnaceResult());

        Label arrow = new Label("→");
        arrow.setFont(Font.font(20));

        VBox inputBox = new VBox(2, new Label(i18n("craft.furnace.input")), furnaceSlots[0]);
        VBox fuelBox = new VBox(2, new Label(i18n("craft.furnace.fuel")), furnaceSlots[1]);
        VBox outputBox = new VBox(2, new Label(i18n("craft.furnace.output")), furnaceSlots[2]);
        inputBox.setAlignment(Pos.CENTER);
        fuelBox.setAlignment(Pos.CENTER);
        outputBox.setAlignment(Pos.CENTER);

        HBox row = new HBox(10, inputBox, fuelBox, arrow, outputBox);
        row.setAlignment(Pos.CENTER_LEFT);

        Label hint = new Label(i18n("craft.furnace.hint"));
        hint.getStyleClass().add("subtitle-label");
        hint.setWrapText(true);

        VBox card = createCard(i18n("craft.furnace"), row, furnaceStatus, hint);
        card.setPrefWidth(HOTBAR_WIDTH);
        return card;
    }

    /// 创建铁砧面板。
    ///
    /// @return 铁砧面板
    private VBox createAnvilCard() {
        anvilSlots[0] = new ItemSlot(new ArraySlot(anvil, 0), false, this::updateAnvil);
        anvilSlots[1] = new ItemSlot(new ArraySlot(anvil, 1), false, this::updateAnvil);
        anvilSlots[2] = new ItemSlot(new ArraySlot(anvil, 2), true, () -> {
        });
        anvilSlots[2].setOnMouseClicked(event -> takeAnvilResult());

        Label arrow = new Label("→");
        arrow.setFont(Font.font(20));

        HBox row = new HBox(10, anvilSlots[0], anvilSlots[1], arrow, anvilSlots[2]);
        row.setAlignment(Pos.CENTER_LEFT);

        anvilNameField.setPromptText(i18n("craft.anvil.name"));

        Label hint = new Label(i18n("craft.anvil.hint"));
        hint.getStyleClass().add("subtitle-label");
        hint.setWrapText(true);

        VBox card = createCard(i18n("craft.anvil"), row, anvilNameField, hint);
        card.setPrefWidth(HOTBAR_WIDTH);
        return card;
    }

    /// 创建右侧物品栏与模式面板。
    ///
    /// @return 物品栏列
    private VBox createInventoryColumn() {
        creativeCard.setPadding(new Insets(12));
        creativeCard.getStyleClass().add("card-non-transparent");

        itemSearchField.setPromptText(i18n("craft.creative.search"));
        itemSearchField.textProperty().addListener(
                (observable, oldValue, newValue) -> refreshPalette(newValue));

        ScrollPane paletteScroll = new ScrollPane(palette);
        paletteScroll.setFitToWidth(true);
        paletteScroll.setPrefViewportHeight(260);
        paletteScroll.setMaxHeight(260);
        FXUtils.smoothScrolling(paletteScroll);

        Label creativeHint = new Label(i18n("craft.creative.hint"));
        creativeHint.getStyleClass().add("subtitle-label");
        creativeHint.setWrapText(true);
        paletteCountLabel.getStyleClass().add("subtitle-label");

        creativeCard.getChildren().setAll(titleLabel(i18n("craft.creative")), itemSearchField,
                paletteScroll, paletteCountLabel, creativeHint);
        refreshPalette("");

        challengeCard.setPadding(new Insets(12));
        challengeCard.getStyleClass().add("card-non-transparent");
        challengeCard.getChildren().setAll(
                titleLabel(i18n("craft.mode.challenge")),
                targetLabel, materialsLabel, timerLabel, scoreLabel,
                createLanButtons(), lanStatusLabel, roomListBox, boardLabel);
        challengeCard.setVisible(false);
        challengeCard.setManaged(false);

        targetLabel.setFont(Font.font(15));
        targetLabel.setWrapText(true);
        materialsLabel.setWrapText(true);
        boardLabel.setWrapText(true);
        lanStatusLabel.getStyleClass().add("subtitle-label");
        roomListBox.setPadding(new Insets(4, 0, 0, 0));

        VBox inventoryCard = createInventoryCard();

        VBox column = new VBox(12, creativeCard, challengeCard, inventoryCard);
        return column;
    }

    /// 创建快捷栏面板。
    ///
    /// 快捷栏单独成卡放在工作台下方，取走产物后可以直接往下拖进 1–9 格，
    /// 不必跨过大半个窗口去找物品栏。
    ///
    /// @return 快捷栏面板
    private VBox createHotbarCard() {
        HBox hotbar = new HBox(SLOT_GAP);
        for (int index = 0; index < HOTBAR_SLOTS; index++) {
            int slotIndex = MAIN_SLOTS + index;
            ItemSlot slot = new ItemSlot(new ArraySlot(inventory, slotIndex), false, this::refreshCrafting);
            slot.setHotbarIndex(index + 1);
            inventorySlots[slotIndex] = slot;
            hotbar.getChildren().add(slot);
        }

        Label hint = new Label(i18n("craft.hotbar.hint"));
        hint.getStyleClass().add("subtitle-label");
        hint.setWrapText(true);

        VBox card = createCard(i18n("craft.hotbar"), hotbar, hint);
        card.setPrefWidth(HOTBAR_WIDTH);
        return card;
    }

    /// 创建物品栏面板。
    ///
    /// 物品栏只保留 27 格主背包，1–9 快捷栏已经移到工作台下方。
    ///
    /// @return 物品栏面板
    private VBox createInventoryCard() {
        GridPane mainGrid = new GridPane();
        mainGrid.setHgap(SLOT_GAP);
        mainGrid.setVgap(SLOT_GAP);
        for (int index = 0; index < MAIN_SLOTS; index++) {
            ItemSlot slot = new ItemSlot(new ArraySlot(inventory, index), false, this::refreshCrafting);
            inventorySlots[index] = slot;
            mainGrid.add(slot, index % 9, index / 9);
        }

        Label hint = new Label(i18n("craft.inventory.hint"));
        hint.getStyleClass().add("subtitle-label");
        hint.setWrapText(true);

        return createCard(i18n("craft.inventory"), mainGrid, createTrashZone(), hint);
    }

    /// 创建丢弃区：把背包里的物品拖到这里即可删除（JP-2）。
    ///
    /// 挑战模式剩余的材料在合成模式下也能借此清理；产物格与物品库的新材料不允许直接丢弃。
    ///
    /// @return 丢弃区
    private Region createTrashZone() {
        Label label = new Label(i18n("craft.inventory.trash"));
        label.getStyleClass().add("subtitle-label");
        StackPane zone = new StackPane(label);
        zone.setPrefHeight(44);
        zone.setStyle("-fx-border-color: #8a4a4a; -fx-border-style: dashed; -fx-border-width: 2;"
                + " -fx-border-radius: 4; -fx-background-radius: 4;");

        zone.setOnDragOver(event -> {
            if (draggingSource != null && !draggingFromResult) {
                event.acceptTransferModes(TransferMode.MOVE);
            }
            event.consume();
        });
        zone.setOnDragDropped(event -> {
            ItemSlot source = draggingSource;
            boolean accepted = false;
            if (source != null && !draggingFromResult) {
                source.setStack(null);
                accepted = true;
            }
            draggingStack = null;
            draggingSource = null;
            draggingFromResult = false;
            event.setDropCompleted(accepted);
            event.consume();
        });
        return zone;
    }

    /// 创建一个带标题与内容的面板。
    ///
    /// @param title 面板标题
    /// @param nodes 面板内容
    /// @return 面板容器
    private VBox createCard(String title, javafx.scene.Node... nodes) {
        VBox card = new VBox(8);
        card.setPadding(new Insets(CARD_PADDING));
        card.getStyleClass().add("card-non-transparent");
        card.getChildren().add(titleLabel(title));
        card.getChildren().addAll(nodes);
        return card;
    }

    /// 创建卡片标题标签。
    ///
    /// @param text 标题文字
    /// @return 标题标签
    private static Label titleLabel(String text) {
        Label label = new Label(text);
        label.setFont(Font.font(15));
        return label;
    }

    /// 按关键字刷新物品库内容。
    ///
    /// 关键字为空时展示物品库里已注册的全部物品（含从原版客户端扫描到的全部物品）；
    /// 否则在所有已注册物品中按 id、中文名或英文名匹配。
    ///
    /// @param query 搜索关键字
    private void refreshPalette(@Nullable String query) {
        String keyword = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        palette.getChildren().clear();

        List<CraftItem> candidates = new ArrayList<>();
        for (CraftItem item : CraftItems.all()) {
            if (keyword.isEmpty()
                    || item.id().toLowerCase(Locale.ROOT).contains(keyword)
                    || item.nameZh().toLowerCase(Locale.ROOT).contains(keyword)
                    || item.nameEn().toLowerCase(Locale.ROOT).contains(keyword)) {
                candidates.add(item);
            }
        }

        for (CraftItem item : candidates) {
            palette.getChildren().add(createPaletteCell(item));
        }
        paletteCountLabel.setText(i18n("craft.creative.count", palette.getChildren().size()));
    }

    /// 创建创造模式物品库中的一个材料格子。
    ///
    /// 物品库是无限的，点击会把一个材料放进物品栏，拖动则直接把一个材料放到目标格子。
    ///
    /// @param item 材料
    /// @return 材料格子
    private Region createPaletteCell(CraftItem item) {
        StackPane cell = new StackPane();
        cell.setPrefSize(44, 44);
        cell.setMinSize(44, 44);
        cell.setMaxSize(44, 44);
        cell.setStyle(slotStyle());

        ImageView icon = new ImageView(CraftTextures.of(item));
        icon.setFitWidth(32);
        icon.setFitHeight(32);
        icon.setPreserveRatio(true);
        icon.setSmooth(false);
        cell.getChildren().add(icon);
        Tooltip.install(cell, new Tooltip(item.displayName()));

        cell.setOnMouseClicked(event -> {
            addToInventory(CraftStack.of(item, 1));
            refreshCrafting();
        });
        cell.setOnDragDetected(event -> {
            Dragboard dragboard = cell.startDragAndDrop(TransferMode.COPY);
            ClipboardContent content = new ClipboardContent();
            content.putString(item.id());
            dragboard.setContent(content);
            draggingStack = CraftStack.of(item, 1);
            draggingSource = null;
            draggingFromResult = false;
            event.consume();
        });
        return cell;
    }

    /// 创建联机按钮行。
    ///
    /// @return 按钮行
    private HBox createLanButtons() {
        var createButton = FXUtils.newRaisedButton(i18n("craft.lan.create"));
        createButton.setOnAction(event -> createRoom());

        var searchButton = FXUtils.newBorderButton(i18n("craft.lan.search"));
        searchButton.setOnAction(event -> searchRooms());

        var stopButton = FXUtils.newBorderButton(i18n("craft.lan.stop"));
        stopButton.setOnAction(event -> {
            closeLan();
            lanStatusLabel.setText(i18n("craft.lan.disconnected"));
        });

        HBox row = new HBox(8, createButton, searchButton, stopButton);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    // ==== 模式切换 ====

    /// 切换合成模式与挑战模式。
    ///
    /// @param challenge 是否进入挑战模式
    private void setChallengeMode(boolean challenge) {
        if (challengeMode == challenge) {
            return;
        }
        challengeMode = challenge;
        creativeCard.setVisible(!challenge);
        creativeCard.setManaged(!challenge);
        challengeCard.setVisible(challenge);
        challengeCard.setManaged(challenge);

        if (challenge) {
            startChallenge(System.currentTimeMillis());
        } else {
            stopChallenge();
        }
    }

    /// 使用指定种子开始挑战。
    ///
    /// @param seed 题目随机种子，联机时由房主共享
    private void startChallenge(long seed) {
        stopChallengeTicker();
        lastTargetId = null;
        session.start(seed);
        challengeTicker.getKeyFrames().setAll(new KeyFrame(Duration.seconds(1), event -> {
            session.tick();
            if (!session.isRunning()) {
                endChallenge();
            }
        }));
        challengeTicker.setCycleCount(Animation.INDEFINITE);
        challengeTicker.playFromStart();
        updateChallengeLabels();
    }

    /// 从统一联机大厅进入挑战模式。
    ///
    /// 题目种子由房主经大厅协议下发，房间内所有玩家的题目序列保持一致。
    ///
    /// @param session 联机会话
    /// @param config 大厅下发的配置串，约定为题目种子
    public void startMultiplayer(MultiplayerSession session, String config) {
        stopChallenge();
        lobbySession = session;
        challengeMode = true;
        challengeModeButton.setSelected(true);
        creativeCard.setVisible(false);
        creativeCard.setManaged(false);
        challengeCard.setVisible(true);
        challengeCard.setManaged(true);

        // 把大厅成员比分映射到现有的记分板标签
        MultiplayerSession.Listener listener = new MultiplayerSession.Listener() {
            @Override
            public void onWelcome(MultiplayerGame game, String roomName, String hostName) {
            }

            @Override
            public void onMembers(Map<String, LobbyProtocol.MemberStatus> members) {
                Map<String, Integer> scores = new LinkedHashMap<>();
                for (Map.Entry<String, LobbyProtocol.MemberStatus> entry : members.entrySet()) {
                    scores.put(entry.getKey(), entry.getValue().score());
                }
                updateBoard(scores);
            }

            @Override
            public void onChat(String sender, String text) {
            }

            @Override
            public void onStart(String startConfig) {
            }

            @Override
            public void onEnd(@Nullable String winner, Map<String, LobbyProtocol.MemberStatus> members) {
            }

            @Override
            public void onDisconnected() {
            }
        };
        lobbyListener = listener;
        session.addListener(listener);

        long seed;
        try {
            seed = Long.parseLong(config.trim());
        } catch (NumberFormatException e) {
            seed = System.currentTimeMillis();
        }
        startChallenge(seed);
    }

    /// 停止挑战并关闭联机。
    private void stopChallenge() {
        stopChallengeTicker();
        closeLan();
        MultiplayerSession currentLobby = lobbySession;
        MultiplayerSession.Listener currentListener = lobbyListener;
        if (currentLobby != null && currentListener != null) {
            currentLobby.removeListener(currentListener);
        }
        lobbySession = null;
        lobbyListener = null;
        lanStatusLabel.setText("");
        boardLabel.setText("");
    }

    /// 停止挑战计时器。
    private void stopChallengeTicker() {
        challengeTicker.stop();
    }

    /// 结束当前挑战。
    private void endChallenge() {
        stopChallengeTicker();
        MultiplayerSession currentLobby = lobbySession;
        if (currentLobby != null) {
            // 大厅模式：只上报本机结束，胜负由房主统一判定后在大厅弹窗展示
            currentLobby.sendDone(session.score());
            updateChallengeLabels();
            return;
        }
        LanRoomServer currentServer = server;
        if (currentServer != null) {
            currentServer.updateLocalScore(session.score());
            currentServer.finish();
        }
        updateChallengeLabels();
        if (client != null) {
            // 加入房间时以房主公布的最终结果为准，这里只提示等待
            lanStatusLabel.setText(i18n("craft.lan.wait_result"));
            return;
        }
        String message = i18n("craft.challenge.finish", session.score());
        Controllers.dialog(message, i18n("craft.mode.challenge"), MessageDialogPane.MessageType.INFO);
    }

    /// 挑战状态变化时的回调。
    ///
    /// @param current 当前会话
    private void onSessionChanged(CraftSession current) {
        CraftRecipe target = current.target();
        String targetId = target != null ? target.result().id() : null;
        if (challengeMode && !Objects.equals(targetId, lastTargetId)) {
            lastTargetId = targetId;
            fillChallengeMaterials(target);
        }
        if (lobbySession != null) {
            lobbySession.sendScore(current.score());
        } else if (server != null) {
            server.updateLocalScore(current.score());
        } else if (client != null) {
            client.sendScore(current.score());
        }
        updateChallengeLabels();
    }

    /// 为当前题目重新发放材料。
    ///
    /// @param target 当前题目，可能为 `null`
    private void fillChallengeMaterials(@Nullable CraftRecipe target) {
        for (int index = 0; index < INVENTORY_SLOTS; index++) {
            inventory[index] = null;
        }
        for (int index = 0; index < 9; index++) {
            grid[index] = null;
        }
        for (int index = 0; index < 3; index++) {
            furnace[index] = null;
            anvil[index] = null;
        }
        anvilNameField.clear();

        if (target != null) {
            for (Map.Entry<CraftItem, Integer> entry : target.ingredients().entrySet()) {
                addToInventory(CraftStack.of(entry.getKey(), entry.getValue()));
            }
            // 额外放入两个随机材料作为干扰项
            Random random = new Random();
            List<CraftItem> materials = CraftItems.baseMaterials();
            for (int i = 0; i < 2; i++) {
                addToInventory(CraftStack.of(materials.get(random.nextInt(materials.size())), 1 + random.nextInt(3)));
            }
        }

        refreshInventory();
        refreshCrafting();
        updateFurnace();
        updateAnvil();
    }

    /// 刷新挑战面板文字。
    private void updateChallengeLabels() {
        CraftRecipe target = session.target();
        if (target == null) {
            targetLabel.setText(i18n("craft.challenge.start"));
            materialsLabel.setText("");
        } else {
            targetLabel.setText(i18n("craft.challenge.target", target.result().displayName()));
            materialsLabel.setText(i18n("craft.challenge.materials", describeIngredients(target)));
        }
        timerLabel.setText(i18n("craft.challenge.timer", session.remainingSeconds()));
        scoreLabel.setText(i18n("craft.challenge.score", session.score()));
    }

    /// 把材料数量表转换成可读文本。
    ///
    /// @param recipe 配方
    /// @return 形如 `钻石 ×3、木棍 ×2` 的文本
    private static String describeIngredients(CraftRecipe recipe) {
        StringBuilder builder = new StringBuilder();
        for (Map.Entry<CraftItem, Integer> entry : recipe.ingredients().entrySet()) {
            if (builder.length() > 0) {
                builder.append(i18n("craft.list.separator"));
            }
            builder.append(entry.getKey().displayName()).append(" ×").append(entry.getValue());
        }
        return builder.toString();
    }

    // ==== 合成 ====

    /// 重新计算 3×3 格子的合成产物。
    private void refreshCrafting() {
        CraftItem @Nullable [] items = new CraftItem[9];
        for (int index = 0; index < 9; index++) {
            CraftStack stack = grid[index];
            items[index] = stack != null ? stack.item() : null;
        }
        matchedRecipe = CraftRecipes.find(items);
        if (matchedRecipe == null) {
            resultData.set(null);
        } else {
            resultData.set(CraftStack.of(matchedRecipe.result(), matchedRecipe.resultCount()));
        }
        resultSlot.refresh();
    }

    /// 取走工作台产物。
    private void takeCraftResult() {
        CraftStack result = resultData.get();
        if (result == null) {
            return;
        }
        if (!addToInventory(result)) {
            return;
        }
        consumeIngredients();
        refreshCrafting();
        refreshInventory();
        notifyCrafted(result.item());
    }

    /// 消耗工作台格子里每格一个材料。
    private void consumeIngredients() {
        for (int index = 0; index < 9; index++) {
            CraftStack stack = grid[index];
            if (stack != null) {
                grid[index] = stack.count() > 1 ? stack.withCount(stack.count() - 1) : null;
                gridSlots[index].refresh();
            }
        }
    }

    /// 通知挑战会话完成了一次合成。
    ///
    /// @param crafted 合成出的物品
    private void notifyCrafted(CraftItem crafted) {
        if (challengeMode && session.isRunning() && session.complete(crafted)) {
            updateChallengeLabels();
        }
    }

    // ==== 熔炉 ====

    /// 判断物品能否作为熔炉燃料。
    ///
    /// @param item 物品
    /// @return 能否作为燃料
    private static boolean isFuel(CraftItem item) {
        return item == CraftItems.COAL || item == CraftItems.CHARCOAL
                || item == CraftItems.OAK_PLANKS || item == CraftItems.STICK
                || item == CraftItems.OAK_LOG;
    }

    /// 检查熔炉条件并按需要开始烧炼。
    private void updateFurnace() {
        if (furnaceBusy) {
            return;
        }
        CraftStack input = furnace[0];
        CraftStack fuel = furnace[1];
        if (input == null || fuel == null || furnace[2] != null
                || !isFuel(fuel.item()) || CraftRecipes.smelt(input.item()) == null) {
            furnaceStatus.setText(i18n("craft.furnace.idle"));
            return;
        }
        furnaceBusy = true;
        furnaceStatus.setText(i18n("craft.furnace.burning"));
        furnaceBurn.playFromStart();
    }

    /// 完成一次烧炼，消耗原料与燃料并产出结果。
    private void finishFurnaceBurn() {
        furnaceBusy = false;
        CraftStack input = furnace[0];
        CraftStack fuel = furnace[1];
        CraftItem result = input != null ? CraftRecipes.smelt(input.item()) : null;
        if (input == null || fuel == null || result == null || furnace[2] != null) {
            updateFurnace();
            return;
        }

        furnace[2] = CraftStack.of(result, 1);
        furnaceSlots[2].refresh();
        furnace[0] = input.count() > 1 ? input.withCount(input.count() - 1) : null;
        furnace[1] = fuel.count() > 1 ? fuel.withCount(fuel.count() - 1) : null;
        furnaceSlots[0].refresh();
        furnaceSlots[1].refresh();
        updateFurnace();
    }

    /// 取走熔炉产物。
    private void takeFurnaceResult() {
        CraftStack result = furnace[2];
        if (result == null || !addToInventory(result)) {
            return;
        }
        furnace[2] = null;
        furnaceSlots[2].refresh();
        refreshInventory();
        updateFurnace();
    }

    // ==== 铁砧 ====

    /// 根据两个输入格与名称输入框刷新铁砧产物。
    private void updateAnvil() {
        CraftStack first = anvil[0];
        CraftStack second = anvil[1];
        CraftStack output = null;
        if (first != null) {
            if (second == null) {
                output = first;
            } else {
                CraftItem combined = combineAnvil(first.item(), second.item());
                if (combined != null) {
                    output = CraftStack.of(combined, 1);
                }
            }
            String name = anvilNameField.getText();
            if (output != null && name != null && !name.isBlank()) {
                output = new CraftStack(output.item(), output.count(), name.trim());
            }
        }
        anvil[2] = output;
        anvilSlots[2].refresh();
    }

    /// 计算铁砧合并结果。
    ///
    /// 相同物品合并为一件；同类工具会升级到更高一级的材质。
    ///
    /// @param first 第一个物品
    /// @param second 第二个物品
    /// @return 合并结果，无法合并时返回 `null`
    private static @Nullable CraftItem combineAnvil(CraftItem first, CraftItem second) {
        if (first.id().equals(second.id())) {
            return first;
        }
        int splitFirst = first.id().indexOf('_');
        int splitSecond = second.id().indexOf('_');
        if (splitFirst < 0 || splitSecond < 0) {
            return null;
        }
        if (!first.id().substring(splitFirst).equals(second.id().substring(splitSecond))) {
            return null;
        }
        int tierFirst = tierOf(first.id());
        int tierSecond = tierOf(second.id());
        if (tierFirst == 0 || tierSecond == 0) {
            return null;
        }
        return tierFirst >= tierSecond ? first : second;
    }

    /// 返回工具材质等级。
    ///
    /// @param id 物品 id
    /// @return 木=1、石=2、铁=3、钻石=4，非工具返回 0
    private static int tierOf(String id) {
        if (id.startsWith("wooden_")) {
            return 1;
        } else if (id.startsWith("stone_")) {
            return 2;
        } else if (id.startsWith("iron_")) {
            return 3;
        } else if (id.startsWith("diamond_")) {
            return 4;
        }
        return 0;
    }

    /// 取走铁砧产物。
    private void takeAnvilResult() {
        CraftStack result = anvil[2];
        if (result == null || !addToInventory(result)) {
            return;
        }
        anvil[0] = null;
        anvil[1] = null;
        anvil[2] = null;
        anvilNameField.clear();
        for (ItemSlot slot : anvilSlots) {
            slot.refresh();
        }
        refreshInventory();
    }

    // ==== 拖拽 ====

    /// 处理一次物品拖放。
    ///
    /// @param target 目标格子
    /// @param incoming 被拖动的物品
    /// @param fromResult 是否来自产物格
    /// @param source 来源格子，来自物品库时为 `null`
    private void handleDrop(ItemSlot target, CraftStack incoming, boolean fromResult, @Nullable ItemSlot source) {
        if (fromResult) {
            if (target.getStack() != null && !target.getStack().isSameItem(incoming)) {
                return;
            }
            // 必须先消耗材料再放入产物：否则产物落在合成格里时，会立刻被当成材料再扣掉一个
            // （例如 4 个木板拖回合成格后只剩 3 个）。
            consumeIngredients();
            if (target.getStack() == null) {
                target.setStack(incoming);
            } else {
                target.setStack(target.getStack().withCount(
                        Math.min(MAX_STACK, target.getStack().count() + incoming.count())));
            }
            refreshCrafting();
            notifyCrafted(incoming.item());
        } else {
            if (source == target) {
                return;
            }
            CraftStack existing = target.getStack();
            if (existing == null) {
                target.setStack(incoming);
                if (source != null) {
                    source.setStack(null);
                }
            } else if (existing.isSameItem(incoming)) {
                int total = existing.count() + incoming.count();
                int merged = Math.min(MAX_STACK, total);
                target.setStack(existing.withCount(merged));
                if (source != null) {
                    source.setStack(total > merged ? incoming.withCount(total - merged) : null);
                }
            } else if (source != null) {
                target.setStack(incoming);
                source.setStack(existing);
            } else {
                return;
            }
        }
        refreshCrafting();
        updateFurnace();
        updateAnvil();
    }

    // ==== 物品栏 ====

    /// 把物品放进物品栏，优先合并到同类物品上。
    ///
    /// @param stack 要放入的物品
    /// @return 是否成功放入
    private boolean addToInventory(CraftStack stack) {
        for (int index = 0; index < INVENTORY_SLOTS; index++) {
            CraftStack existing = inventory[index];
            if (existing != null && existing.isSameItem(stack) && existing.count() < MAX_STACK) {
                int merged = Math.min(MAX_STACK, existing.count() + stack.count());
                inventory[index] = existing.withCount(merged);
                inventorySlots[index].refresh();
                if (merged == existing.count() + stack.count()) {
                    return true;
                }
                stack = stack.withCount(existing.count() + stack.count() - merged);
            }
        }
        for (int index = 0; index < INVENTORY_SLOTS; index++) {
            if (inventory[index] == null) {
                inventory[index] = stack;
                inventorySlots[index].refresh();
                return true;
            }
        }
        return false;
    }

    /// 右键把一堆物品对半分开，多出来的一半放入物品栏的空格或同类堆叠。
    ///
    /// 例如 4 个木板会被分成 2 个和 2 个；没有空位且无法合并时不做任何改动。
    ///
    /// @param slot 被右键的格子
    private void splitStack(ItemSlot slot) {
        CraftStack stack = slot.getStack();
        if (stack == null || stack.count() < 2) {
            return;
        }
        int keep = stack.count() - stack.count() / 2;
        int moved = stack.count() - keep;

        for (int index = 0; index < INVENTORY_SLOTS; index++) {
            ItemSlot target = inventorySlots[index];
            if (target == null || target == slot || inventory[index] != null) {
                continue;
            }
            slot.setStack(stack.withCount(keep));
            target.setStack(stack.withCount(moved));
            finishSplit();
            return;
        }

        for (int index = 0; index < INVENTORY_SLOTS; index++) {
            CraftStack existing = inventory[index];
            if (existing == null || !existing.isSameItem(stack) || existing.count() >= MAX_STACK) {
                continue;
            }
            int merged = Math.min(MAX_STACK, existing.count() + moved);
            slot.setStack(stack.withCount(keep));
            inventory[index] = existing.withCount(merged);
            inventorySlots[index].refresh();
            finishSplit();
            return;
        }
    }

    /// 拆分后刷新与合成相关的界面。
    private void finishSplit() {
        refreshCrafting();
        updateFurnace();
        updateAnvil();
        refreshInventory();
    }

    /// 重新渲染物品栏。
    private void refreshInventory() {
        for (ItemSlot slot : inventorySlots) {
            if (slot != null) {
                slot.refresh();
            }
        }
    }

    // ==== 联机 ====

    /// 创建联机房间并开始挑战。
    private void createRoom() {
        closeLan();
        long seed = System.currentTimeMillis();
        LanRoomServer newServer = new LanRoomServer(i18n("craft.lan.room_name", playerName), playerName,
                seed, CHALLENGE_SECONDS);
        try {
            newServer.start();
        } catch (IOException e) {
            lanStatusLabel.setText(i18n("craft.lan.error", e.getMessage()));
            return;
        }
        server = newServer;
        lanStatusLabel.setText(i18n("craft.lan.created", newServer.port()));
        updateBoard(newServer.scoreboard());
        startChallenge(seed);
    }

    /// 搜索局域网房间。
    private void searchRooms() {
        roomListBox.getChildren().clear();
        knownRooms.clear();
        closeDiscovery();
        LanDiscovery newDiscovery = new LanDiscovery();
        try {
            newDiscovery.start(room -> Platform.runLater(() -> addRoomEntry(room)));
        } catch (IOException e) {
            lanStatusLabel.setText(i18n("craft.lan.error", e.getMessage()));
            return;
        }
        discovery = newDiscovery;
        lanStatusLabel.setText(i18n("craft.lan.searching"));
    }

    /// 在房间列表中加入一个房间。
    ///
    /// @param room 发现的房间
    private void addRoomEntry(LanRoom room) {
        if (!knownRooms.add(room.addressText())) {
            return;
        }
        Label name = new Label(room.name());
        Label address = new Label(room.addressText());
        address.getStyleClass().add("subtitle-label");
        // 允许换行，避免长房间名 / 地址把「加入」按钮挤出可视区域（JP-1）
        name.setWrapText(true);
        address.setWrapText(true);

        VBox text = new VBox(1, name, address);
        var joinButton = FXUtils.newBorderButton(i18n("craft.lan.join"));
        joinButton.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        joinButton.setOnAction(event -> joinRoom(room));

        HBox row = new HBox(8, text, joinButton);
        row.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(text, javafx.scene.layout.Priority.ALWAYS);
        roomListBox.getChildren().add(row);
        lanStatusLabel.setText(i18n("craft.lan.found"));
    }

    /// 加入指定房间。
    ///
    /// @param room 要加入的房间
    private void joinRoom(LanRoom room) {
        closeLan();
        roomListBox.getChildren().clear();
        LanRoomClient newClient = new LanRoomClient();
        client = newClient;
        try {
            newClient.connect(room, playerName, new LanRoomClient.Listener() {
                @Override
                public void onWelcome(long seed, int durationSeconds, String roomName) {
                    Platform.runLater(() -> {
                        lanStatusLabel.setText(i18n("craft.lan.joined", roomName));
                        startChallenge(seed);
                    });
                }

                @Override
                public void onScoreboard(Map<String, Integer> scores) {
                    Platform.runLater(() -> updateBoard(scores));
                }

                @Override
                public void onEnd(@Nullable String winner, Map<String, Integer> scores) {
                    Platform.runLater(() -> {
                        stopChallengeTicker();
                        updateBoard(scores);
                        String result = winner != null
                                ? i18n("craft.challenge.win", winner)
                                : i18n("craft.challenge.tie");
                        Controllers.dialog(i18n("craft.challenge.finish", session.score()) + "\n" + result,
                                i18n("craft.mode.challenge"), MessageDialogPane.MessageType.INFO);
                    });
                }

                @Override
                public void onDisconnected() {
                    Platform.runLater(() -> lanStatusLabel.setText(i18n("craft.lan.disconnected")));
                }
            });
        } catch (IOException e) {
            lanStatusLabel.setText(i18n("craft.lan.error", e.getMessage()));
            client = null;
        }
    }

    /// 更新联机记分板文字。
    ///
    /// @param scores 玩家名到得分的映射
    private void updateBoard(Map<String, Integer> scores) {
        if (scores.isEmpty()) {
            boardLabel.setText("");
            return;
        }
        StringBuilder builder = new StringBuilder();
        for (Map.Entry<String, Integer> entry : new LinkedHashMap<>(scores).entrySet()) {
            if (builder.length() > 0) {
                builder.append("   ");
            }
            builder.append(entry.getKey()).append(": ").append(entry.getValue());
        }
        boardLabel.setText(i18n("craft.challenge.board", builder.toString()));
    }

    /// 关闭房间服务端、客户端与发现器。
    private void closeLan() {
        if (server != null) {
            server.close();
            server = null;
        }
        if (client != null) {
            client.close();
            client = null;
        }
        closeDiscovery();
        roomListBox.getChildren().clear();
        knownRooms.clear();
    }

    /// 关闭局域网发现器。
    private void closeDiscovery() {
        if (discovery != null) {
            discovery.close();
            discovery = null;
        }
    }

    // ==== 格子控件 ====

    /// 格子数据的访问接口，让格子控件与底层数组解耦。
    private interface SlotData {

        /// 返回格子中的物品。
        ///
        /// @return 物品，空格为 `null`
        @Nullable CraftStack get();

        /// 设置格子中的物品。
        ///
        /// @param stack 新物品，可以为 `null`
        void set(@Nullable CraftStack stack);
    }

    /// 基于数组的格子数据。
    private static final class ArraySlot implements SlotData {

        /// 底层数组。
        private final CraftStack @Nullable [] array;

        /// 数组下标。
        private final int index;

        /// 创建一个基于数组的格子数据。
        ///
        /// @param array 底层数组
        /// @param index 数组下标
        ArraySlot(CraftStack @Nullable [] array, int index) {
            this.array = array;
            this.index = index;
        }

        @Override
        public @Nullable CraftStack get() {
            return array[index];
        }

        @Override
        public void set(@Nullable CraftStack stack) {
            array[index] = stack;
        }
    }

    /// 物品格子控件，支持显示、拖拽与合并。
    private final class ItemSlot extends StackPane {

        /// 格子数据。
        private final SlotData data;

        /// 是否是产物格，产物格不能被放入物品。
        private final boolean output;

        /// 格子内容变化时的回调。
        private final Runnable onChanged;

        /// 显示物品像素贴图的视图。
        private final ImageView textureView = new ImageView();

        /// 显示堆叠数量的标签。
        private final Label countLabel = new Label();

        /// 显示快捷栏编号的标签。
        private final Label indexLabel = new Label();

        /// 物品名称提示。
        private final Tooltip tooltip = new Tooltip();

        /// 创建一个物品格子。
        ///
        /// @param data 格子数据
        /// @param output 是否是产物格
        /// @param onChanged 内容变化时的回调
        ItemSlot(SlotData data, boolean output, Runnable onChanged) {
            this.data = data;
            this.output = output;
            this.onChanged = onChanged;

            setPrefSize(44, 44);
            setMinSize(44, 44);
            setMaxSize(44, 44);
            setStyle(slotStyle());

            textureView.setFitWidth(32);
            textureView.setFitHeight(32);
            textureView.setPreserveRatio(true);
            textureView.setSmooth(false);
            textureView.setMouseTransparent(true);

            countLabel.setFont(Font.font(10));
            countLabel.setTextFill(Color.WHITE);
            countLabel.setMouseTransparent(true);
            StackPane.setAlignment(countLabel, Pos.BOTTOM_RIGHT);
            StackPane.setMargin(countLabel, new Insets(0, 3, 1, 0));

            indexLabel.setFont(Font.font(9));
            indexLabel.setTextFill(Color.web("#c8c8d0"));
            indexLabel.setMouseTransparent(true);
            StackPane.setAlignment(indexLabel, Pos.TOP_LEFT);
            StackPane.setMargin(indexLabel, new Insets(1, 0, 0, 3));

            getChildren().setAll(textureView, countLabel, indexLabel);
            Tooltip.install(this, tooltip);
            addDragHandlers();
            if (!output) {
                // 右键把整堆物品对半分开，方便分别放进合成格
                setOnMouseClicked(event -> {
                    if (event.getButton() == MouseButton.SECONDARY) {
                        splitStack(this);
                        event.consume();
                    }
                });
            }
            refresh();
        }

        /// 设置快捷栏编号。
        ///
        /// @param index 编号，从 1 开始
        void setHotbarIndex(int index) {
            indexLabel.setText(Integer.toString(index));
        }

        /// 返回格子中的物品。
        ///
        /// @return 物品，空格为 `null`
        @Nullable CraftStack getStack() {
            return data.get();
        }

        /// 设置格子中的物品并立即刷新显示。
        ///
        /// @param stack 新物品，可以为 `null`
        void setStack(@Nullable CraftStack stack) {
            data.set(stack);
            refresh();
            onChanged.run();
        }

        /// 重新渲染格子内容。
        void refresh() {
            CraftStack stack = data.get();
            if (stack == null) {
                textureView.setImage(null);
                countLabel.setText("");
                tooltip.setText("");
            } else {
                textureView.setImage(CraftTextures.of(stack.item()));
                countLabel.setText(stack.count() > 1 ? Integer.toString(stack.count()) : "");
                tooltip.setText(stack.displayName());
            }
        }

        /// 安装拖拽处理逻辑。
        private void addDragHandlers() {
            setOnDragDetected(event -> {
                CraftStack stack = getStack();
                if (stack == null) {
                    return;
                }
                Dragboard dragboard = startDragAndDrop(TransferMode.MOVE);
                ClipboardContent content = new ClipboardContent();
                content.putString(stack.item().id());
                dragboard.setContent(content);
                draggingStack = stack;
                draggingSource = this;
                draggingFromResult = output;
                event.consume();
            });

            setOnDragOver(event -> {
                if (!output && draggingStack != null) {
                    event.acceptTransferModes(TransferMode.MOVE, TransferMode.COPY);
                }
                event.consume();
            });

            setOnDragDropped(event -> {
                CraftStack incoming = draggingStack;
                boolean fromResult = draggingFromResult;
                ItemSlot source = draggingSource;
                boolean accepted = false;
                if (!output && incoming != null) {
                    handleDrop(this, incoming, fromResult, source);
                    accepted = true;
                }
                draggingStack = null;
                draggingSource = null;
                draggingFromResult = false;
                event.setDropCompleted(accepted);
                event.consume();
            });
        }
    }

    /// 物品格子的统一样式。
    ///
    /// @return 内联 CSS 样式
    private static String slotStyle() {
        return "-fx-background-color: #3a3a42; -fx-border-color: #55555f; -fx-border-width: 2;"
                + " -fx-background-radius: 3; -fx-border-radius: 3;";
    }

    /// 返回页面标题栏状态。
    @Override
    public ReadOnlyObjectProperty<State> stateProperty() {
        return state.getReadOnlyProperty();
    }
}
