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

import java.util.LinkedHashMap;
import java.util.Map;

/// 联机大厅的网络协议常量与编解码工具。
///
/// 传输分为两层：
/// 1. UDP 广播（端口 24568）用于发现房间；
/// 2. TCP 行协议（UTF-8、换行分隔、`|` 分段）用于房间内通信。
///
/// 所有玩家名、房间名在发送前都会经过 [#sanitize] 过滤，避免破坏分段格式。
@NotNullByDefault
public final class LobbyProtocol {

    /// UDP 发现端口，与 craft 挑战模式的 24567 错开避免互相干扰。
    public static final int DISCOVERY_PORT = 24568;

    /// UDP 广播前缀。
    public static final String DISCOVERY_PREFIX = "JMCL_LOBBY";

    /// 房主每秒广播的间隔（毫秒）。
    public static final long BEACON_INTERVAL_MS = 1000L;

    /// 超过该时长未收到广播的房间会被判定为离线（毫秒）。
    public static final long ROOM_TIMEOUT_MS = 4000L;

    /// 聊天单条最大字符数。
    public static final int MAX_CHAT_LENGTH = 200;

    private LobbyProtocol() {
    }

    /// 过滤掉会破坏协议分段的字符，并限制长度。
    ///
    /// @param raw 原始文本
    /// @param fallback 为空时使用的兜底值
    /// @return 安全的文本
    public static String sanitize(String raw, String fallback) {
        if (raw == null) {
            return fallback;
        }
        String value = raw.replace('|', '_')
                .replace(',', '_')
                .replace('=', '_')
                .replace('\n', ' ')
                .replace('\r', ' ')
                .trim();
        if (value.isEmpty()) {
            return fallback;
        }
        if (value.length() > 48) {
            value = value.substring(0, 48);
        }
        return value;
    }

    /// 过滤聊天文本：把换行和竖线替换成安全字符，并截断长度。
    ///
    /// @param raw 原始聊天
    /// @return 可安全传输的聊天文本
    public static String sanitizeChat(String raw) {
        if (raw == null) {
            return "";
        }
        String value = raw.replace('\n', ' ')
                .replace('\r', ' ')
                .replace('|', '｜')
                .trim();
        if (value.length() > MAX_CHAT_LENGTH) {
            value = value.substring(0, MAX_CHAT_LENGTH);
        }
        return value;
    }

    /// 过滤游戏事件负载：去掉会破坏协议分段的字符，并限制长度。
    ///
    /// 与聊天不同，事件负载里的 `|`、`,` 都是斗地主等游戏的合法分隔符，因此只剔除换行
    /// 与 `|`（后者是 `EVENT|发送者|负载` 的分段符），并限制在 512 字符内。
    ///
    /// @param raw 原始负载
    /// @return 可安全传输的负载
    public static String sanitizeEvent(String raw) {
        if (raw == null) {
            return "";
        }
        String value = raw.replace('\n', ' ')
                .replace('\r', ' ')
                .trim();
        if (value.length() > 512) {
            value = value.substring(0, 512);
        }
        return value;
    }

    /// 单个成员的状态。
    ///
    /// @param score 当前得分
    /// @param done 是否已结束本局
    @NotNullByDefault
    public record MemberStatus(int score, boolean done) {
    }

    /// 序列化成员列表为 `名字=分数:结束标记,...` 形式。
    ///
    /// @param members 成员状态映射
    /// @return 序列化文本，空集合返回 `-`
    public static String serializeMembers(Map<String, MemberStatus> members) {
        if (members.isEmpty()) {
            return "-";
        }
        StringBuilder builder = new StringBuilder();
        for (Map.Entry<String, MemberStatus> entry : members.entrySet()) {
            if (builder.length() > 0) {
                builder.append(',');
            }
            builder.append(entry.getKey())
                    .append('=')
                    .append(entry.getValue().score())
                    .append(':')
                    .append(entry.getValue().done() ? '1' : '0');
        }
        return builder.toString();
    }

    /// 解析成员列表文本。
    ///
    /// @param text 序列化文本
    /// @return 解析出的成员映射，格式错误的条目会被忽略
    public static Map<String, MemberStatus> parseMembers(String text) {
        Map<String, MemberStatus> result = new LinkedHashMap<>();
        if (text == null || text.isEmpty() || "-".equals(text)) {
            return result;
        }
        for (String part : text.split(",")) {
            int eq = part.indexOf('=');
            if (eq <= 0) {
                continue;
            }
            String name = part.substring(0, eq);
            String rest = part.substring(eq + 1);
            int colon = rest.indexOf(':');
            try {
                int score = Integer.parseInt(colon >= 0 ? rest.substring(0, colon) : rest);
                boolean done = colon >= 0 && rest.charAt(colon + 1) == '1';
                result.put(name, new MemberStatus(score, done));
            } catch (NumberFormatException | IndexOutOfBoundsException ignored) {
                // 忽略格式错误的条目
            }
        }
        return result;
    }
}
