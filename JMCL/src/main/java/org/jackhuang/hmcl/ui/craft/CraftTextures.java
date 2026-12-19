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
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import javafx.scene.paint.Color;
import org.jetbrains.annotations.NotNullByDefault;

import java.util.HashMap;
import java.util.Map;

/// 提供物品贴图，优先使用本机 Minecraft 客户端中的原版贴图。
///
/// 取图顺序为：
///
/// 1. 从当前游戏目录的客户端 jar 中读取原版贴图；
/// 2. 读取不到时，按物品形状与颜色程序化绘制 16×16 像素图。
///
/// 生成的贴图会缓存复用。所有方法都必须在 JavaFX 应用线程上调用。
@NotNullByDefault
public final class CraftTextures {

    /// 贴图边长（像素）。
    private static final int SIZE = 16;

    /// 已生成的贴图缓存，键为物品 id。
    private static final Map<String, Image> CACHE = new HashMap<>();

    /// 木棍的固定颜色。
    private static final int STICK_COLOR = 0xFF8A6A3C;

    /// 白色高光。
    private static final int WHITE = 0xFFF2F2EA;

    /// 火焰橙色。
    private static final int FLAME = 0xFFE8802A;

    /// 金黄色，用于火把、麦穗与铁砧装饰。
    private static final int GOLD = 0xFFF0C84A;

    /// 叶片绿色。
    private static final int GREEN = 0xFF4F9A3A;

    private CraftTextures() {
    }

    /// 取得物品贴图，优先读取原版贴图，缺失时绘制回退图，并缓存结果。
    ///
    /// @param item 物品
    /// @return 物品贴图
    public static Image of(CraftItem item) {
        return CACHE.computeIfAbsent(item.id(), id -> {
            Image vanilla = CraftVanillaTextures.load(id);
            return vanilla != null ? vanilla : create(item);
        });
    }

    /// 根据物品绘制一张贴图。
    ///
    /// @param item 物品
    /// @return 新生成的贴图
    private static Image create(CraftItem item) {
        Painter painter = new Painter();
        paint(kindOf(item.id()), painter, argb(item.color()));
        WritableImage image = new WritableImage(SIZE, SIZE);
        image.getPixelWriter().setPixels(0, 0, SIZE, SIZE,
                PixelFormat.getIntArgbInstance(), painter.pixels, 0, SIZE);
        return image;
    }

    /// 推断物品的贴图形状。
    ///
    /// @param id 物品 id
    /// @return 形状名称
    private static String kindOf(String id) {
        if (id.endsWith("_pickaxe")) {
            return "pickaxe";
        } else if (id.endsWith("_sword")) {
            return "sword";
        } else if (id.endsWith("_axe")) {
            return "axe";
        } else if (id.endsWith("_shovel")) {
            return "shovel";
        } else if (id.endsWith("_helmet")) {
            return "helmet";
        } else if (id.endsWith("_chestplate")) {
            return "chestplate";
        } else if (id.endsWith("_ingot")) {
            return "ingot";
        } else if (id.endsWith("_ore")) {
            return "ore";
        } else if (id.endsWith("_block")) {
            return "block";
        }

        return switch (id) {
            case "oak_log" -> "log";
            case "oak_planks" -> "planks";
            case "stick" -> "stick";
            case "coal", "charcoal", "flint" -> "lump";
            case "diamond" -> "gem";
            case "redstone", "gunpowder" -> "dust";
            case "sand" -> "sand";
            case "glass" -> "glass";
            case "string" -> "string";
            case "wool" -> "wool";
            case "leather" -> "leather";
            case "paper" -> "paper";
            case "book" -> "book";
            case "apple" -> "apple";
            case "wheat" -> "wheat";
            case "bucket" -> "bucket";
            case "crafting_table" -> "table";
            case "furnace" -> "furnace";
            case "chest" -> "chest";
            case "torch" -> "torch";
            case "anvil" -> "anvil";
            case "tnt" -> "tnt";
            case "bow" -> "bow";
            case "shears" -> "shears";
            default -> "block";
        };
    }

