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

import javafx.scene.paint.Color;
import org.jetbrains.annotations.NotNullByDefault;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.Unmodifiable;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/// 模拟工作台使用的物品注册表。
///
/// 所有物品在类加载时注册一次，之后只读。物品 id 与 Minecraft 原版 id 保持一致，便于和配方对应。
@NotNullByDefault
public final class CraftItems {

    /// 按注册顺序保存全部物品。
    private static final Map<String, CraftItem> ITEMS = new LinkedHashMap<>();

    // ==== 基础材料 ====

    /// 原木。
    public static final CraftItem OAK_LOG = register("oak_log", "原木", "Oak Log", "#7a5a34", "木");

    /// 圆石。
    public static final CraftItem COBBLESTONE = register("cobblestone", "圆石", "Cobblestone", "#8a8a8a", "圆");

    /// 铁矿石。
    public static final CraftItem IRON_ORE = register("iron_ore", "铁矿石", "Iron Ore", "#b3a08a", "矿");

    /// 金矿石。
    public static final CraftItem GOLD_ORE = register("gold_ore", "金矿石", "Gold Ore", "#b3a05a", "矿");

    /// 煤炭。
    public static final CraftItem COAL = register("coal", "煤炭", "Coal", "#2b2b2b", "煤");

    /// 钻石。
    public static final CraftItem DIAMOND = register("diamond", "钻石", "Diamond", "#4fe0d0", "钻");

    /// 红石粉。
    public static final CraftItem REDSTONE = register("redstone", "红石", "Redstone Dust", "#d63a3a", "红");

    /// 火药。
    public static final CraftItem GUNPOWDER = register("gunpowder", "火药", "Gunpowder", "#6a6a6a", "药");

    /// 燧石。
    public static final CraftItem FLINT = register("flint", "燧石", "Flint", "#4a4a52", "燧");

    /// 沙子。
    public static final CraftItem SAND = register("sand", "沙子", "Sand", "#dcd29a", "沙");

    /// 线。
    public static final CraftItem STRING = register("string", "线", "String", "#e8e8e8", "线");

    /// 皮革。
    public static final CraftItem LEATHER = register("leather", "皮革", "Leather", "#a06a3a", "革");

    /// 纸。
    public static final CraftItem PAPER = register("paper", "纸", "Paper", "#f0f0e8", "纸");

    /// 苹果。
    public static final CraftItem APPLE = register("apple", "苹果", "Apple", "#d63a3a", "苹");

    /// 小麦。
    public static final CraftItem WHEAT = register("wheat", "小麦", "Wheat", "#d6b84a", "麦");

    // ==== 可合成或可烧炼的物品 ====

    /// 橡木木板。
    public static final CraftItem OAK_PLANKS = register("oak_planks", "橡木木板", "Oak Planks", "#b08b52", "板");

    /// 木棍。
    public static final CraftItem STICK = register("stick", "木棍", "Stick", "#8a6a3c", "棍");

    /// 石头。
    public static final CraftItem STONE = register("stone", "石头", "Stone", "#9a9a9a", "石");

    /// 铁锭。
    public static final CraftItem IRON_INGOT = register("iron_ingot", "铁锭", "Iron Ingot", "#d8d8d8", "铁");

    /// 金锭。
    public static final CraftItem GOLD_INGOT = register("gold_ingot", "金锭", "Gold Ingot", "#f0d24a", "金");

    /// 木炭。
    public static final CraftItem CHARCOAL = register("charcoal", "木炭", "Charcoal", "#3a332c", "炭");

    /// 玻璃。
    public static final CraftItem GLASS = register("glass", "玻璃", "Glass", "#cfe8f0", "玻");

    /// 羊毛。
    public static final CraftItem WOOL = register("wool", "羊毛", "Wool", "#e8e0d0", "毛");

    /// 书。
    public static final CraftItem BOOK = register("book", "书", "Book", "#8a4a2a", "书");

    /// 桶。
    public static final CraftItem BUCKET = register("bucket", "桶", "Bucket", "#c0c0c0", "桶");

    /// 工作台。
    public static final CraftItem CRAFTING_TABLE = register("crafting_table", "工作台", "Crafting Table", "#a06a3a", "台");

    /// 熔炉。
    public static final CraftItem FURNACE = register("furnace", "熔炉", "Furnace", "#7a7a7a", "炉");

    /// 箱子。
    public static final CraftItem CHEST = register("chest", "箱子", "Chest", "#a07a3a", "箱");

    /// 火把。
    public static final CraftItem TORCH = register("torch", "火把", "Torch", "#f0c84a", "炬");

    /// 铁块。
    public static final CraftItem IRON_BLOCK = register("iron_block", "铁块", "Iron Block", "#d0d0d0", "块");

    /// 金块。
    public static final CraftItem GOLD_BLOCK = register("gold_block", "金块", "Gold Block", "#f0d24a", "块");

    /// 钻石块。
    public static final CraftItem DIAMOND_BLOCK = register("diamond_block", "钻石块", "Diamond Block", "#4fe0d0", "块");

    /// 铁砧。
    public static final CraftItem ANVIL = register("anvil", "铁砧", "Anvil", "#6a6a72", "砧");

    /// TNT。
    public static final CraftItem TNT = register("tnt", "TNT", "TNT", "#c0392b", "T");

    /// 木镐。
    public static final CraftItem WOODEN_PICKAXE = register("wooden_pickaxe", "木镐", "Wooden Pickaxe", "#b08b52", "镐");

    /// 石镐。
    public static final CraftItem STONE_PICKAXE = register("stone_pickaxe", "石镐", "Stone Pickaxe", "#9a9a9a", "镐");

