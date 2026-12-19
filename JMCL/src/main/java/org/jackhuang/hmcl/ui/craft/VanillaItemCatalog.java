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

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import org.jackhuang.hmcl.game.HMCLGameRepository;
import org.jackhuang.hmcl.setting.GameDirectoryManager;
import org.jetbrains.annotations.NotNullByDefault;
import org.jetbrains.annotations.Nullable;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import static org.jackhuang.hmcl.util.logging.Logger.LOG;

/// 从本机 Minecraft 客户端与资源目录中读取原版物品目录。
///
/// 物品 id 来自两个地方的贴图文件名：
///
/// - 客户端 jar 的 `assets/minecraft/textures/item|items`；
/// - 资源索引（`assets/indexes/*.json`）中的 `minecraft/textures/item|items` 条目。
///
/// 名称优先读取资源目录中的中文语言文件，其次读取 jar 内的英文语言文件；只有能在语言文件中
/// 找到名称的贴图才会被注册为物品，因此动画帧（如 `clock_29`）和叠加层贴图会被自动过滤。
///
/// 贴图字节按需从 jar 或 `assets/objects` 读取并缓存，避免重复 IO。
/// 找不到客户端时目录保持为空，原有手工注册的物品仍然可用。
@NotNullByDefault
public final class VanillaItemCatalog {

    /// 物品贴图目录名，按从新到旧的顺序。
    private static final List<String> ITEM_DIRECTORIES = List.of("item", "items");

    /// 方块贴图目录名，按从新到旧的顺序。
    private static final List<String> BLOCK_DIRECTORIES = List.of("block", "blocks");

    /// 全部贴图目录名，供贴图查找使用。
    private static final List<String> ALL_DIRECTORIES = List.of("item", "block", "items", "blocks");

    /// jar 中的贴图路径前缀。
    private static final String JAR_TEXTURE_PREFIX = "assets/minecraft/textures/";

    /// 资源索引中的贴图路径前缀。
    private static final String INDEX_TEXTURE_PREFIX = "minecraft/textures/";

    /// 单个贴图允许读取的最大字节数。
    private static final int MAX_TEXTURE_BYTES = 256 * 1024;

    /// 已读取的贴图字节，键为 `目录/文件名`。
    private static final Map<String, byte[]> TEXTURES = new HashMap<>();

    /// 资源索引中的对象哈希，键为 `目录/文件名`。
    private static final Map<String, String> OBJECT_HASHES = new HashMap<>();

    /// 资源对象目录，用于按哈希读取贴图。
    private static @Nullable Path objectsDirectory;

    /// 是否已经尝试过扫描。
    private static boolean loaded;

    private VanillaItemCatalog() {
    }

    /// 扫描客户端与资源目录并注册原版物品；同一进程内只执行一次。
    public static void ensureLoaded() {
        if (loaded) {
            return;
        }
        loaded = true;

        // 打包进启动器的物品清单可以脱离本机客户端独立使用
        readBundledManifest();

        Path baseDirectory = gameDirectory();
        Map<String, String> chineseNames = new HashMap<>();
        Map<String, String> englishNames = new HashMap<>();
        Set<String> itemIds = new LinkedHashSet<>();

        if (baseDirectory != null) {
            readAssetIndex(baseDirectory, itemIds, chineseNames, englishNames);
        }

        Path jar = CraftVanillaTextures.clientJar();
        if (jar != null) {
            readClientJar(jar, itemIds, englishNames);
        }

        registerItems(itemIds, chineseNames, englishNames);
    }

