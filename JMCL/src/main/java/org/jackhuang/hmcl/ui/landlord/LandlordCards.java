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
package org.jackhuang.hmcl.ui.landlord;

import org.jetbrains.annotations.NotNullByDefault;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/// 斗地主的牌与牌型工具。
///
/// 牌用 0–53 的整数表示：0–51 为普通牌，`id / 4 + 3` 是点数（3–15，15 即 2），
/// `id % 4` 是花色（0♠ 1♥ 2♣ 3♦）；52 为小王（点数 16），53 为大王（点数 17）。
@NotNullByDefault
public final class LandlordCards {

    /// 牌型。
    public enum Type {
        /// 单张。
        SINGLE,
        /// 对子。
        PAIR,
        /// 三张。
        TRIO,
        /// 三带一。
        TRIO_SINGLE,
        /// 三带二。
        TRIO_PAIR,
        /// 顺子（至少 5 张）。
        STRAIGHT,
        /// 连对（至少 3 对）。
        PAIR_STRAIGHT,
        /// 飞机（至少两组连续三张，不带翼）。
        PLANE,
        /// 飞机带同数单牌。
        PLANE_SINGLE,
        /// 飞机带同数对子。
        PLANE_PAIR,
        /// 炸弹。
        BOMB,
        /// 王炸。
        ROCKET
    }

    /// 一手合法的牌型组合。
    ///
    /// @param type 牌型
    /// @param mainRank 比较大小用的主点数（如顺子的最大点、飞机主体的最大点）
    /// @param chainLength 连续牌型的组数，非连续牌型为 1
    /// @param cardCount 总牌数
    public record Combo(Type type, int mainRank, int chainLength, int cardCount) {
    }

    private LandlordCards() {
    }

    /// 返回一张牌的点数。
    ///
    /// @param card 牌
    /// @return 3–15 为普通点数，16 小王，17 大王
    public static int rank(int card) {
        return card < 52 ? card / 4 + 3 : card - 36;
    }

    /// 返回一张牌的花色。
    ///
    /// @param card 牌
    /// @return 0♠ 1♥ 2♣ 3♦，王牌为 0
    public static int suit(int card) {
        return card < 52 ? card % 4 : 0;
    }

    /// 一张牌是否用红色显示（红桃、方块、大王）。
    ///
    /// @param card 牌
    /// @return 红色返回 true
    public static boolean isRed(int card) {
        return card == 53 || (card < 52 && (suit(card) == 1 || suit(card) == 3));
    }

    /// 返回点数文本。
    ///
    /// @param rank 点数
    /// @return 3–10、J/Q/K/A/2、小王、大王
    public static String rankText(int rank) {
        return switch (rank) {
            case 11 -> "J";
            case 12 -> "Q";
            case 13 -> "K";
            case 14 -> "A";
            case 15 -> "2";
            case 16 -> "小王";
            case 17 -> "大王";
            default -> Integer.toString(rank);
        };
    }

    /// 返回一张牌的显示文本。
    ///
    /// @param card 牌
    /// @return 例如 `♠7`、`小王`
    public static String display(int card) {
        if (card >= 52) {
            return rankText(rank(card));
        }
        String suitSymbol = switch (suit(card)) {
            case 0 -> "♠";
            case 1 -> "♥";
            case 2 -> "♣";
            default -> "♦";
        };
        return suitSymbol + rankText(rank(card));
    }

    /// 返回一手牌按点数从大到小排序后的副本。
    ///
    /// @param cards 原始牌
    /// @return 排序后的新列表
    public static List<Integer> sorted(Iterable<Integer> cards) {
        List<Integer> result = new ArrayList<>();
        cards.forEach(result::add);
        result.sort(Comparator.comparingInt(LandlordCards::rank).reversed());
        return result;
    }

    /// 一副完整的 54 张牌。
    ///
    /// @return 0–53 的列表
    public static List<Integer> newDeck() {
        List<Integer> deck = new ArrayList<>(54);
        for (int i = 0; i < 54; i++) {
            deck.add(i);
        }
        return deck;
    }