    /// 按形状绘制贴图。
    ///
    /// @param kind 形状名称
    /// @param p 像素画布
    /// @param c 物品主体颜色
    private static void paint(String kind, Painter p, int c) {
        int light = scale(c, 1.3);
        int dark = scale(c, 0.66);
        int outline = scale(c, 0.42);

        switch (kind) {
            case "log" -> {
                p.rect(3, 2, 12, 13, c);
                p.rect(3, 2, 12, 3, light);
                p.line(5, 4, 5, 13, dark);
                p.line(8, 4, 8, 13, dark);
                p.line(11, 4, 11, 13, dark);
                p.frame(3, 2, 12, 13, outline);
            }
            case "planks" -> {
                cube(p, c, light, dark, outline);
                p.line(4, 6, 11, 6, dark);
                p.line(4, 9, 11, 9, dark);
                p.line(4, 12, 11, 12, dark);
            }
            case "ingot" -> {
                int[][] rows = {{5, 6, 9}, {6, 5, 10}, {7, 4, 11}, {8, 4, 11},
                        {9, 4, 11}, {10, 5, 10}, {11, 6, 9}};
                for (int[] row : rows) {
                    p.rect(row[1], row[0], row[2], row[0], c);
                }
                p.rect(5, 5, 7, 6, light);
                p.rect(11, 8, 11, 10, dark);
            }
            case "gem" -> {
                int[][] rows = {{3, 7, 8}, {4, 6, 9}, {5, 5, 10}, {6, 4, 11},
                        {7, 4, 11}, {8, 5, 10}, {9, 6, 9}, {10, 7, 8}};
                for (int[] row : rows) {
                    p.rect(row[1], row[0], row[2], row[0], c);
                }
                p.set(6, 5, light);
                p.set(7, 5, light);
                p.set(5, 6, light);
                p.set(8, 9, dark);
                p.set(9, 8, dark);
            }
            case "lump" -> {
                int[][] rows = {{4, 6, 10}, {5, 5, 11}, {6, 4, 12}, {7, 4, 12},
                        {8, 5, 11}, {9, 6, 10}, {10, 7, 9}};
                for (int[] row : rows) {
                    p.rect(row[1], row[0], row[2], row[0], c);
                }
                p.set(6, 5, light);
                p.set(7, 6, light);
                p.set(10, 7, dark);
                p.set(11, 8, dark);
            }
            case "dust" -> {
                for (int i = 0; i < 14; i++) {
                    int x = 4 + (i * 7) % 9;
                    int y = 4 + (i * 5) % 9;
                    p.set(x, y, i % 3 == 0 ? light : c);
                }
                p.set(7, 7, light);
                p.set(8, 8, light);
            }
            case "stick" -> {
                p.thickLine(4, 12, 11, 4, STICK_COLOR);
                p.line(5, 12, 12, 4, scale(STICK_COLOR, 1.25));
            }
            case "pickaxe" -> {
                p.thickLine(5, 13, 9, 6, STICK_COLOR);
                p.rect(3, 5, 12, 6, c);
                p.rect(2, 4, 4, 5, c);
                p.rect(11, 4, 13, 5, c);
                p.rect(3, 4, 12, 4, light);
            }
            case "sword" -> {
                p.rect(7, 2, 8, 9, c);
                p.rect(7, 2, 7, 9, light);
                p.rect(5, 10, 10, 11, dark);
                p.rect(7, 11, 8, 13, STICK_COLOR);
                p.rect(6, 14, 9, 14, outline);
            }
            case "axe" -> {
                p.thickLine(6, 13, 9, 6, STICK_COLOR);
                p.rect(8, 2, 12, 3, c);
                p.rect(7, 4, 13, 6, c);
                p.rect(8, 7, 12, 8, c);
                p.rect(8, 2, 12, 2, light);
            }
            case "shovel" -> {
                p.thickLine(7, 13, 9, 6, STICK_COLOR);
                p.rect(7, 2, 10, 3, c);
                p.rect(6, 4, 11, 5, c);
                p.rect(7, 6, 10, 6, c);
                p.rect(7, 2, 10, 2, light);
            }
            case "bow" -> {
                for (int y = 3; y <= 12; y++) {
                    int dx = (int) Math.round(2.5 * Math.sin((y - 3) / 9.0 * Math.PI));
                    p.rect(3 + dx, y, 4 + dx, y, STICK_COLOR);
                }
                p.line(8, 3, 8, 12, 0xFFEDEDE0);
            }
            case "shears" -> {
                p.thickLine(3, 3, 11, 11, c);
                p.thickLine(11, 3, 3, 11, c);
                p.set(3, 11, light);
                p.set(11, 11, light);
            }
            case "helmet" -> {
                p.rect(6, 3, 9, 3, c);
                p.rect(4, 4, 11, 6, c);
                p.rect(3, 7, 12, 9, c);
                p.rect(4, 10, 11, 10, dark);
                p.rect(6, 8, 9, 10, outline);
                p.rect(4, 4, 11, 4, light);
            }
            case "chestplate" -> {
                p.rect(6, 3, 9, 3, c);
                p.rect(4, 4, 11, 4, c);
                p.rect(3, 5, 12, 6, c);
                p.rect(4, 7, 11, 10, c);
                p.rect(5, 11, 10, 11, dark);
                p.rect(4, 5, 5, 9, light);
                p.rect(10, 5, 11, 9, dark);
            }
            case "torch" -> {
                p.rect(7, 6, 8, 13, STICK_COLOR);
                p.rect(6, 4, 9, 6, FLAME);
                p.rect(7, 3, 8, 3, GOLD);
            }
            case "bucket" -> {
                p.rect(5, 5, 10, 5, c);
                p.rect(4, 6, 11, 11, c);
                p.rect(5, 12, 10, 12, dark);
                p.rect(3, 3, 4, 4, c);
                p.line(3, 4, 5, 5, c);
                p.line(3, 3, 6, 1, c);
                p.line(6, 1, 10, 3, c);
                p.line(10, 3, 12, 5, c);
            }
            case "book" -> {
                p.rect(3, 3, 12, 12, c);
                p.rect(4, 4, 11, 11, WHITE);
                p.rect(3, 7, 12, 8, dark);
                p.rect(3, 3, 12, 3, light);
                p.rect(5, 5, 11, 5, scale(WHITE, 0.85));
            }
            case "paper" -> {
                p.rect(4, 3, 11, 12, WHITE);
                p.rect(10, 3, 11, 4, scale(WHITE, 0.82));
                p.frame(4, 3, 11, 12, scale(WHITE, 0.7));
                p.line(6, 6, 9, 6, scale(WHITE, 0.75));
                p.line(6, 8, 9, 8, scale(WHITE, 0.75));
                p.line(6, 10, 9, 10, scale(WHITE, 0.75));
            }
            case "apple" -> {
                p.rect(6, 4, 9, 4, c);
                p.rect(5, 5, 10, 5, c);
                p.rect(4, 6, 11, 9, c);
                p.rect(5, 10, 10, 10, c);
                p.rect(6, 11, 9, 11, dark);
                p.set(6, 5, light);
                p.set(7, 5, light);
                p.rect(8, 1, 8, 3, STICK_COLOR);
                p.rect(9, 2, 10, 3, GREEN);
            }
            case "wheat" -> {
                p.line(8, 4, 8, 13, STICK_COLOR);
                for (int y = 4; y <= 10; y += 2) {
                    p.rect(6, y, 7, y + 1, GOLD);
                    p.rect(9, y, 10, y + 1, GOLD);
                }
                p.rect(7, 3, 8, 3, scale(GOLD, 1.15));
            }
            case "string" -> {
                p.rect(6, 4, 9, 4, WHITE);
                p.rect(5, 5, 10, 5, WHITE);
                p.rect(4, 6, 11, 9, WHITE);
                p.rect(5, 10, 10, 10, WHITE);
                p.rect(6, 11, 9, 11, scale(WHITE, 0.82));
                p.line(5, 6, 10, 9, scale(WHITE, 0.66));
                p.line(6, 10, 9, 5, scale(WHITE, 0.66));
            }
            case "wool" -> {
                cube(p, c, light, dark, outline);
                p.set(5, 6, WHITE);
                p.set(9, 8, WHITE);
                p.set(7, 11, scale(c, 1.45));
                p.set(10, 5, scale(c, 1.45));
            }
            case "leather" -> {
                p.rect(3, 5, 12, 11, c);
                p.rect(4, 5, 11, 5, light);
                p.rect(5, 7, 7, 9, dark);
                p.rect(9, 9, 11, 10, dark);
            }
            case "glass" -> {
                p.rect(3, 3, 12, 12, alpha(c, 0x66));
                p.frame(3, 3, 12, 12, c);
                p.line(5, 10, 10, 5, 0x99FFFFFF);
            }
            case "table" -> {
                cube(p, c, light, dark, outline);
                p.line(6, 4, 6, 13, outline);
                p.line(10, 4, 10, 13, outline);
                p.line(3, 8, 12, 8, outline);
            }
            case "furnace" -> {
                cube(p, c, light, dark, outline);
                p.rect(5, 7, 10, 12, 0xFF2A2A30);
                p.rect(7, 11, 8, 11, FLAME);
                p.rect(6, 10, 6, 11, FLAME);
                p.rect(9, 10, 9, 11, FLAME);
            }
            case "chest" -> {
                cube(p, c, light, dark, outline);
                p.rect(3, 7, 12, 8, outline);
                p.rect(7, 7, 8, 9, GOLD);
            }
            case "anvil" -> {
                p.rect(3, 2, 12, 3, 0xFF8A8A94);
                p.rect(2, 4, 13, 5, 0xFF6A6A74);
                p.rect(1, 3, 2, 4, 0xFF5A5A62);
                p.rect(5, 6, 10, 8, 0xFF4A4A52);
                p.rect(4, 9, 11, 12, 0xFF5A5A62);
                p.rect(5, 9, 10, 9, 0xFF7A7A84);
            }
            case "tnt" -> {
                cube(p, c, light, dark, outline);
                p.rect(3, 7, 12, 8, WHITE);
                p.rect(9, 1, 10, 2, 0xFF3A3A3A);
                p.set(4, 7, outline);
                p.set(8, 8, outline);
                p.set(11, 7, outline);
            }
            case "sand" -> {
                cube(p, c, light, dark, outline);
                p.set(5, 7, scale(c, 1.5));
                p.set(9, 9, scale(c, 1.5));
                p.set(7, 11, scale(c, 0.8));
            }
            case "ore" -> {
                cube(p, c, light, dark, outline);
                p.set(5, 6, scale(c, 1.9));
                p.set(8, 5, scale(c, 1.9));
                p.set(10, 8, scale(c, 1.9));
                p.set(6, 10, scale(c, 1.9));
                p.set(9, 12, scale(c, 1.9));
            }
            default -> cube(p, c, light, dark, outline);
        }
    }

