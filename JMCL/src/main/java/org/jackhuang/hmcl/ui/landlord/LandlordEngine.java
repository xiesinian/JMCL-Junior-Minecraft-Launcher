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
import org.jetbrains.annotations.UnmodifiableView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/// 斗地主对局引擎（纯逻辑，不含 UI）。
///
/// 规则采用简化版：三人各 17 张、留 3 张底牌；轮流叫地主一次，最后一个叫的成为地主，
/// 都无人叫则换一副新牌重新发牌。地主拿底牌并先出牌，任意一方先出完即结束：
/// 地主先出完则地主胜，否则农民胜。
///
/// 联机时所有端用同一种子创建引擎，再按相同顺序应用 `BID` / `PLAY` / `PASS` 事件，
/// 因此各端状态天然一致，无需额外同步。
@NotNullByDefault
public final class LandlordEngine {

    /// 对局阶段。
    public enum Phase {
        /// 叫地主阶段。
        BIDDING,
        /// 出牌阶段。
        PLAYING,
        /// 已结束。
        FINISHED
    }

    /// 三家的手牌。
    private final List<List<Integer>> hands = new ArrayList<>(3);

    /// 三张底牌。
    private final List<Integer> bottom = new ArrayList<>(3);

    /// 初始种子，流局重发时递增。
    private long seed;

    /// 当前阶段。
    private Phase phase = Phase.BIDDING;

    /// 地主座位，未定前为 -1。
    private int landlord = -1;

    /// 当前行动方座位。
    private int turn;

    /// 已叫牌人数。
    private int bidCount;

    /// 桌面上最后一手牌，自由出牌时为 null。
    private LandlordCards.@Nullable Combo lastCombo;

    /// 最后一手牌的玩家座位。
    private int lastPlayer = -1;

    /// 最后一手牌的具体牌面，供界面展示。
    private List<Integer> lastCards = List.of();

    /// 连续不要的次数。
    private int passes;

    /// 获胜者座位，未结束时为 -1。
    private int winner = -1;

    private LandlordEngine(long seed) {
        for (int i = 0; i < 3; i++) {
            hands.add(new ArrayList<>());
        }
        deal(seed);
    }

    /// 用指定种子开一局。
    ///
    /// @param seed 发牌随机种子
    /// @return 新对局
    public static LandlordEngine create(long seed) {
        return new LandlordEngine(seed);
    }

    /// 发牌：洗牌后三家各 17 张，留 3 张底牌。
    ///
    /// @param dealSeed 本副牌的种子
    private void deal(long dealSeed) {
        this.seed = dealSeed;
        List<Integer> deck = LandlordCards.newDeck();
        Collections.shuffle(deck, new Random(dealSeed));
        for (List<Integer> hand : hands) {
            hand.clear();
        }
        bottom.clear();
        for (int i = 0; i < 51; i++) {
            hands.get(i % 3).add(deck.get(i));
        }
        bottom.addAll(deck.subList(51, 54));
        for (int seat = 0; seat < 3; seat++) {
            hands.set(seat, LandlordCards.sorted(hands.get(seat)));
        }
        phase = Phase.BIDDING;
        landlord = -1;
        turn = 0;
        bidCount = 0;
        lastCombo = null;
        lastPlayer = -1;
        lastCards = List.of();
        passes = 0;
        winner = -1;
    }

    /// 当前阶段。
    ///
    /// @return 阶段
    public Phase phase() {
        return phase;
    }

    /// 地主座位。
    ///
    /// @return 0–2，未定前为 -1
    public int landlord() {
        return landlord;
    }

    /// 当前行动方座位。
    ///
    /// @return 0–2
    public int turn() {
        return turn;
    }

    /// 获胜者座位。
    ///
    /// @return 0–2，未结束时为 -1
    public int winner() {
        return winner;
    }

    /// 地主是否获胜。
    ///
    /// @return 地主先出完返回 true
    public boolean landlordWon() {
        return winner >= 0 && winner == landlord;
    }

    /// 查看某家手牌（只读视图）。
    ///
    /// @param seat 座位
    /// @return 手牌
    public @UnmodifiableView List<Integer> hand(int seat) {
        return Collections.unmodifiableList(hands.get(seat));
    }

    /// 查看底牌（只读视图）。
    ///
    /// @return 三张底牌
    public @UnmodifiableView List<Integer> bottom() {
        return Collections.unmodifiableList(bottom);
    }

    /// 桌面上最后一手牌。
    ///
    /// @return 牌型，自由出牌时为 null
    public LandlordCards.@Nullable Combo lastCombo() {
        return lastCombo;
    }

    /// 最后一手牌的玩家。
    ///
    /// @return 座位，无牌时为 -1
    public int lastPlayer() {
        return lastPlayer;
    }

    /// 最后一手牌的具体牌面（只读）。
    ///
    /// @return 牌列表，无牌时为空
    public List<Integer> lastCards() {
        return lastCards;
    }

    /// 叫地主。
    ///
    /// @param seat 座位
    /// @param call 是否叫
    public void bid(int seat, boolean call) {
        if (phase != Phase.BIDDING || turn != seat) {
            return;
        }
        if (call) {
            // 简化规则：最后一个叫的成为地主
            landlord = seat;
        }
        bidCount++;
        if (bidCount < 3) {
            turn = (turn + 1) % 3;
            return;
        }
        if (landlord < 0) {
            // 无人叫地主，换一副新牌重来
            deal(seed + 1);
            return;
        }
        hands.get(landlord).addAll(bottom);
        hands.set(landlord, LandlordCards.sorted(hands.get(landlord)));
        phase = Phase.PLAYING;
        turn = landlord;
    }

    /// 出牌。
    ///
    /// @param seat 座位
    /// @param cards 要出的牌
    /// @return 出错时返回 i18n 键，成功返回 null
    public @Nullable String play(int seat, List<Integer> cards) {
        if (phase != Phase.PLAYING || turn != seat) {
            return "landlord.error.turn";
        }
        List<Integer> hand = hands.get(seat);
        if (!hand.containsAll(cards)) {
            return "landlord.error.cards";
        }
        LandlordCards.Combo combo = LandlordCards.parse(cards);
        if (combo == null) {
            return "landlord.error.combo";
        }
        if (lastCombo != null && lastPlayer != seat && !LandlordCards.beats(combo, lastCombo)) {
            return "landlord.error.beat";
        }
        hand.removeAll(cards);
        lastCombo = combo;
        lastPlayer = seat;
        lastCards = List.copyOf(cards);
        passes = 0;
        if (hand.isEmpty()) {
            phase = Phase.FINISHED;
            winner = seat;
        } else {
            turn = (turn + 1) % 3;
        }
        return null;
    }

    /// 不要。
    ///
    /// @param seat 座位
    /// @return 出错时返回 i18n 键，成功返回 null
    public @Nullable String pass(int seat) {
        if (phase != Phase.PLAYING || turn != seat) {
            return "landlord.error.turn";
        }
        if (lastCombo == null || lastPlayer == seat) {
            return "landlord.error.pass";
        }
        passes++;
        turn = (turn + 1) % 3;
        if (passes >= 2) {
            // 两家都不要，下家自由出牌
            passes = 0;
            lastCombo = null;
            lastPlayer = -1;
            lastCards = List.of();
        }
        return null;
    }
}