    /// 铁镐。
    public static final CraftItem IRON_PICKAXE = register("iron_pickaxe", "铁镐", "Iron Pickaxe", "#d8d8d8", "镐");

    /// 钻石镐。
    public static final CraftItem DIAMOND_PICKAXE = register("diamond_pickaxe", "钻石镐", "Diamond Pickaxe", "#4fe0d0", "镐");

    /// 木剑。
    public static final CraftItem WOODEN_SWORD = register("wooden_sword", "木剑", "Wooden Sword", "#b08b52", "剑");

    /// 石剑。
    public static final CraftItem STONE_SWORD = register("stone_sword", "石剑", "Stone Sword", "#9a9a9a", "剑");

    /// 铁剑。
    public static final CraftItem IRON_SWORD = register("iron_sword", "铁剑", "Iron Sword", "#d8d8d8", "剑");

    /// 钻石剑。
    public static final CraftItem DIAMOND_SWORD = register("diamond_sword", "钻石剑", "Diamond Sword", "#4fe0d0", "剑");

    /// 铁斧。
    public static final CraftItem IRON_AXE = register("iron_axe", "铁斧", "Iron Axe", "#d8d8d8", "斧");

    /// 钻石斧。
    public static final CraftItem DIAMOND_AXE = register("diamond_axe", "钻石斧", "Diamond Axe", "#4fe0d0", "斧");

    /// 铁锹。
    public static final CraftItem IRON_SHOVEL = register("iron_shovel", "铁锹", "Iron Shovel", "#d8d8d8", "锹");

    /// 钻石锹。
    public static final CraftItem DIAMOND_SHOVEL = register("diamond_shovel", "钻石锹", "Diamond Shovel", "#4fe0d0", "锹");

    /// 弓。
    public static final CraftItem BOW = register("bow", "弓", "Bow", "#a06a3a", "弓");

    /// 剪刀。
    public static final CraftItem SHEARS = register("shears", "剪刀", "Shears", "#d8d8d8", "剪");

    /// 铁头盔。
    public static final CraftItem IRON_HELMET = register("iron_helmet", "铁头盔", "Iron Helmet", "#d8d8d8", "盔");

    /// 钻石胸甲。
    public static final CraftItem DIAMOND_CHESTPLATE =
            register("diamond_chestplate", "钻石胸甲", "Diamond Chestplate", "#4fe0d0", "甲");

    /// 创造模式物品库中可直接取用的基础材料。
    private static final @Unmodifiable List<CraftItem> BASE_MATERIALS = List.of(
            OAK_LOG, COBBLESTONE, IRON_ORE, GOLD_ORE, COAL, DIAMOND, REDSTONE, GUNPOWDER,
            FLINT, SAND, STRING, LEATHER, PAPER, APPLE, WHEAT);

    /// 全部物品的缓存，注册新物品后置空。
    private static @Nullable List<CraftItem> allCache;

    private CraftItems() {
    }

    /// 注册一件物品。
    ///
    /// @param id 物品 id
    /// @param nameZh 中文名称
    /// @param nameEn 英文名称
    /// @param color 格子底色，形如 `#aabbcc`
    /// @param glyph 格子中央的短符号
    /// @return 注册后的物品
    private static CraftItem register(String id, String nameZh, String nameEn, String color, String glyph) {
        CraftItem item = new CraftItem(id, nameZh, nameEn, Color.web(color), glyph);
        ITEMS.put(id, item);
        return item;
    }

    /// 按 id 查找物品。
    ///
    /// @param id 物品 id
    /// @return 对应的物品，不存在时返回 `null`
    public static CraftItem get(String id) {
        return ITEMS.get(id);
    }

    /// 按 id 查找物品，不存在时抛出异常。
    ///
    /// @param id 物品 id
    /// @return 对应的物品
    /// @throws IllegalArgumentException 当物品不存在时
    public static CraftItem require(String id) {
        CraftItem item = ITEMS.get(id);
        if (item == null) {
            throw new IllegalArgumentException("Unknown item: " + id);
        }
        return item;
    }

    /// 注册从原版客户端扫描到的物品；已存在的物品不会被覆盖。
    ///
    /// @param id 物品 id
    /// @param nameZh 中文名称
    /// @param nameEn 英文名称
    public static void registerVanilla(String id, String nameZh, String nameEn) {
        if (ITEMS.containsKey(id)) {
            return;
        }
        ITEMS.put(id, new CraftItem(id, nameZh, nameEn, colorOf(id), glyphOf(nameEn)));
        allCache = null;
    }

    /// 按 id 生成一个稳定的回退颜色，供缺少原版贴图时使用。
    ///
    /// @param id 物品 id
    /// @return 物品颜色
    private static Color colorOf(String id) {
        int hue = Math.floorMod(id.hashCode(), 360);
        return Color.hsb(hue, 0.42, 0.78);
    }

    /// 从英文名称生成格子回退符号。
    ///
    /// @param name 英文名称
    /// @return 首字母
    private static String glyphOf(String name) {
        return name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase(Locale.ROOT);
    }

    /// 返回全部物品。
    ///
    /// @return 不可修改的物品列表
    public static @Unmodifiable List<CraftItem> all() {
        List<CraftItem> cache = allCache;
        if (cache == null) {
            cache = List.copyOf(ITEMS.values());
            allCache = cache;
        }
        return cache;
    }

    /// 返回创造模式物品库中的基础材料。
    ///
    /// @return 不可修改的基础材料列表
    public static @Unmodifiable List<CraftItem> baseMaterials() {
        return BASE_MATERIALS;
    }
}
