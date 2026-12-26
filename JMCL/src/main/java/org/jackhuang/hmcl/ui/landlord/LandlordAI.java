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
import java.util.List;

/// 单机斗地主的简单电脑玩家。
///
/// 策略刻意保持轻量：有好牌就叫地主；能压就用同牌型最小组合压，压不过时考虑炸弹与王炸，
/// 自由出牌时打最小单张。不会主动组顺子 / 飞机，主要供单人练手。
@NotNullByDefault
public final class LandlordAI {

    private LandlordAI() {
    }

    /// 是否叫地主。
    ///
    /// @param hand 手牌
    /// @return 建议叫返回 true
    public static boolean shouldBid(List<Integer> hand) {
        int[] counts = counts(hand);
        if (counts[16] == 1 && counts[17] == 1) {
            return true;
        }
        for (int r = 3; r <= 15; r++) {
            if (counts[r] == 4) {
                return true;
            }
        }
        return counts[15] + counts[16] + counts[17] >= 3;
    }

    /// 选择要打出的牌。
    ///
    /// @param hand 手牌
    /// @param last 桌面牌型，自由出牌时为 null
    /// @return 要出的牌，空列表表示不要
    public static List<Integer> choose(List<Integer> hand, LandlordCards.@Nullable Combo last) {
        if (last == null) {
            // 自由出牌：打点数最小的一张
            int lowest = hand.get(hand.size() - 1);
            return List.of(lowest);
        }

        int[] counts = counts(hand);
        List<Integer> candidate = switch (last.type()) {
            case SINGLE -> byRank(hand, counts, last.mainRank(), 1);
            case PAIR -> byRank(hand, counts, last.mainRank(), 2);
            case TRIO -> byRank(hand, counts, last.mainRank(), 3);
            case TRIO_SINGLE -> trioWithAttachment(hand, counts, last.mainRank(), 1);
            case TRIO_PAIR -> trioWithAttachment(hand, counts, last.mainRank(), 2);
            default -> List.of();
        };
        if (!candidate.isEmpty()) {
            return candidate;
        }

        // 同牌型压不过时尝试炸弹
        for (int r = 3; r <= 15; r++) {
            if (counts[r] == 4 && (last.type() != LandlordCards.Type.BOMB || r > last.mainRank())) {
                return take(hand, r, 4);
            }
        }
        // 王炸
        if (counts[16] == 1 && counts[17] == 1 && last.type() != LandlordCards.Type.ROCKET) {
            List<Integer> rocket = new ArrayList<>(2);
            rocket.addAll(take(hand, 16, 1));
            rocket.addAll(take(hand, 17, 1));
            return rocket;
        }
        return List.of();
    }

    /// 统计各点数的张数。
    ///
    /// @param hand 手牌
    /// @return 长度为 18 的数组
    private static int[] counts(List<Integer> hand) {
        int[] counts = new int[18];
        for (int card : hand) {
            counts[LandlordCards.rank(card)]++;
        }
        return counts;
    }

    /// 找同牌型中点数刚好大一级且张数满足的最小组合。
    ///
    /// @param hand 手牌
    /// @param counts 张数统计
    /// @param lastRank 桌面主点数
    /// @param size 需要的张数
    /// @return 组合，找不到返回空列表
    private static List<Integer> byRank(List<Integer> hand, int[] counts, int lastRank, int size) {
        for (int r = lastRank + 1; r <= 17; r++) {
            if (counts[r] >= size) {
                return take(hand, r, size);
            }
        }
        return List.of();
    }

    /// 三带一 / 三带二：用最小三张带最小散牌。
    ///
    /// @param hand 手牌
    /// @param counts 张数统计
    /// @param lastRank 桌面三张的点数
    /// @param attachmentSize 带的张数（1 或 2）
    /// @return 组合，找不到返回空列表
    private static List<Integer> trioWithAttachment(List<Integer> hand, int[] counts, int lastRank, int attachmentSize) {
        for (int r = lastRank + 1; r <= 15; r++) {
            if (counts[r] < 3) {
                continue;
            }
            for (int a = 3; a <= 17; a++) {
                if (a != r && counts[a] >= attachmentSize) {
                    List<Integer> result = new ArrayList<>(take(hand, r, 3));
                    result.addAll(take(hand, a, attachmentSize));
                    return result;
                }
            }
        }
        return List.of();
    }

    /// 从手牌中取出某点数的若干张。
    ///
    /// @param hand 手牌
    /// @param rank 点数
    /// @param size 张数
    /// @return 取出的牌
    private static List<Integer> take(List<Integer> hand, int rank, int size) {
        List<Integer> result = new ArrayList<>(size);
        for (int card : hand) {
            if (LandlordCards.rank(card) == rank && result.size() < size) {
                result.add(card);
            }
        }
        return result;
    }
}
