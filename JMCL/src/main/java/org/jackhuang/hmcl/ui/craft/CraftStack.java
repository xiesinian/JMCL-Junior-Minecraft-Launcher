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

import org.jetbrains.annotations.NotNullByDefault;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

/// 物品栏中的一个物品堆叠。
///
/// @param item 物品定义
/// @param count 堆叠数量，至少为 1
/// @param customName 通过铁砧重命名后的自定义名称，未重命名时为 `null`
@NotNullByDefault
public record CraftStack(CraftItem item, int count, @Nullable String customName) {

    /// 校验堆叠数量。
    public CraftStack {
        if (count <= 0) {
            throw new IllegalArgumentException("count must be positive");
        }
    }

    /// 创建未重命名的物品堆叠。
    ///
    /// @param item 物品定义
    /// @param count 堆叠数量
    /// @return 新的物品堆叠
    public static CraftStack of(CraftItem item, int count) {
        return new CraftStack(item, count, null);
    }

    /// 返回一个只改变数量的新堆叠。
    ///
    /// @param newCount 新的数量
    /// @return 新堆叠
    public CraftStack withCount(int newCount) {
        return new CraftStack(item, newCount, customName);
    }

    /// 返回格子上显示的名称，优先使用铁砧重命名后的名称。
    ///
    /// @return 显示名称
    public String displayName() {
        return customName != null ? customName : item.displayName();
    }

    /// 判断两个堆叠是否可以在同一格子里合并，即物品与自定义名称都相同。
    ///
    /// @param other 另一个堆叠
    /// @return 是否可以合并
    public boolean isSameItem(@Nullable CraftStack other) {
        return other != null
                && item.id().equals(other.item.id())
                && Objects.equals(customName, other.customName);
    }
}
