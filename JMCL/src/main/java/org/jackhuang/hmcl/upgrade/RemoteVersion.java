/*
 * Hello Minecraft! Launcher
 * Copyright (C) 2020  huangyuhui <huanghongxun2008@126.com> and contributors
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
package org.jackhuang.hmcl.upgrade;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import org.jackhuang.hmcl.Metadata;
import org.jackhuang.hmcl.task.FileDownloadTask.IntegrityCheck;
import org.jackhuang.hmcl.util.gson.JsonUtils;
import org.jackhuang.hmcl.util.io.NetworkUtils;
import org.jackhuang.hmcl.util.versioning.VersionNumber;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.util.Optional;

public record RemoteVersion(UpdateChannel channel, String version, String url, Type type, IntegrityCheck integrityCheck,
                            boolean preview, boolean force) {

    public static RemoteVersion fetch(UpdateChannel channel, boolean preview, String url) throws IOException {
        try {
            JsonObject response = JsonUtils.fromNonNullJson(NetworkUtils.doGet(url), JsonObject.class);
            String version = Optional.ofNullable(response.get("version")).map(JsonElement::getAsString).orElseThrow(() -> new IOException("version is missing"));
            String jarUrl = Optional.ofNullable(response.get("jar")).map(JsonElement::getAsString).orElse(null);
            String jarHash = Optional.ofNullable(response.get("jarsha1")).map(JsonElement::getAsString).orElse(null);
            boolean force = Optional.ofNullable(response.get("force")).map(JsonElement::getAsBoolean).orElse(false);
            if (jarUrl != null && jarHash != null) {
                return new RemoteVersion(channel, version, jarUrl, Type.JAR, new IntegrityCheck("SHA-1", jarHash), preview, force);
            } else {
                throw new IOException("No download url is available");
            }
        } catch (JsonParseException e) {
            throw new IOException("Malformed response", e);
        }
    }

    @Override
    public @NotNull String toString() {
        return "[" + version + " from " + url + "]";
    }

    /// 从 GitHub Releases 中挑选可用的最新版本。
    ///
    /// 预览版通过两种方式识别：Release 被标记为 pre-release，或版本号带有子版本后缀
    /// （例如 `1a.1` 是预览版，`1a` 是正式版）。这样即使预览版在 GitHub 上以正式
    /// Release 形式发布，启动器内仍能按「正式版 / 预览版」通道区分。
    /// 未开启预览版通道时，预览版 Release 会被整体跳过。附件中必须包含 `.jar` 文件才会被采纳。
    ///
    /// @param channel 更新渠道，会写入返回的版本信息
    /// @param preview 是否接受预览版
    /// @return 找到的版本；仓库中没有符合条件的 Release 时返回 `null`
    /// @throws IOException 网络请求失败或响应格式错误
    public static @Nullable RemoteVersion fetchFromGitHub(UpdateChannel channel, boolean preview) throws IOException {
        JsonArray releases;
        try {
            releases = JsonUtils.fromNonNullJson(NetworkUtils.doGet(Metadata.JMCL_RELEASES_API_URL), JsonArray.class);
        } catch (JsonParseException e) {
            throw new IOException("Malformed GitHub releases response", e);
        }

        RemoteVersion latest = null;

        for (JsonElement element : releases) {
            if (!element.isJsonObject()) {
                continue;
            }

            JsonObject release = element.getAsJsonObject();
            if (isTrue(release, "draft")) {
                continue;
            }

            JsonElement tagElement = release.get("tag_name");
            if (tagElement == null || !tagElement.isJsonPrimitive()) {
                continue;
            }

            String tag = tagElement.getAsString();
            boolean previewTag = isTrue(release, "prerelease") || isPreviewVersion(tag);
            // 正式版通道直接忽略预览版，避免把子版本号推给只要正式版的用户。
            if (previewTag && !preview) {
                continue;
            }

            JsonObject jarAsset = findJarAsset(release);
            if (jarAsset == null) {
                continue;
            }

            JsonElement urlElement = jarAsset.get("browser_download_url");
            if (urlElement == null || !urlElement.isJsonPrimitive()) {
                continue;
            }

            RemoteVersion candidate = new RemoteVersion(
                    channel,
                    tag,
                    urlElement.getAsString(),
                    Type.JAR,
                    parseDigest(jarAsset),
                    previewTag,
                    false);

            // 只考虑比当前版本更新的 Release，避免误判为需要回退旧版本。
            if (VersionNumber.compare(candidate.version(), Metadata.VERSION) <= 0) {
                continue;
            }

            if (latest == null || VersionNumber.compare(candidate.version(), latest.version()) > 0) {
                latest = candidate;
            }
        }

        return latest;
    }

    /// 判断版本号是否属于预览版。
    ///
    /// JMCL 的正式版使用 `1a`、`1b` 这类不带小数点的版本号，预览版在其后追加子版本号，
    /// 例如 `1a.1`。因此版本号中出现 `.` 即视为预览版。
    ///
    /// @param version 版本号或 tag 名
    /// @return 是预览版时返回 `true`
    private static boolean isPreviewVersion(String version) {
        return version.indexOf('.') >= 0;
    }

    /// 在 Release 的附件列表中查找第一个 JAR 文件。
    ///
    /// @param release GitHub Release 的 JSON 对象
    /// @return 匹配到的附件；没有时返回 `null`
    private static @Nullable JsonObject findJarAsset(JsonObject release) {
        JsonArray assets = release.getAsJsonArray("assets");
        if (assets == null) {
            return null;
        }

        for (JsonElement assetElement : assets) {
            if (!assetElement.isJsonObject()) {
                continue;
            }

            JsonObject asset = assetElement.getAsJsonObject();
            JsonElement nameElement = asset.get("name");
            if (nameElement != null && nameElement.isJsonPrimitive()
                    && nameElement.getAsString().endsWith(".jar")) {
                return asset;
            }
        }
        return null;
    }

    /// 读取 GitHub 为 Release 附件提供的摘要字段。
    ///
    /// 该字段形如 `sha256:1a2b...`；接口未返回摘要时返回 `null`，表示下载后不做校验。
    ///
    /// @param asset Release 附件的 JSON 对象
    /// @return 基于 SHA-256 的完整性校验信息，或 `null`
    private static @Nullable IntegrityCheck parseDigest(JsonObject asset) {
        JsonElement digestElement = asset.get("digest");
        if (digestElement != null && digestElement.isJsonPrimitive()) {
            String digest = digestElement.getAsString();
            if (digest.startsWith("sha256:")) {
                return new IntegrityCheck("SHA-256", digest.substring("sha256:".length()));
            }
        }
        return null;
    }

    /// 判断 Release JSON 中的指定字段是否为布尔值 `true`。
    ///
    /// @param object 包含该字段的 JSON 对象
    /// @param key 字段名
    /// @return 字段存在且值为 `true` 时返回 `true`
    private static boolean isTrue(JsonObject object, String key) {
        JsonElement element = object.get(key);
        return element != null
                && element.isJsonPrimitive()
                && element.getAsJsonPrimitive().isBoolean()
                && element.getAsBoolean();
    }

    public enum Type {
        JAR
    }
}
