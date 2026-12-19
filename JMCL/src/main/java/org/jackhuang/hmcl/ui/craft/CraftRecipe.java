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
import org.jetbrains.annotations.Unmodifiable;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/// 一条工作台配方。
///
/// 支持两种形式：
///
/// - 有序配方：用最多 3×3 的字符图案和字符到物品的映射描述位置；
/// - 无序配方：只关心每种物品的数量，不关心摆放位置。
@NotNullByDefault
public final class CraftRecipe {

    /// 合成产物。
    private final CraftItem result;

    /// 产物数量。
    private final int resultCount;

    /// 有序配方的字符图案，无序配方为 `null`。
    private final @Nullable List<String> pattern;

    /// 有序配方的字符到物品映射，无序配方为 `null`。
    private final @Nullable Map<Character, CraftItem> key;

    /// 无序配方与挑战模式使用的材料数量表。
    private final @Unmodifiable Map<CraftItem, Integer> ingredients;

    /// 创建一条有序配方。
    ///
    /// @param result 合成产物
    /// @param resultCount 产物数量
    /// @param pattern 字符图案，每行长度相同
    /// @param key 字符到物品的映射
    private CraftRecipe(CraftItem result, int resultCount, @Nullable List<String> pattern,
                        @Nullable Map<Character, CraftItem> key, @Unmodifiable Map<CraftItem, Integer> ingredients) {
        this.result = result;
        this.resultCount = resultCount;
        this.pattern = pattern;
        this.key = key;
        this.ingredients = ingredients;
    }

    /// 创建一条有序配方。
    ///
    /// @param result 合成产物
    /// @param resultCount 产物数量
    /// @param pattern 字符图案，每行长度相同，空格表示空位
    /// @param key 字符到物品的映射
    /// @return 新的配方
    public static CraftRecipe shaped(CraftItem result, int resultCount, List<String> pattern,
                                     Map<Character, CraftItem> key) {
        Map<CraftItem, Integer> ingredients = new LinkedHashMap<>();
        for (String row : pattern) {
            for (int i = 0; i < row.length(); i++) {
                CraftItem item = key.get(row.charAt(i));
                if (item != null) {
                    ingredients.merge(item, 1, Integer::sum);
                }
            }
        }
        return new CraftRecipe(result, resultCount, List.copyOf(pattern), Map.copyOf(key),
                Collections.unmodifiableMap(ingredients));
    }

    /// 创建一条无序配方。
    ///
    /// @param result 合成产物
    /// @param resultCount 产物数量
    /// @param ingredients 每种材料需要的数量
    /// @return 新的配方
    public static CraftRecipe shapeless(CraftItem result, int resultCount, Map<CraftItem, Integer> ingredients) {
        return new CraftRecipe(result, resultCount, null, null,
                Collections.unmodifiableMap(new LinkedHashMap<>(ingredients)));
    }

    /// 返回合成产物。
    ///
    /// @return 合成产物
    public CraftItem result() {
        return result;
    }

    /// 返回产物数量。
    ///
    /// @return 产物数量
    public int resultCount() {
        return resultCount;
    }

    /// 返回每种材料需要的数量。
    ///
    /// @return 不可修改的材料数量表
    public @Unmodifiable Map<CraftItem, Integer> ingredients() {
        return ingredients;
    }

    /// 判断 3×3 工作台格子是否满足本配方。
    ///
    /// @param grid 长度为 9 的格子数组，空格为 `null`
    /// @return 是否匹配
    public boolean matches(CraftItem @Nullable [] grid) {
        if (grid.length != 9) {
            throw new IllegalArgumentException("grid must have 9 cells");
        }
        if (pattern == null || key == null) {
            return matchesShapeless(grid);
        }
        int height = pattern.size();
        int width = pattern.get(0).length();
        for (int offsetY = 0; offsetY + height <= 3; offsetY++) {
            for (int offsetX = 0; offsetX + width <= 3; offsetX++) {
                if (matchesAt(grid, offsetX, offsetY, width, height)) {
                    return true;
                }
            }
        }
        return false;
    }

    /// 判断图案放在指定偏移位置时是否与格子一致。
    ///
    /// 只要图案覆盖范围之外还有材料，就不算匹配，这与原版工作台的行为一致。
    ///
    /// @param grid 格子数组
    /// @param offsetX 图案左上角所在列
    /// @param offsetY 图案左上角所在行
    /// @param width 图案宽度
    /// @param height 图案高度
    /// @return 是否匹配
    private boolean matchesAt(CraftItem @Nullable [] grid, int offsetX, int offsetY, int width, int height) {
        for (int y = 0; y < 3; y++) {
            for (int x = 0; x < 3; x++) {
                CraftItem actual = grid[y * 3 + x];
                if (x >= offsetX && x < offsetX + width && y >= offsetY && y < offsetY + height) {
                    CraftItem expected = key != null ? key.get(pattern.get(y - offsetY).charAt(x - offsetX)) : null;
                    if (expected == null) {
                        if (actual != null) {
                            return false;
                        }
                    } else if (actual == null || !actual.id().equals(expected.id())) {
                        return false;
                    }
                } else if (actual != null) {
                    return false;
                }
            }
        }
        return true;
    }

    /// 判断无序配方是否匹配。
    ///
    /// @param grid 格子数组
    /// @return 是否匹配
    private boolean matchesShapeless(CraftItem @Nullable [] grid) {
        Map<String, Integer> actual = new LinkedHashMap<>();
        for (CraftItem item : grid) {
            if (item != null) {
                actual.merge(item.id(), 1, Integer::sum);
            }
        }
        if (actual.size() != ingredients.size()) {
            return false;
        }
        for (Map.Entry<CraftItem, Integer> entry : ingredients.entrySet()) {
            Integer count = actual.get(entry.getKey().id());
            if (count == null || !count.equals(entry.getValue())) {
                return false;
            }
        }
        return true;
    }
}