    /// 读取打包进启动器的物品清单。
    ///
    /// 清单由构建任务从本机客户端生成，每行为 `id<TAB>英文名<TAB>中文名`；
    /// 没有打包时直接跳过，后续仍会尝试扫描本机客户端。
    private static void readBundledManifest() {
        try (InputStream input = VanillaItemCatalog.class.getResourceAsStream("/assets/craft/items.tsv")) {
            if (input == null) {
                return;
            }
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(input, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    String[] parts = line.split("\t", -1);
                    if (parts.length < 3 || parts[0].isEmpty()) {
                        continue;
                    }
                    CraftItems.registerVanilla(parts[0], parts[2], parts[1]);
                }
            }
        } catch (IOException e) {
            LOG.warning("Failed to read bundled item manifest", e);
        }
    }

    /// 返回当前选中的游戏目录。
    ///
    /// @return 游戏目录，无法获取时返回 `null`
    private static @Nullable Path gameDirectory() {
        HMCLGameRepository repository = GameDirectoryManager.getSelectedRepository();
        return repository.getGameDirectory().getPath().toPath();
    }

    /// 读取客户端 jar 中的贴图与英文名称。
    ///
    /// @param jar 客户端 jar
    /// @param itemIds 收集到的物品 id
    /// @param englishNames 英文名称表
    private static void readClientJar(Path jar, Set<String> itemIds, Map<String, String> englishNames) {
        try (ZipFile zipFile = new ZipFile(jar.toFile())) {
            Enumeration<? extends ZipEntry> entries = zipFile.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                String path = entry.getName();
                if (path.equals("assets/minecraft/lang/en_us.json")) {
                    try (Reader reader = new InputStreamReader(zipFile.getInputStream(entry),
                            StandardCharsets.UTF_8)) {
                        parseJsonNames(reader, englishNames);
                    } catch (IOException | JsonParseException e) {
                        LOG.warning("Failed to read embedded language file", e);
                    }
                } else if (path.startsWith(JAR_TEXTURE_PREFIX) && path.endsWith(".png")) {
                    String relative = path.substring(JAR_TEXTURE_PREFIX.length(), path.length() - 4);
                    String directory = directoryOf(relative);
                    String name = nameOfPath(relative);
                    if (!ALL_DIRECTORIES.contains(directory) || name == null) {
                        continue;
                    }
                    byte[] bytes = readEntry(zipFile, entry);
                    if (bytes != null) {
                        TEXTURES.put(directory + "/" + name, bytes);
                    }
                    if (ITEM_DIRECTORIES.contains(directory) || BLOCK_DIRECTORIES.contains(directory)) {
                        itemIds.add(name);
                    }
                }
            }
        } catch (IOException e) {
            LOG.warning("Failed to scan vanilla item catalog", e);
        }
    }

    /// 读取资源索引中的贴图哈希与语言文件。
    ///
    /// @param baseDirectory 游戏目录
    /// @param itemIds 收集到的物品 id
    /// @param chineseNames 中文名称表
    /// @param englishNames 英文名称表
    private static void readAssetIndex(Path baseDirectory, Set<String> itemIds,
                                       Map<String, String> chineseNames, Map<String, String> englishNames) {
        Path indexesDirectory = baseDirectory.resolve("assets").resolve("indexes");
        Path indexFile = newestIndex(indexesDirectory);
        if (indexFile == null) {
            return;
        }
        objectsDirectory = baseDirectory.resolve("assets").resolve("objects");

        try (Reader reader = Files.newBufferedReader(indexFile, StandardCharsets.UTF_8)) {
            JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
            JsonObject objects = root.getAsJsonObject("objects");
            if (objects == null) {
                return;
            }

            for (Map.Entry<String, JsonElement> entry : objects.entrySet()) {
                String path = entry.getKey();
                String hash = entry.getValue().getAsJsonObject().get("hash").getAsString();

                if (path.startsWith(INDEX_TEXTURE_PREFIX) && path.endsWith(".png")) {
                    String relative = path.substring(INDEX_TEXTURE_PREFIX.length(), path.length() - 4);
                    String directory = directoryOf(relative);
                    String name = nameOfPath(relative);
                    if (ALL_DIRECTORIES.contains(directory) && name != null) {
                        OBJECT_HASHES.put(directory + "/" + name, hash);
                        if (ITEM_DIRECTORIES.contains(directory) || BLOCK_DIRECTORIES.contains(directory)) {
                            itemIds.add(name);
                        }
                    }
                } else if (path.startsWith("minecraft/lang/")) {
                    readLanguageObject(path, hash, chineseNames, englishNames);
                }
            }
        } catch (IOException | JsonParseException e) {
            LOG.warning("Failed to read asset index " + indexFile, e);
        }
    }

    /// 从资源对象中读取语言文件。
    ///
    /// @param path 资源路径
    /// @param hash 对象哈希
    /// @param chineseNames 中文名称表
    /// @param englishNames 英文名称表
    private static void readLanguageObject(String path, String hash, Map<String, String> chineseNames,
                                           Map<String, String> englishNames) {
        boolean chinese = path.contains("zh_");
        boolean english = path.contains("en_");
        if (!chinese && !english) {
            return;
        }
        byte[] bytes = readObjectBytes(hash);
        if (bytes == null) {
            return;
        }
        Map<String, String> target = chinese ? chineseNames : englishNames;
        String content = new String(bytes, StandardCharsets.UTF_8);
        if (path.endsWith(".json")) {
            try {
                parseJsonNames(content, target);
            } catch (JsonParseException e) {
                LOG.warning("Failed to parse language file " + path, e);
            }
        } else if (path.endsWith(".lang")) {
            parseLegacyNames(content, target);
        }
    }

    /// 注册所有能在语言文件中找到名称的物品。
    ///
    /// @param itemIds 候选物品 id
    /// @param chineseNames 中文名称表
    /// @param englishNames 英文名称表
    private static void registerItems(Set<String> itemIds, Map<String, String> chineseNames,
                                      Map<String, String> englishNames) {
        boolean hasNames = !chineseNames.isEmpty() || !englishNames.isEmpty();
        Set<String> accepted = new LinkedHashSet<>();
        for (String id : itemIds) {
            if (id.contains("overlay")) {
                continue;
            }
            if (hasNames && !chineseNames.containsKey(id) && !englishNames.containsKey(id)) {
                continue;
            }
            accepted.add(id);
        }

        // 去掉仍在候选列表中的动画帧，例如 clock_00、compass_12
        Set<String> frames = new HashSet<>();
        for (String id : accepted) {
            int underscore = id.lastIndexOf('_');
            if (underscore <= 0) {
                continue;
            }
            String suffix = id.substring(underscore + 1);
            if (!suffix.isEmpty() && suffix.chars().allMatch(Character::isDigit)
                    && accepted.contains(id.substring(0, underscore))) {
                frames.add(id);
            }
        }
        accepted.removeAll(frames);

        for (String id : accepted) {
            String english = englishNames.getOrDefault(id, humanize(id));
            String chinese = chineseNames.getOrDefault(id, english);
            CraftItems.registerVanilla(id, chinese, english);
        }
    }

    /// 读取贴图字节，先查 jar 缓存，再按资源索引从对象目录读取。
    ///
    /// @param name 贴图文件名，不含扩展名
    /// @return 贴图字节，不存在时返回 `null`
    public static byte @Nullable [] textureBytes(String name) {
        for (String directory : ALL_DIRECTORIES) {
            String key = directory + "/" + name;
            byte[] bytes = TEXTURES.get(key);
            if (bytes != null) {
                return bytes;
            }
            String hash = OBJECT_HASHES.get(key);
            if (hash == null) {
                continue;
            }
            byte[] objectBytes = readObjectBytes(hash);
            if (objectBytes != null) {
                TEXTURES.put(key, objectBytes);
                return objectBytes;
            }
        }
        return null;
    }

    /// 按哈希读取资源对象。
    ///
    /// @param hash 对象哈希
    /// @return 对象字节，读取失败时返回 `null`
    private static byte @Nullable [] readObjectBytes(String hash) {
        Path directory = objectsDirectory;
        if (directory == null || hash.length() < 2) {
            return null;
        }
        Path file = directory.resolve(hash.substring(0, 2)).resolve(hash);
        if (!Files.isRegularFile(file)) {
            return null;
        }
        try {
            return Files.readAllBytes(file);
        } catch (IOException e) {
            return null;
        }
    }

    /// 查找最新的资源索引文件。
    ///
    /// @param indexesDirectory 索引目录
    /// @return 最新索引文件，不存在时返回 `null`
    private static @Nullable Path newestIndex(Path indexesDirectory) {
        if (!Files.isDirectory(indexesDirectory)) {
            return null;
        }
        try (Stream<Path> stream = Files.list(indexesDirectory)) {
            return stream.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().endsWith(".json"))
                    .max(Comparator.comparingLong((Path path) -> path.toFile().lastModified()))
                    .orElse(null);
        } catch (IOException e) {
            return null;
        }
    }

    /// 解析现代 JSON 语言文件中的物品名称。
    ///
    /// @param reader JSON 读取器
    /// @param names 名称表
    private static void parseJsonNames(Reader reader, Map<String, String> names) {
        JsonObject object = JsonParser.parseReader(reader).getAsJsonObject();
        for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
            putItemName(entry.getKey(), entry.getValue(), names);
        }
    }

    /// 解析现代 JSON 语言文本中的物品名称。
    ///
    /// @param content JSON 文本
    /// @param names 名称表
    private static void parseJsonNames(String content, Map<String, String> names) {
        JsonObject object = JsonParser.parseString(content).getAsJsonObject();
        for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
            putItemName(entry.getKey(), entry.getValue(), names);
        }
    }

    /// 把一条语言条目写入名称表，同时接受物品与方块两种键名。
    ///
    /// @param key 语言键
    /// @param value 语言值
    /// @param names 名称表
    private static void putItemName(String key, JsonElement value, Map<String, String> names) {
        String prefix;
        if (key.startsWith("item.minecraft.")) {
            prefix = "item.minecraft.";
        } else if (key.startsWith("block.minecraft.")) {
            prefix = "block.minecraft.";
        } else {
            return;
        }
        try {
            names.put(key.substring(prefix.length()), value.getAsString());
        } catch (UnsupportedOperationException ignored) {
            // 复合结构不是普通名称
        }
    }

    /// 解析旧版 `.lang` 文件中的物品名称。
    ///
    /// @param content 文件文本
    /// @param names 名称表
    private static void parseLegacyNames(String content, Map<String, String> names) {
        for (String line : content.split("\n")) {
            int equals = line.indexOf('=');
            if (equals <= 0) {
                continue;
            }
            String key = line.substring(0, equals).trim();
            String prefix;
            if (key.startsWith("item.") && key.endsWith(".name")) {
                prefix = "item.";
            } else if (key.startsWith("tile.") && key.endsWith(".name")) {
                prefix = "tile.";
            } else {
                continue;
            }
            names.put(key.substring(prefix.length(), key.length() - ".name".length()),
                    line.substring(equals + 1));
        }
    }

    /// 读取一个 zip 条目。
    ///
    /// @param zipFile 压缩包
    /// @param entry 条目
    /// @return 条目字节，读取失败或文件过大时返回 `null`
    private static byte @Nullable [] readEntry(ZipFile zipFile, ZipEntry entry) {
        if (entry.getSize() > MAX_TEXTURE_BYTES) {
            return null;
        }
        try (var input = zipFile.getInputStream(entry)) {
            return input.readAllBytes();
        } catch (IOException e) {
            return null;
        }
    }

    /// 返回相对路径中的目录名。
    ///
    /// @param relative 相对路径
    /// @return 目录名，没有目录时返回空字符串
    private static String directoryOf(String relative) {
        int slash = relative.indexOf('/');
        return slash < 0 ? "" : relative.substring(0, slash);
    }

    /// 返回相对路径中的文件名。
    ///
    /// @param relative 相对路径
    /// @return 文件名，嵌套层级过深时返回 `null`
    private static @Nullable String nameOfPath(String relative) {
        int slash = relative.indexOf('/');
        if (slash < 0) {
            return null;
        }
        String name = relative.substring(slash + 1);
        return name.indexOf('/') >= 0 ? null : name;
    }

    /// 把 `diamond_sword` 这样的 id 转换成可读名称。
    ///
    /// @param id 物品 id
    /// @return 形如 `Diamond Sword` 的名称
    private static String humanize(String id) {
        StringBuilder builder = new StringBuilder();
        for (String part : id.split("_")) {
            if (part.isEmpty()) {
                continue;
            }
            if (builder.length() > 0) {
                builder.append(' ');
            }
            builder.append(part.substring(0, 1).toUpperCase(Locale.ROOT)).append(part.substring(1));
        }
        return builder.toString();
    }
}
