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

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/// 模拟工作台内置的配方表。
///
/// 配方尽量贴近 Minecraft 原版：工具使用两格材料加两格木棍等。烧炼配方用于模拟熔炉。
@NotNullByDefault
public final class CraftRecipes {

    /// 全部工作台配方，按注册顺序排列。
    private static final List<CraftRecipe> ALL = new ArrayList<>();

    /// 熔炉配方，键为输入物品，值为烧炼产物。
    private static final Map<CraftItem, CraftItem> SMELTING = new LinkedHashMap<>();

    static {
        shaped(CraftItems.STICK, 4, Map.of('P', CraftItems.OAK_PLANKS), "P", "P");
        shapeless(CraftItems.OAK_PLANKS, 4, Map.of(CraftItems.OAK_LOG, 1));
        shaped(CraftItems.CRAFTING_TABLE, 1, Map.of('P', CraftItems.OAK_PLANKS), "PP", "PP");
        shaped(CraftItems.FURNACE, 1, Map.of('C', CraftItems.COBBLESTONE), "CCC", "C C", "CCC");
        shaped(CraftItems.CHEST, 1, Map.of('P', CraftItems.OAK_PLANKS), "PPP", "P P", "PPP");
        shaped(CraftItems.TORCH, 4, Map.of('C', CraftItems.COAL, 'S', CraftItems.STICK), "C", "S");
        shaped(CraftItems.IRON_BLOCK, 1, Map.of('I', CraftItems.IRON_INGOT), "III", "III", "III");
        shaped(CraftItems.GOLD_BLOCK, 1, Map.of('G', CraftItems.GOLD_INGOT), "GGG", "GGG", "GGG");
        shaped(CraftItems.DIAMOND_BLOCK, 1, Map.of('D', CraftItems.DIAMOND), "DDD", "DDD", "DDD");
        shaped(CraftItems.TNT, 1, Map.of('G', CraftItems.GUNPOWDER, 'S', CraftItems.SAND),
                "GSG", "SGS", "GSG");
        shaped(CraftItems.ANVIL, 1, Map.of('B', CraftItems.IRON_BLOCK, 'I', CraftItems.IRON_INGOT),
                "BBB", " I ", "BBB");
        shaped(CraftItems.BUCKET, 1, Map.of('I', CraftItems.IRON_INGOT), "I I", " I ");
        shaped(CraftItems.SHEARS, 1, Map.of('I', CraftItems.IRON_INGOT), "I ", " I");
        shapeless(CraftItems.WOOL, 1, Map.of(CraftItems.STRING, 4));
        shapeless(CraftItems.BOOK, 1, Map.of(CraftItems.PAPER, 3, CraftItems.LEATHER, 1));

        shaped(CraftItems.WOODEN_PICKAXE, 1, Map.of('M', CraftItems.OAK_PLANKS, 'S', CraftItems.STICK),
                "MMM", " S ", " S ");
        shaped(CraftItems.STONE_PICKAXE, 1, Map.of('M', CraftItems.COBBLESTONE, 'S', CraftItems.STICK),
                "MMM", " S ", " S ");
        shaped(CraftItems.IRON_PICKAXE, 1, Map.of('M', CraftItems.IRON_INGOT, 'S', CraftItems.STICK),
                "MMM", " S ", " S ");
        shaped(CraftItems.DIAMOND_PICKAXE, 1, Map.of('M', CraftItems.DIAMOND, 'S', CraftItems.STICK),
                "MMM", " S ", " S ");

        shaped(CraftItems.WOODEN_SWORD, 1, Map.of('M', CraftItems.OAK_PLANKS, 'S', CraftItems.STICK),
                "M", "M", "S");
        shaped(CraftItems.STONE_SWORD, 1, Map.of('M', CraftItems.COBBLESTONE, 'S', CraftItems.STICK),
                "M", "M", "S");
        shaped(CraftItems.IRON_SWORD, 1, Map.of('M', CraftItems.IRON_INGOT, 'S', CraftItems.STICK),
                "M", "M", "S");
        shaped(CraftItems.DIAMOND_SWORD, 1, Map.of('M', CraftItems.DIAMOND, 'S', CraftItems.STICK),
                "M", "M", "S");

        shaped(CraftItems.IRON_AXE, 1, Map.of('M', CraftItems.IRON_INGOT, 'S', CraftItems.STICK),
                "MM", "MS", " S");
        shaped(CraftItems.DIAMOND_AXE, 1, Map.of('M', CraftItems.DIAMOND, 'S', CraftItems.STICK),
                "MM", "MS", " S");
        shaped(CraftItems.IRON_SHOVEL, 1, Map.of('M', CraftItems.IRON_INGOT, 'S', CraftItems.STICK),
                "M", "S", "S");
        shaped(CraftItems.DIAMOND_SHOVEL, 1, Map.of('M', CraftItems.DIAMOND, 'S', CraftItems.STICK),
                "M", "S", "S");

        shaped(CraftItems.BOW, 1, Map.of('P', CraftItems.STICK, 'S', CraftItems.STRING),
                " PS", "P S", " PS");
        shaped(CraftItems.IRON_HELMET, 1, Map.of('I', CraftItems.IRON_INGOT), "III", "I I");
        shaped(CraftItems.DIAMOND_CHESTPLATE, 1, Map.of('D', CraftItems.DIAMOND),
                "D D", "DDD", "DDD");

        SMELTING.put(CraftItems.IRON_ORE, CraftItems.IRON_INGOT);
        SMELTING.put(CraftItems.GOLD_ORE, CraftItems.GOLD_INGOT);
        SMELTING.put(CraftItems.SAND, CraftItems.GLASS);
        SMELTING.put(CraftItems.COBBLESTONE, CraftItems.STONE);
        SMELTING.put(CraftItems.OAK_LOG, CraftItems.CHARCOAL);
    }

