/*
 * Hello Minecraft! Launcher
 * Copyright (C) 2021  huangyuhui <huanghongxun2008@126.com> and contributors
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
package org.jackhuang.hmcl.ui.main;

import com.jfoenix.controls.JFXButton;
import com.jfoenix.controls.JFXPopup;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.image.ImageView;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import org.jackhuang.hmcl.Metadata;
import org.jackhuang.hmcl.event.EventBus;
import org.jackhuang.hmcl.event.RefreshedVersionsEvent;
import org.jackhuang.hmcl.game.HMCLGameRepository;
import org.jackhuang.hmcl.game.ModpackHelper;
import org.jackhuang.hmcl.game.Version;
import org.jackhuang.hmcl.setting.Accounts;
import org.jackhuang.hmcl.setting.GameDirectory;
import org.jackhuang.hmcl.setting.GameDirectoryManager;
import org.jackhuang.hmcl.task.Schedulers;
import org.jackhuang.hmcl.task.Task;
import org.jackhuang.hmcl.terracotta.TerracottaMetadata;
import org.jackhuang.hmcl.ui.Controllers;
import org.jackhuang.hmcl.ui.EasterEggs;
import org.jackhuang.hmcl.ui.FXUtils;
import org.jackhuang.hmcl.ui.SVG;
import org.jackhuang.hmcl.ui.account.AccountAdvancedListItem;
import org.jackhuang.hmcl.ui.account.AccountListPopupMenu;
import org.jackhuang.hmcl.ui.animation.AnimationUtils;
import org.jackhuang.hmcl.ui.construct.AdvancedListBox;
import org.jackhuang.hmcl.ui.construct.AdvancedListItem;
import org.jackhuang.hmcl.ui.construct.MessageDialogPane;
import org.jackhuang.hmcl.ui.decorator.DecoratorAnimatedPage;
import org.jackhuang.hmcl.ui.decorator.DecoratorPage;
import org.jackhuang.hmcl.ui.download.ModpackInstallWizardProvider;
import org.jackhuang.hmcl.ui.games.MinesweeperGame;
import org.jackhuang.hmcl.ui.games.TetrisGame;
import org.jackhuang.hmcl.ui.nbt.NBTEditorPage;
import org.jackhuang.hmcl.ui.nbt.NBTFileType;
import org.jackhuang.hmcl.ui.versions.GameAdvancedListItem;
import org.jackhuang.hmcl.ui.versions.GameListPopupMenu;
import org.jackhuang.hmcl.ui.versions.Versions;
import org.jackhuang.hmcl.upgrade.UpdateChecker;
import org.jackhuang.hmcl.util.Lang;
import org.jackhuang.hmcl.util.StringUtils;
import org.jackhuang.hmcl.util.TaskCancellationAction;
import org.jackhuang.hmcl.util.io.CompressingUtils;
import org.jackhuang.hmcl.util.io.FileUtils;
import org.jackhuang.hmcl.util.platform.*;
import org.jackhuang.hmcl.util.versioning.VersionNumber;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

import static org.jackhuang.hmcl.setting.SettingsManager.settings;
import static org.jackhuang.hmcl.ui.FXUtils.runInFX;
import static org.jackhuang.hmcl.util.i18n.I18n.i18n;
import static org.jackhuang.hmcl.util.logging.Logger.LOG;

public class RootPage extends DecoratorAnimatedPage implements DecoratorPage {
    private MainPage mainPage = null;

    public RootPage() {
        EventBus.EVENT_BUS.channel(RefreshedVersionsEvent.class)
                .register(event -> onRefreshedVersions((HMCLGameRepository) event.getSource()));

        HMCLGameRepository repository = GameDirectoryManager.getSelectedRepository();
        if (repository.isLoaded())
            onRefreshedVersions(GameDirectoryManager.getSelectedRepository());

        getStyleClass().remove("gray-background");
        var leftSideBar = getLeft();
        if (leftSideBar != null) {
            leftSideBar.getStyleClass().add("gray-background");
        }
    }

    @Override
    public ReadOnlyObjectProperty<State> stateProperty() {
        return getMainPage().stateProperty();
    }

    @Override
    protected Skin createDefaultSkin() {
        return new Skin(this);
    }

    public MainPage getMainPage() {
        if (mainPage == null) {
            MainPage mainPage = new MainPage();
            FXUtils.applyDragListener(mainPage,
                    file -> ModpackHelper.isFileModpackByExtension(file) || NBTFileType.isNBTFileByExtension(file) || "json".equalsIgnoreCase(FileUtils.getExtension(file)),
                    modpacks -> {
                        Path file = modpacks.get(0);
                        if (ModpackHelper.isFileModpackByExtension(file)) {
                            Controllers.getDecorator().startWizard(
                                    new ModpackInstallWizardProvider(GameDirectoryManager.getSelectedRepository(), file),
                                    i18n("install.modpack"));
                        } else if (NBTFileType.isNBTFileByExtension(file)) {
                            try {
                                Controllers.navigate(new NBTEditorPage(file));
                            } catch (Throwable e) {
                                LOG.warning("Fail to open nbt file", e);
                                Controllers.dialog(i18n("nbt.open.failed") + "\n\n" + StringUtils.getStackTrace(e),
                                        i18n("message.error"), MessageDialogPane.MessageType.ERROR);
                            }
                        } else if ("json".equalsIgnoreCase(FileUtils.getExtension(file))) {
                            Versions.installFromJson(GameDirectoryManager.getSelectedRepository(), file);
                        }
                    });

            FXUtils.onChangeAndOperate(GameDirectoryManager.selectedInstanceProperty(), mainPage::setCurrentGame);
            mainPage.latestVersionProperty().bind(UpdateChecker.latestVersionProperty());

            GameDirectoryManager.registerVersionsListener(repository -> {
                GameDirectory gameDirectory = repository.getGameDirectory();
                List<Version> children = repository.getVersions().parallelStream()
                        .filter(version -> !version.isHidden())
                        .sorted(Comparator
                                .comparing((Version version) -> Lang.requireNonNullElse(version.getReleaseTime(), Instant.EPOCH))
                                .thenComparing(version -> VersionNumber.asVersion(repository.getGameVersion(version).orElse(version.getId()))))
                        .collect(Collectors.toList());
                runInFX(() -> {
                    if (gameDirectory == GameDirectoryManager.getSelectedGameDirectory())
                        mainPage.initVersions(repository, children);
                });
            });
            this.mainPage = mainPage;
        }
        return mainPage;
    }

    private static class Skin extends DecoratorAnimatedPageSkin<RootPage> {

        /// 收起状态下导航栏的宽度，只露出图标。
        private static final double COLLAPSED_WIDTH = 56;

        /// 展开状态下导航栏的宽度。
        private static final double EXPANDED_WIDTH = 200;

        /// 承载导航内容的抽屉容器。
        private final VBox drawer = new VBox();

        /// 收起状态显示的小游戏图标栏。
        private final VBox collapsedRail = new VBox(8);

        /// 展开状态显示的完整导航栏。
        private final VBox expandedPane = new VBox();

        /// 抽屉是否处于展开状态。
        private boolean drawerExpanded;

        protected Skin(RootPage control) {
            super(control);

            // first item in left sidebar
            AccountAdvancedListItem accountListItem = new AccountAdvancedListItem();
            accountListItem.setOnAction(e -> Controllers.navigate(Controllers.getAccountListPage()));
            FXUtils.onSecondaryButtonClicked(accountListItem, () -> AccountListPopupMenu.show(accountListItem, JFXPopup.PopupVPosition.TOP, JFXPopup.PopupHPosition.LEFT, accountListItem.getWidth(), 0));
            accountListItem.accountProperty().bind(Accounts.selectedAccountProperty());

            // second item in left sidebar
            GameAdvancedListItem gameListItem = new GameAdvancedListItem();
            gameListItem.setOnAction(e -> {
                String version = GameDirectoryManager.getSelectedRepository().getSelectedInstance();
                if (version == null) {
                    Controllers.navigate(Controllers.getGameListPage());
                } else {
                    Versions.modifyGameSettings(GameDirectoryManager.getSelectedRepository(), version);
                }
            });
            FXUtils.onScroll(gameListItem, getSkinnable().getMainPage().getVersions(), list -> {
                String currentId = getSkinnable().getMainPage().getCurrentGame();
                return Lang.indexWhere(list, instance -> instance.getId().equals(currentId));
            }, it -> getSkinnable().getMainPage().getRepository().setSelectedInstance(it.getId()));
            if (AnimationUtils.isAnimationEnabled()) {
                FXUtils.prepareOnMouseEnter(gameListItem, Controllers::prepareVersionPage);
            }
            FXUtils.onSecondaryButtonClicked(gameListItem, () -> showGameListPopupMenu(gameListItem));

            // third item in left sidebar
            AdvancedListItem gameItem = new AdvancedListItem();
            gameItem.setLeftIcon(SVG.FORMAT_LIST_BULLETED);
            gameItem.setTitle(i18n("version.manage"));
            gameItem.setOnAction(e -> Controllers.navigate(Controllers.getGameListPage()));
            FXUtils.onSecondaryButtonClicked(gameItem, () -> showGameListPopupMenu(gameItem));

            // forth item in left sidebar
            AdvancedListItem downloadItem = new AdvancedListItem();
            downloadItem.setLeftIcon(SVG.DOWNLOAD);
            downloadItem.setTitle(i18n("download"));
            downloadItem.setOnAction(e -> {
                Controllers.getDownloadPage().showGameDownloads();
                Controllers.navigate(Controllers.getDownloadPage());
            });
            if (AnimationUtils.isAnimationEnabled()) {
                FXUtils.prepareOnMouseEnter(downloadItem, Controllers::prepareDownloadPage);
            }

            // fifth item in left sidebar
            AdvancedListItem launcherSettingsItem = new AdvancedListItem();
            launcherSettingsItem.setLeftIcon(SVG.SETTINGS);
            launcherSettingsItem.setTitle(i18n("settings"));
            launcherSettingsItem.setOnAction(e -> {
                Controllers.getSettingsPage().showGameSettings(GameDirectoryManager.getSelectedRepository());
                Controllers.navigate(Controllers.getSettingsPage());
            });
            if (AnimationUtils.isAnimationEnabled()) {
                FXUtils.prepareOnMouseEnter(launcherSettingsItem, Controllers::prepareSettingsPage);
            }

            // sixth item in left sidebar
            AdvancedListItem terracottaItem = new AdvancedListItem();
            terracottaItem.setLeftIcon(SVG.GRAPH2);
            terracottaItem.setTitle(i18n("terracotta"));
            terracottaItem.setOnAction(e -> {
                if (TerracottaMetadata.PROVIDER != null) {
                    Controllers.navigate(Controllers.getTerracottaPage());
                } else {
                    String message;
                    if (Architecture.SYSTEM_ARCH.getBits() == Bits.BIT_32)
                        message = i18n("terracotta.unsupported.arch.32bit");
                    else if (OperatingSystem.CURRENT_OS == OperatingSystem.WINDOWS
                            && !OperatingSystem.SYSTEM_VERSION.isAtLeast(OSVersion.WINDOWS_10))
                        message = i18n("terracotta.unsupported.os.windows.old");
                    else if (Platform.SYSTEM_PLATFORM.equals(OperatingSystem.LINUX, Architecture.LOONGARCH64_OW))
                        message = i18n("terracotta.unsupported.arch.loongarch64_ow");
                    else
                        message = i18n("terracotta.unsupported");

                    Controllers.dialog(message, null, MessageDialogPane.MessageType.WARNING);
                }
            });

            // AI assistant entry in the left sidebar
            AdvancedListItem aiAssistantItem = new AdvancedListItem();
            aiAssistantItem.setLeftIcon(SVG.AI_SPARK);
            aiAssistantItem.setTitle(i18n("ai.title"));
            aiAssistantItem.setOnAction(e -> Controllers.navigate(Controllers.getAiAssistantPage()));

            // simulated crafting table entry in the left sidebar
            AdvancedListItem craftItem = new AdvancedListItem();
            craftItem.setLeftIcon(SVG.PACKAGE2);
            craftItem.setTitle(i18n("craft.title"));
            craftItem.setOnAction(e -> Controllers.navigate(Controllers.getCraftPage()));

            // built-in mini games entry in the left sidebar
            AdvancedListItem gamesItem = new AdvancedListItem();
            gamesItem.setLeftIcon(SVG.GAMEPAD);
            gamesItem.setTitle(i18n("games.title"));
            gamesItem.setOnAction(e -> Controllers.navigate(Controllers.getGamesPage()));

            // unified multiplayer lobby entry in the left sidebar
            AdvancedListItem multiplayerItem = new AdvancedListItem();
            multiplayerItem.setLeftIcon(SVG.HOST);
            multiplayerItem.setTitle(i18n("lobby.title"));
            multiplayerItem.setOnAction(e -> Controllers.navigate(Controllers.getMultiplayerLobbyPage()));

            // command line entry in the left sidebar, right below the AI assistant
            AdvancedListItem commandLineItem = new AdvancedListItem();
            commandLineItem.setLeftIcon(SVG.SCRIPT);
            commandLineItem.setTitle(i18n("settings.launcher.command_line"));
            commandLineItem.setOnAction(e -> CommandLineConsole.show());

            // feedback entry, shared by the left sidebar and the PCL style top bar
            AdvancedListItem feedbackItem = new AdvancedListItem();
            feedbackItem.getStyleClass().add("navigation-drawer-item");
            feedbackItem.setLeftIcon(SVG.CHAT);
            feedbackItem.setTitle(i18n("contact.chat"));
            feedbackItem.setOnAction(e -> {
                Controllers.getSettingsPage().showFeedback();
                Controllers.navigate(Controllers.getSettingsPage());
            });

            List<AdvancedListItem> navigationItems = List.of(
                    accountListItem, gameListItem, gameItem, downloadItem, craftItem, gamesItem, multiplayerItem, aiAssistantItem,
                    commandLineItem, launcherSettingsItem, terracottaItem, feedbackItem);

            if (settings().pclStyleModeProperty().get()) {
                // the PCL style layout puts the navigation bar at the top of the page
                HBox topBar = new HBox();
                topBar.getStyleClass().add("gray-background");
                topBar.setPadding(new Insets(6, 12, 6, 12));
                topBar.setSpacing(2);
                topBar.setAlignment(Pos.CENTER_LEFT);
                for (AdvancedListItem item : navigationItems) {
                    item.setPrefSize(80, 32);
                    item.setMinWidth(Region.USE_PREF_SIZE);
                }
                topBar.getChildren().setAll(navigationItems);

                setTop(topBar);
                setCenter(getSkinnable().getMainPage());
            } else {
                // the left sidebar
                AdvancedListBox sideBar = new AdvancedListBox()
                        .startCategory(i18n("account").toUpperCase(Locale.ROOT))
                        .add(accountListItem)
                        .startCategory(i18n("version").toUpperCase(Locale.ROOT))
                        .add(gameListItem)
                        .add(gameItem)
                        .add(downloadItem)
                        .add(craftItem)
                        .add(gamesItem)
                        .add(multiplayerItem)
                        .add(aiAssistantItem)
                        .add(commandLineItem)
                        .startCategory(i18n("settings.launcher.general").toUpperCase(Locale.ROOT))
                        .add(launcherSettingsItem)
                        .add(terracottaItem)
                        .add(feedbackItem);

                // the collapsible drawer: the collapsed rail shows the hidden mini games, and pulling it to
                // the right (or pressing the JMCL icon) reveals the complete navigation sidebar.
                collapsedRail.setPadding(new Insets(10, 6, 10, 6));
                collapsedRail.setAlignment(Pos.TOP_CENTER);
                collapsedRail.getStyleClass().add("gray-background");
                Region railSpacer = new Region();
                VBox.setVgrow(railSpacer, Priority.ALWAYS);

                JFXButton expandButton = new JFXButton();
                expandButton.setGraphic(SVG.ARROW_FORWARD.createIcon(18));
                expandButton.setStyle("-fx-background-color: transparent;");
                expandButton.setOnAction(event -> setDrawerExpanded(true));
                FXUtils.installFastTooltip(expandButton, i18n("navigation.expand"));

                collapsedRail.getChildren().setAll(
                        createLogoButton(),
                        createRailButton(SVG.FORT, i18n("games.minesweeper"), MinesweeperGame::show),
                        createRailButton(SVG.SCHEMA, i18n("games.tetris"), TetrisGame::show),
                        createRailButton(SVG.GAMEPAD, i18n("games.snake"), EasterEggs::showSnakeGame),
                        createRailButton(SVG.HOST, i18n("lobby.title"),
                                () -> Controllers.navigate(Controllers.getMultiplayerLobbyPage())),
                        railSpacer,
                        expandButton);

                expandedPane.getChildren().setAll(createDrawerHeader(), sideBar);

                drawer.setMinWidth(Region.USE_PREF_SIZE);
                drawer.setMaxWidth(Region.USE_PREF_SIZE);
                drawer.setPrefWidth(COLLAPSED_WIDTH);
                drawer.getChildren().setAll(collapsedRail);
                installDrawerGesture(drawer);

                setLeft(drawer);
                VBox leftBox = getSkinnable().getLeft();
                // the shared page skin pins the sidebar to 200px; the drawer needs to animate its own width
                leftBox.setPrefWidth(Region.USE_COMPUTED_SIZE);
                leftBox.setMinWidth(Region.USE_PREF_SIZE);
                leftBox.setMaxWidth(Region.USE_PREF_SIZE);

                setCenter(getSkinnable().getMainPage());
            }
        }

        /// 创建收起状态下顶部的 JMCL 图标按钮，点击即可展开或收起导航。
        ///
        /// @return 图标按钮
        private JFXButton createLogoButton() {
            ImageView icon = new ImageView(FXUtils.newBuiltinImage("/assets/img/icon.png"));
            icon.setFitWidth(30);
            icon.setFitHeight(30);
            icon.setPreserveRatio(true);

            JFXButton button = new JFXButton();
            button.setGraphic(icon);
            button.setStyle("-fx-background-color: transparent;");
            button.setOnAction(event -> setDrawerExpanded(!drawerExpanded));
            FXUtils.installFastTooltip(button, i18n("navigation.toggle"));
            return button;
        }

        /// 创建收起状态下的一个快捷图标按钮。
        ///
        /// @param icon 图标
        /// @param tooltip 提示文字
        /// @param action 点击后执行的动作
        /// @return 图标按钮
        private JFXButton createRailButton(SVG icon, String tooltip, Runnable action) {
            JFXButton button = new JFXButton();
            button.setGraphic(icon.createIcon(22));
            button.setPrefSize(40, 40);
            button.setMinSize(40, 40);
            button.setStyle("-fx-background-color: transparent;");
            button.setOnAction(event -> action.run());
            FXUtils.installFastTooltip(button, tooltip);
            return button;
        }

        /// 创建展开状态下的抽屉标题栏。
        ///
        /// @return 标题栏
        private HBox createDrawerHeader() {
            HBox header = new HBox(8);
            header.setAlignment(Pos.CENTER_LEFT);
            header.setPadding(new Insets(10, 8, 4, 10));

            Label title = new Label(Metadata.FULL_TITLE);
            title.getStyleClass().add("jfx-decorator-title");
            HBox.setHgrow(title, Priority.ALWAYS);

            JFXButton collapseButton = new JFXButton();
            collapseButton.setGraphic(SVG.ARROW_BACK.createIcon(18));
            collapseButton.setStyle("-fx-background-color: transparent;");
            collapseButton.setOnAction(event -> setDrawerExpanded(false));
            FXUtils.installFastTooltip(collapseButton, i18n("navigation.collapse"));

            header.getChildren().setAll(createLogoButton(), title, collapseButton);
            return header;
        }

        /// 安装抽屉的拖拽手势：向右拉展开，向左拉收起。
        ///
        /// @param container 抽屉容器
        private void installDrawerGesture(VBox container) {
            double[] pressX = {0};
            container.addEventFilter(MouseEvent.MOUSE_PRESSED, event -> pressX[0] = event.getScreenX());
            container.addEventFilter(MouseEvent.MOUSE_DRAGGED, event -> {
                double delta = event.getScreenX() - pressX[0];
                if (!drawerExpanded && delta > 40) {
                    setDrawerExpanded(true);
                } else if (drawerExpanded && delta < -40) {
                    setDrawerExpanded(false);
                }
            });
        }

        /// 展开或收起导航抽屉，并播放宽度动画。
        ///
        /// @param value 是否展开
        private void setDrawerExpanded(boolean value) {
            if (drawerExpanded == value) {
                return;
            }
            drawerExpanded = value;
            drawer.getChildren().setAll(value ? expandedPane : collapsedRail);

            Timeline timeline = new Timeline(new KeyFrame(Duration.millis(160),
                    new KeyValue(drawer.prefWidthProperty(),
                            value ? EXPANDED_WIDTH : COLLAPSED_WIDTH, Interpolator.EASE_BOTH)));
            timeline.play();
        }

        public void showGameListPopupMenu(Region gameListItem) {
            GameListPopupMenu.show(gameListItem,
                    JFXPopup.PopupVPosition.TOP,
                    JFXPopup.PopupHPosition.LEFT,
                    gameListItem.getWidth(),
                    0,
                    getSkinnable().getMainPage().getRepository(),
                    getSkinnable().getMainPage().getVersions());
        }
    }

    private boolean checkedModpack = false;

    private void onRefreshedVersions(HMCLGameRepository repository) {
        runInFX(() -> {
            if (!checkedModpack) {
                checkedModpack = true;

                if (repository.getVersionCount() == 0) {
                    Path zipModpack = Metadata.CURRENT_DIRECTORY.resolve("modpack.zip");
                    Path mrpackModpack = Metadata.CURRENT_DIRECTORY.resolve("modpack.mrpack");

                    Path modpackFile;
                    if (Files.exists(zipModpack)) {
                        modpackFile = zipModpack;
                    } else if (Files.exists(mrpackModpack)) {
                        modpackFile = mrpackModpack;
                    } else {
                        modpackFile = null;
                    }

                    if (modpackFile != null) {
                        Task.supplyAsync(() -> CompressingUtils.findSuitableEncoding(modpackFile))
                                .thenApplyAsync(encoding -> ModpackHelper.readModpackManifest(modpackFile, encoding))
                                .thenApplyAsync(modpack -> ModpackHelper
                                        .getInstallTask(repository, modpackFile, modpack.getName(), modpack, null)
                                        .executor())
                                .thenAcceptAsync(Schedulers.javafx(), executor -> {
                                    Controllers.taskDialog(executor, i18n("modpack.installing"), TaskCancellationAction.NO_CANCEL);
                                    executor.start();
                                }).start();
                    }
                }
            }
        });
    }
}