    /// 解析一组牌是否为合法牌型。
    ///
    /// @param cards 要打出的牌
    /// @return 合法返回组合，否则为 null
    public static @Nullable Combo parse(List<Integer> cards) {
        int n = cards.size();
        if (n == 0) {
            return null;
        }
        int[] counts = new int[18];
        for (int card : cards) {
            counts[rank(card)]++;
        }
        int minRank = 18;
        int maxRank = 0;
        int kinds = 0;
        int maxCount = 0;
        for (int r = 3; r <= 17; r++) {
            if (counts[r] > 0) {
                kinds++;
                minRank = Math.min(minRank, r);
                maxRank = Math.max(maxRank, r);
                maxCount = Math.max(maxCount, counts[r]);
            }
        }

        if (n == 2 && counts[16] == 1 && counts[17] == 1) {
            return new Combo(Type.ROCKET, 17, 1, 2);
        }
        if (n == 4 && maxCount == 4) {
            return new Combo(Type.BOMB, maxRank, 1, 4);
        }
        if (n == 1) {
            return new Combo(Type.SINGLE, maxRank, 1, 1);
        }
        if (n == 2 && maxCount == 2) {
            return new Combo(Type.PAIR, maxRank, 1, 2);
        }
        if (n == 3 && maxCount == 3) {
            return new Combo(Type.TRIO, maxRank, 1, 3);
        }
        if (n == 4 && maxCount == 3) {
            return new Combo(Type.TRIO_SINGLE, trioRank(counts), 1, 4);
        }
        if (n == 5 && maxCount == 3 && kinds == 2) {
            return new Combo(Type.TRIO_PAIR, trioRank(counts), 1, 5);
        }
        if (n >= 5 && kinds == n && maxRank <= 14 && maxRank - minRank == n - 1) {
            return new Combo(Type.STRAIGHT, maxRank, n, n);
        }
        if (n >= 6 && n % 2 == 0 && kinds == n / 2 && maxRank <= 14
                && maxRank - minRank == kinds - 1 && allCountsEqual(counts, 2)) {
            return new Combo(Type.PAIR_STRAIGHT, maxRank, kinds, n);
        }
        if (n >= 6 && n % 3 == 0 && kinds == n / 3 && maxRank <= 14
                && maxRank - minRank == kinds - 1 && allCountsEqual(counts, 3)) {
            return new Combo(Type.PLANE, maxRank, kinds, n);
        }
        if (n >= 10 && n % 5 == 0) {
            Combo plane = planeWithWings(counts, n / 5, true);
            if (plane != null) {
                return plane;
            }
        }
        if (n >= 8 && n % 4 == 0) {
            return planeWithWings(counts, n / 4, false);
        }
        return null;
    }

    /// 比较两手牌能否压过。
    ///
    /// @param next 要打出的牌型
    /// @param last 桌面上的牌型，自由出牌时为 null
    /// @return 能压过返回 true
    public static boolean beats(Combo next, @Nullable Combo last) {
        if (last == null) {
            return true;
        }
        if (next.type() == Type.ROCKET) {
            return last.type() != Type.ROCKET;
        }
        if (last.type() == Type.ROCKET) {
            return false;
        }
        if (next.type() == Type.BOMB && last.type() != Type.BOMB) {
            return true;
        }
        if (last.type() == Type.BOMB && next.type() != Type.BOMB) {
            return false;
        }
        if (next.type() != last.type()
                || next.chainLength() != last.chainLength()
                || next.cardCount() != last.cardCount()) {
            return false;
        }
        return next.mainRank() > last.mainRank();
    }

    /// 返回三张部分的点数。
    ///
    /// @param counts 各点数的张数
    /// @return 有三张的点数，没有则为 0
    private static int trioRank(int[] counts) {
        for (int r = 3; r <= 17; r++) {
            if (counts[r] == 3) {
                return r;
            }
        }
        return 0;
    }

    /// 判断所有有点数的牌是否都是相同张数。
    ///
    /// @param counts 各点数的张数
    /// @param expected 期望张数
    /// @return 全部符合返回 true
    private static boolean allCountsEqual(int[] counts, int expected) {
        for (int r = 3; r <= 17; r++) {
            if (counts[r] != 0 && counts[r] != expected) {
                return false;
            }
        }
        return true;
    }

    /// 识别飞机带翼：找出 k 组连续三张作为主体，剩余牌作为翅膀。
    ///
    /// @param counts 各点数的张数
    /// @param k 连续三张的组数
    /// @param pairWings 翅膀是否必须为对子
    /// @return 合法返回组合，否则为 null
    private static @Nullable Combo planeWithWings(int[] counts, int k, boolean pairWings) {
        for (int start = 3; start + k - 1 <= 14; start++) {
            int[] rest = counts.clone();
            boolean ok = true;
            for (int i = 0; i < k; i++) {
                if (rest[start + i] < 3) {
                    ok = false;
                    break;
                }
                rest[start + i] -= 3;
            }
            if (!ok) {
                continue;
            }
            int wingCards = 0;
            int wingPairs = 0;
            for (int r = 3; r <= 17; r++) {
                wingCards += rest[r];
                if (rest[r] == 2) {
                    wingPairs++;
                } else if (rest[r] != 0) {
                    wingPairs = -1;
                }
            }
            if (wingCards != (pairWings ? 2 * k : k)) {
                continue;
            }
            if (pairWings && wingPairs != k) {
                continue;
            }
            return new Combo(pairWings ? Type.PLANE_PAIR : Type.PLANE_SINGLE, start + k - 1, k, countsSum(counts));
        }
        return null;
    }

    /// 求总牌数。
    ///
    /// @param counts 各点数的张数
    /// @return 总牌数
    private static int countsSum(int[] counts) {
        int sum = 0;
        for (int r = 3; r <= 17; r++) {
            sum += counts[r];
        }
        return sum;
    }
}