    private CraftRecipes() {
    }

    /// 注册一条有序配方。
    ///
    /// @param result 合成产物
    /// @param count 产物数量
    /// @param key 字符到物品的映射
    /// @param rows 字符图案
    private static void shaped(CraftItem result, int count, Map<Character, CraftItem> key, String... rows) {
        ALL.add(CraftRecipe.shaped(result, count, List.of(rows), key));
    }

    /// 注册一条无序配方。
    ///
    /// @param result 合成产物
    /// @param count 产物数量
    /// @param ingredients 材料数量表
    private static void shapeless(CraftItem result, int count, Map<CraftItem, Integer> ingredients) {
        ALL.add(CraftRecipe.shapeless(result, count, ingredients));
    }

    /// 在 3×3 格子中查找匹配的配方。
    ///
    /// @param grid 长度为 9 的格子数组，空格为 `null`
    /// @return 匹配的配方，没有匹配时返回 `null`
    public static @Nullable CraftRecipe find(CraftItem @Nullable [] grid) {
        for (CraftRecipe recipe : ALL) {
            if (recipe.matches(grid)) {
                return recipe;
            }
        }
        return null;
    }

    /// 查询熔炉烧炼产物。
    ///
    /// @param input 放入熔炉的物品
    /// @return 烧炼产物，不能烧炼时返回 `null`
    public static @Nullable CraftItem smelt(CraftItem input) {
        return SMELTING.get(input);
    }

    /// 返回全部工作台配方。
    ///
    /// @return 不可修改的配方列表
    public static @Unmodifiable List<CraftRecipe> all() {
        return List.copyOf(ALL);
    }

    /// 返回挑战模式可用的目标配方。
    ///
    /// @return 不可修改的配方列表，顺序固定，便于联机双方生成相同的题目
    public static @Unmodifiable List<CraftRecipe> challengeTargets() {
        return List.copyOf(ALL);
    }

    /// 返回全部熔炉配方。
    ///
    /// @return 不可修改的熔炉配方表
    public static @Unmodifiable Map<CraftItem, CraftItem> smelting() {
        return Map.copyOf(SMELTING);
    }
}
