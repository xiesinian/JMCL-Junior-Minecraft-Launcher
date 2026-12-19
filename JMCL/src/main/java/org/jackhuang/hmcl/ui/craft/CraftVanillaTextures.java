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

import javafx.scene.image.Image;
import org.jackhuang.hmcl.game.HMCLGameRepository;
import org.jackhuang.hmcl.setting.GameDirectoryManager;
import org.jetbrains.annotations.NotNullByDefault;
import org.jetbrains.annotations.Nullable;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;

import static org.jackhuang.hmcl.util.logging.Logger.LOG;

/// 从本机已安装的 Minecraft 客户端中读取原版物品贴图。
///
/// 贴图不会被复制进启动器，而是运行时直接从客户端 jar 的 `assets/minecraft/textures` 中读取，
/// 因此不会随启动器分发任何游戏资源。现代版本把贴图放在 `item/` 与 `block/` 目录，
/// 旧版本则放在 `items/` 与 `blocks/` 目录，两种布局都会尝试。
///
/// 找不到客户端或贴图不存在时返回 `null`，由调用方回退到程序绘制的像素图。
@NotNullByDefault
public final class CraftVanillaTextures {

    /// 贴图在客户端 jar 中的目录，按从新到旧的顺序尝试。
    private static final List<String> TEXTURE_DIRECTORIES = List.of("item", "block", "items", "blocks");

    /// 已读取的贴图缓存，`Optional.empty()` 表示确认不存在。
    private static final Map<String, Optional<Image>> CACHE = new HashMap<>();

    /// 打包进启动器的贴图字节，首次访问时从压缩包载入。
    private static @Nullable Map<String, byte[]> BUNDLED_TEXTURES;

    private CraftVanillaTextures() {
    }

    /// 读取指定物品的原版贴图。
    ///
    /// @param itemId 物品 id
    /// @return 原版贴图，读取不到时返回 `null`
    public static @Nullable Image load(String itemId) {
        return CACHE.computeIfAbsent(itemId,
                id -> Optional.ofNullable(readTexture(id))).orElse(null);
    }

    /// 返回物品对应的贴图文件名候选。
    ///
    /// 多数物品 id 与原版贴图名一致；羊毛、工作台、熔炉和 TNT 的贴图在游戏里被拆成了多张，
    /// 这里选出最有代表性的一张。
    ///
    /// @param itemId 物品 id
    /// @return 按优先级排列的文件名
    private static List<String> candidateNames(String itemId) {
        return switch (itemId) {
            case "wool" -> List.of("white_wool", "wool");
            case "crafting_table" -> List.of("crafting_table_front", "crafting_table");
            case "furnace" -> List.of("furnace_front", "furnace");
            case "tnt" -> List.of("tnt_side", "tnt");
            default -> List.of(itemId);
        };
    }

    /// 读取打包进启动器的原版贴图。
    ///
    /// 贴图打包在 `assets/craft/textures.zip` 中，由构建任务从本机客户端提取；没有打包时返回 `null`。
    ///
    /// @param name 贴图文件名，不含扩展名
    /// @return 贴图，不存在时返回 `null`
    private static @Nullable Image readBundledTexture(String name) {
        Map<String, byte[]> textures = bundledTextures();
        if (textures == null) {
            return null;
        }
        // 构建任务把贴图以 "item/diamond.png" 的形式存进压缩包，而候选名不带后缀，
        // 因此查找时优先补 .png，找不到再尝试裸名，兼容两种命名。
        for (String directory : TEXTURE_DIRECTORIES) {
            byte[] bytes = textures.get(directory + "/" + name + ".png");
            if (bytes == null) {
                bytes = textures.get(directory + "/" + name);
            }
            if (bytes != null) {
                return new Image(new ByteArrayInputStream(bytes), 0, 0, true, false);
            }
        }
        return null;
    }

    /// 读取并缓存打包进启动器的贴图压缩包。
    ///
    /// 压缩包内条目形如 `item/diamond.png`，首次访问时整体载入内存，之后按名称直接查找。
    ///
    /// @return 贴图字节表，没有打包时返回 `null`
    private static @Nullable Map<String, byte[]> bundledTextures() {
        Map<String, byte[]> cache = BUNDLED_TEXTURES;
        if (cache != null) {
            return cache;
        }
        try (InputStream input = CraftVanillaTextures.class.getResourceAsStream("/assets/craft/textures.zip")) {
            if (input == null) {
                return null;
            }
            cache = new HashMap<>();
            try (ZipInputStream zipInput = new ZipInputStream(input)) {
                ZipEntry entry;
                while ((entry = zipInput.getNextEntry()) != null) {
                    cache.put(entry.getName(), zipInput.readAllBytes());
                }
            }
            BUNDLED_TEXTURES = cache;
            return cache;
        } catch (IOException e) {
            LOG.warning("Failed to read bundled texture bundle", e);
            return null;
        }
    }

    /// 从客户端 jar 中读取贴图。
    ///
    /// @param itemId 物品 id
    /// @return 贴图，读取失败时返回 `null`
    private static @Nullable Image readTexture(String itemId) {
        for (String name : candidateNames(itemId)) {
            Image bundled = readBundledTexture(name);
            if (bundled != null) {
                return bundled;
            }
            byte[] bytes = VanillaItemCatalog.textureBytes(name);
            if (bytes != null) {
                return new Image(new ByteArrayInputStream(bytes), 0, 0, true, false);
            }
        }

        Path jar = clientJar();
        if (jar == null) {
            return null;
        }

        try (ZipFile zipFile = new ZipFile(jar.toFile())) {
            for (String name : candidateNames(itemId)) {
                for (String directory : TEXTURE_DIRECTORIES) {
                    ZipEntry entry = zipFile.getEntry(
                            "assets/minecraft/textures/" + directory + "/" + name + ".png");
                    if (entry == null) {
                        continue;
                    }
                    try (InputStream input = zipFile.getInputStream(entry)) {
                        return new Image(input, 0, 0, true, false);
                    }
                }
            }
        } catch (IOException e) {
            LOG.warning("Failed to read vanilla texture " + itemId, e);
        }
        return null;
    }

    /// 查找当前游戏目录中可用的客户端 jar。
    ///
    /// 优先使用当前选中的版本，其次扫描 `versions` 目录下的任意 jar。
    ///
    /// @return 客户端 jar 路径，找不到时返回 `null`
    static @Nullable Path clientJar() {
        HMCLGameRepository repository = GameDirectoryManager.getSelectedRepository();
        Path baseDirectory = repository.getGameDirectory().getPath().toPath();
        String selectedInstance = repository.getSelectedInstance();

        if (selectedInstance != null) {
            Path selectedJar = baseDirectory.resolve("versions")
                    .resolve(selectedInstance)
                    .resolve(selectedInstance + ".jar");
            if (Files.isRegularFile(selectedJar)) {
                return selectedJar;
            }
        }

        Path versionsDirectory = baseDirectory.resolve("versions");
        if (!Files.isDirectory(versionsDirectory)) {
            return null;
        }
        try (Stream<Path> stream = Files.walk(versionsDirectory, 3)) {
            return stream.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().endsWith(".jar"))
                    .findFirst()
                    .orElse(null);
        } catch (IOException e) {
            LOG.warning("Failed to scan versions directory for vanilla textures", e);
            return null;
        }
    }
}