    /// 绘制一个带高光与阴影的方块。
    ///
    /// @param p 像素画布
    /// @param c 主体颜色
    /// @param light 高光颜色
    /// @param dark 阴影颜色
    /// @param outline 描边颜色
    private static void cube(Painter p, int c, int light, int dark, int outline) {
        p.rect(2, 2, 13, 13, c);
        p.rect(2, 2, 13, 4, light);
        p.rect(2, 5, 4, 13, light);
        p.rect(5, 10, 13, 13, dark);
        p.rect(11, 5, 13, 9, dark);
        p.frame(2, 2, 13, 13, outline);
    }

    /// 把 JavaFX 颜色转成 ARGB 整数。
    ///
    /// @param color 颜色
    /// @return ARGB 整数
    private static int argb(Color color) {
        int a = (int) Math.round(color.getOpacity() * 255);
        int r = (int) Math.round(color.getRed() * 255);
        int g = (int) Math.round(color.getGreen() * 255);
        int b = (int) Math.round(color.getBlue() * 255);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    /// 按比例调亮或调暗一个颜色。
    ///
    /// @param argb 原颜色
    /// @param factor 亮度系数，大于 1 调亮，小于 1 调暗
    /// @return 新颜色
    private static int scale(int argb, double factor) {
        int a = (argb >>> 24) & 0xFF;
        int r = clamp((int) Math.round(((argb >> 16) & 0xFF) * factor));
        int g = clamp((int) Math.round(((argb >> 8) & 0xFF) * factor));
        int b = clamp((int) Math.round((argb & 0xFF) * factor));
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    /// 替换颜色的透明度。
    ///
    /// @param argb 原颜色
    /// @param alpha 新的透明度，0-255
    /// @return 新颜色
    private static int alpha(int argb, int alpha) {
        return (clamp(alpha) << 24) | (argb & 0x00FFFFFF);
    }

    /// 把颜色分量限制在 0-255。
    ///
    /// @param value 原始值
    /// @return 限制后的值
    private static int clamp(int value) {
        return Math.max(0, Math.min(255, value));
    }

    /// 16×16 的像素画布，提供常用的绘制操作。
    private static final class Painter {

        /// 按行存储的 ARGB 像素。
        private final int[] pixels = new int[SIZE * SIZE];

        /// 设置一个像素。
        ///
        /// @param x 横坐标
        /// @param y 纵坐标
        /// @param argb 颜色
        void set(int x, int y, int argb) {
            if (x >= 0 && x < SIZE && y >= 0 && y < SIZE) {
                pixels[y * SIZE + x] = argb;
            }
        }

        /// 填充一个矩形区域。
        ///
        /// @param x0 左边界
        /// @param y0 上边界
        /// @param x1 右边界（含）
        /// @param y1 下边界（含）
        /// @param argb 颜色
        void rect(int x0, int y0, int x1, int y1, int argb) {
            for (int y = y0; y <= y1; y++) {
                for (int x = x0; x <= x1; x++) {
                    set(x, y, argb);
                }
            }
        }

        /// 绘制矩形边框。
        ///
        /// @param x0 左边界
        /// @param y0 上边界
        /// @param x1 右边界（含）
        /// @param y1 下边界（含）
        /// @param argb 颜色
        void frame(int x0, int y0, int x1, int y1, int argb) {
            rect(x0, y0, x1, y0, argb);
            rect(x0, y1, x1, y1, argb);
            rect(x0, y0, x0, y1, argb);
            rect(x1, y0, x1, y1, argb);
        }

        /// 绘制一条一像素宽的线段。
        ///
        /// @param x0 起点横坐标
        /// @param y0 起点纵坐标
        /// @param x1 终点横坐标
        /// @param y1 终点纵坐标
        /// @param argb 颜色
        void line(int x0, int y0, int x1, int y1, int argb) {
            int dx = Math.abs(x1 - x0);
            int dy = -Math.abs(y1 - y0);
            int sx = x0 < x1 ? 1 : -1;
            int sy = y0 < y1 ? 1 : -1;
            int error = dx + dy;
            while (true) {
                set(x0, y0, argb);
                if (x0 == x1 && y0 == y1) {
                    return;
                }
                int doubleError = 2 * error;
                if (doubleError >= dy) {
                    error += dy;
                    x0 += sx;
                }
                if (doubleError <= dx) {
                    error += dx;
                    y0 += sy;
                }
            }
        }

        /// 绘制一条两像素宽的线段。
        ///
        /// @param x0 起点横坐标
        /// @param y0 起点纵坐标
        /// @param x1 终点横坐标
        /// @param y1 终点纵坐标
        /// @param argb 颜色
        void thickLine(int x0, int y0, int x1, int y1, int argb) {
            line(x0, y0, x1, y1, argb);
            line(x0 + 1, y0, x1 + 1, y1, argb);
            line(x0, y0 + 1, x1, y1 + 1, argb);
        }
    }
}
