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

import java.util.List;
import java.util.Random;
import java.util.function.Consumer;

/// 挑战模式的计时与计分状态。
///
/// 题目序列由联机开始时共享的随机种子决定，因此房间内所有玩家会面对完全相同的题目顺序。
@NotNullByDefault
public final class CraftSession {

    /// 可挑战的配方列表，顺序固定。
    private final List<CraftRecipe> targets = CraftRecipes.challengeTargets();

    /// 挑战总时长（秒）。
    private final int durationSeconds;

    /// 按种子生成的随机数，用于抽取题目。
    private Random random = new Random(0);

    /// 剩余时间（秒）。
    private int remainingSeconds;

    /// 当前得分。
    private int score;

    /// 已完成题目数量。
    private int completed;

    /// 当前题目。
    private @Nullable CraftRecipe target;

    /// 是否正在挑战。
    private boolean running;

    /// 状态变化时的回调。
    private Consumer<CraftSession> listener = session -> {
    };

    /// 创建一个挑战会话。
    ///
    /// @param durationSeconds 挑战总时长（秒）
    public CraftSession(int durationSeconds) {
        this.durationSeconds = Math.max(10, durationSeconds);
        this.remainingSeconds = this.durationSeconds;
    }

    /// 设置状态变化回调。
    ///
    /// @param listener 回调，会在换题、得分或结束时触发
    public void setListener(Consumer<CraftSession> listener) {
        this.listener = listener;
    }

    /// 使用指定种子开始挑战，联机房间会共享同一个种子。
    ///
    /// @param seed 随机种子
    public void start(long seed) {
        random = new Random(seed);
        remainingSeconds = durationSeconds;
        score = 0;
        completed = 0;
        running = true;
        target = null;
        nextTarget();
        listener.accept(this);
    }

    /// 推进一秒；时间耗尽时结束挑战。
    public void tick() {
        if (!running) {
            return;
        }
        remainingSeconds--;
        if (remainingSeconds <= 0) {
            remainingSeconds = 0;
            running = false;
        }
        listener.accept(this);
    }

    /// 玩家成功合成一件物品时调用。
    ///
    /// @param crafted 合成出的物品
    /// @return 是否命中了当前题目
    public boolean complete(CraftItem crafted) {
        if (!running || target == null || !target.result().id().equals(crafted.id())) {
            return false;
        }
        score += 10;
        completed++;
        nextTarget();
        listener.accept(this);
        return true;
    }

    /// 抽取下一道题目，并避免连续两次出现同一题。
    private void nextTarget() {
        if (targets.isEmpty()) {
            target = null;
            return;
        }
        CraftRecipe next = targets.get(random.nextInt(targets.size()));
        if (target != null && targets.size() > 1 && next.result().id().equals(target.result().id())) {
            next = targets.get((targets.indexOf(next) + 1) % targets.size());
        }
        target = next;
    }

    /// 返回是否正在挑战。
    ///
    /// @return 是否正在挑战
    public boolean isRunning() {
        return running;
    }

    /// 返回剩余秒数。
    ///
    /// @return 剩余秒数
    public int remainingSeconds() {
        return remainingSeconds;
    }

    /// 返回挑战总时长。
    ///
    /// @return 总时长（秒）
    public int durationSeconds() {
        return durationSeconds;
    }

    /// 返回当前得分。
    ///
    /// @return 当前得分
    public int score() {
        return score;
    }

    /// 返回已完成题目数量。
    ///
    /// @return 已完成数量
    public int completed() {
        return completed;
    }

    /// 返回当前题目。
    ///
    /// @return 当前题目，没有题目时为 `null`
    public @Nullable CraftRecipe target() {
        return target;
    }
}
