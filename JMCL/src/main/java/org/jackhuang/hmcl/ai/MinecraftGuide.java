/*
 * JMCL - Junior Minecraft Launcher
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
package org.jackhuang.hmcl.ai;

import org.jetbrains.annotations.NotNullByDefault;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;

/// Offline Minecraft knowledge base used by the assistant when no remote model is available.
///
/// The database only covers common crafting recipes and beginner mechanics. Every lookup is a
/// plain keyword search over the user question, so answers stay available without network access.
@NotNullByDefault
public final class MinecraftGuide {

    /// One knowledge entry: a title, an answer body and the keywords that select it.
    ///
    /// @param title    the heading shown above the answer
    /// @param body     the answer text
    /// @param keywords lower-case keywords that select this entry
    private record Entry(String title, String body, String... keywords) {
    }

    /// All known entries, checked in order.
    private static final List<Entry> ENTRIES = List.of(
            new Entry("工作台", "4 个木板按 2×2 摆满即可合成。它是做木棍、工具和大部分物品的基础。",
                    "工作台", "crafting table"),
            new Entry("木棍", "2 个木板竖着摆成一列，得到 4 个木棍。",
                    "木棍", "stick"),
            new Entry("火把", "1 个煤炭或木炭放在上方、1 个木棍放在下方，得到 4 个火把。",
                    "火把", "torch"),
            new Entry("熔炉", "8 个圆石围成一圈（中间留空）即可合成。用来烧炼矿石和食物。",
                    "熔炉", "furnace"),
            new Entry("箱子", "8 个木板围成一圈（中间留空）即可合成。相邻的箱子可以组成大箱子。",
                    "箱子", "chest"),
            new Entry("床", "上面一行 3 个羊毛、下面一行 3 个木板，横向摆满即可合成。",
                    "床", "bed"),
            new Entry("面包", "3 个小麦横着摆满一行即可合成。",
                    "面包", "bread"),
            new Entry("铁镐", "上面一行 3 个铁锭，中间一列放 2 个木棍，即可合成。",
                    "铁镐", "iron pickaxe"),
            new Entry("钻石镐", "上面一行 3 个钻石，中间一列放 2 个木棍，即可合成。可以挖黑曜石。",
                    "钻石镐", "diamond pickaxe"),
            new Entry("钻石剑", "2 个钻石竖着摆一列，最下方中间放 1 个木棍，即可合成。",
                    "钻石剑", "diamond sword"),
            new Entry("铁剑", "2 个铁锭竖着摆一列，最下方中间放 1 个木棍，即可合成。",
                    "铁剑", "iron sword"),
            new Entry("桶", "3 个铁锭摆成 V 形（左中、右中、底部中间），即可合成。",
                    "桶", "bucket"),
            new Entry("打火石", "1 个铁锭放在左上、1 个燧石放在右下，即可合成。用来点燃下界传送门。",
                    "打火石", "flint and steel"),
            new Entry("附魔台", "顶行中间放 1 本书，中间行左右各放 1 个钻石、正中放 1 个黑曜石，"
                    + "底行放 3 个黑曜石，即可合成。",
                    "附魔台", "enchanting table"),
            new Entry("书架", "上下两行各放 3 个木板，中间一行放 3 本书，即可合成。"
                    + "在附魔台周围摆 15 个书架可以把附魔等级提升到 30 级。",
                    "书架", "bookshelf"),
            new Entry("TNT", "5 个火药摆成 X 形，四角各放 1 个沙子，即可合成。",
                    "tnt", "炸药"),
            new Entry("金苹果", "8 个金锭围成一圈、正中放 1 个苹果，即可合成。",
                    "金苹果", "golden apple"),
            new Entry("红石火把", "1 个红石粉放在上方、1 个木棍放在下方，即可合成。它可以给红石信号取反。",
                    "红石火把", "redstone torch"),
            new Entry("船", "5 个木板摆成 U 形（底行 3 个、左右各 1 个），即可合成。",
                    "船", "boat"),
            new Entry("活塞", "顶行 3 个木板，中间行放 4 个圆石、1 个铁锭和 1 个红石粉，"
                    + "按「木板 / 圆石-铁锭-圆石 / 圆石-红石粉-圆石」摆放即可合成。",
                    "活塞", "piston"),
            new Entry("信标", "顶行中间 1 个下界之星，中间行 3 个玻璃，底行 3 个黑曜石，即可合成。",
                    "信标", "beacon"),
            new Entry("末影箱", "8 个黑曜石围成一圈、正中放 1 个末影之眼，即可合成。",
                    "末影箱", "ender chest"),
            new Entry("铁砧", "顶行 3 个铁块，底行中间竖放 4 个铁锭，即可合成。用来修理和合并装备。",
                    "铁砧", "anvil"),
            new Entry("酿造台", "中间一行放 3 个圆石，顶部中间放 1 个烈焰棒，即可合成。",
                    "酿造台", "brewing stand"),
            new Entry("下界传送门", "用 10 个黑曜石搭成 4×5 的框架（四角可以省略），"
                    + "再用打火石点燃框架内部即可。",
                    "下界传送门", "地狱门", "nether portal"),
            new Entry("末地传送门", "末地传送门框架无法合成。先合成末影之眼（末影珍珠 + 烈焰粉），"
                    + "再用它在要塞里补全 12 个框架，即可开启末地。",
                    "末地传送门", "end portal"),
            new Entry("弓箭", "3 个木棍竖在左列、3 个线竖在右列（中间行错开一格），即可合成。",
                    "弓箭", "bow"),
            new Entry("第一天怎么活下来", "先撸树拿到木头 → 做工作台和木镐 → 挖石头做石制工具 → "
                    + "做熔炉烧木炭、做火把 → 天黑前挖个洞或用羊毛做床睡觉。记得随身带食物和方块。",
                    "第一天", "开局", "新手", "怎么活下去", "生存"),
            new Entry("怎么提升附魔等级", "摆 15 个书架围住附魔台（中间隔一格空气），"
                    + "附魔台就能提供 30 级附魔。附魔需要消耗经验和青金石。",
                    "附魔等级", "30级", "附魔"),
            new Entry("红石入门", "红石粉可以传输信号，最远 15 格；红石火把是反相器；"
                    + "中继器可以延长信号并产生延迟；活塞能推动方块做成自动门和农场。",
                    "红石", "redstone", "自动门", "机关"),
            new Entry("怎么酿造药水", "先做酿造台，用烈焰粉 + 3 个玻璃瓶得到水瓶；"
                    + "加入下界疣得到粗制的药水，再加入其它材料就能做出治疗、力量等药水。"
                    + "加入发酵蛛眼可以把效果反转。",
                    "药水", "酿造", "potion"),
            new Entry("怎么去下界和末地", "下界需要 10 个黑曜石搭门框、用打火石点燃；"
                    + "末地需要用末影之眼找到要塞，再补全 12 个传送门框架。"
                    + "去之前准备好食物、方块、武器和足够的火把。",
                    "怎么去下界", "怎么去末地", "末地", "下界"),
            new Entry("村民交易技巧", "图书管理员可以刷出各种附魔书，盔甲匠可以换钻石装备。"
                    + "用工作台反复拆放讲台可以刷新交易内容。",
                    "村民", "交易", "附魔书"),
            new Entry("刷怪机制", "怪物在亮度 0 的方块上生成，距离玩家 24~128 格之间；"
                    + "插满火把、铺半砖就能防止家里刷怪。",
                    "刷怪", "怪物生成", "怎么防刷怪"),
            new Entry("食物与饥饿", "饥饿值低于 18 时无法回血，饱食度足够才会自动恢复生命。"
                    + "烤肉、面包、金苹果都是常见食物，熟食比生食更好。",
                    "饥饿", "食物", "回血")
    );

    /// Answers a question with the offline knowledge base.
    ///
    /// @param question the raw user question
    /// @return the matched answer, or a capability hint when nothing matches
    public static String answer(String question) {
        String text = question == null ? "" : question.trim().toLowerCase(Locale.ROOT);
        if (text.isEmpty())
            return hint();

        if (isGreeting(text))
            return "你好！我是 JMCL 的 AI 助手。你可以问我合成配方（例如「钻石镐怎么做」）、"
                    + "游戏机制或生存技巧。";

        @Nullable Entry best = null;
        int bestScore = 0;
        for (Entry entry : ENTRIES) {
            for (String keyword : entry.keywords()) {
                if (text.contains(keyword) && keyword.length() > bestScore) {
                    best = entry;
                    bestScore = keyword.length();
                }
            }
        }

        if (best == null)
            return hint();

        return "【" + best.title() + "】\n" + best.body();
    }

    /// Returns whether the text is a plain greeting instead of a question.
    ///
    /// @param text the lower-cased question
    /// @return `true` when the text only greets the assistant
    private static boolean isGreeting(String text) {
        return text.equals("你好") || text.equals("hi") || text.equals("hello")
                || text.startsWith("你好，") || text.startsWith("你好,");
    }

    /// Builds the fallback message shown when no entry matches.
    ///
    /// @return the capability hint
    private static String hint() {
        return "这个问题我暂时还答不上来。你可以问我合成配方（例如「钻石镐怎么做」）、"
                + "生存技巧（例如「第一天怎么活下来」）或红石、附魔、药水等玩法；"
                + "也可以在设置里填写 AI 接口，让我用在线模型回答更自由的问题。";
    }

    /// Prevents instantiation.
    private MinecraftGuide() {
    }
}
