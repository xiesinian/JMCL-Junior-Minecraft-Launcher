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
import org.jackhuang.hmcl.util.i18n.I18n;
import org.jetbrains.annotations.NotNullByDefault;

/// 模拟工作台中的一件物品。
///
/// 物品没有贴图，使用底色与一到两个字符的图形符号来表示，颜色尽量贴近 Minecraft 原版材质。
///
/// @param id 物品的唯一标识，例如 `oak_planks`
/// @param nameZh 中文名称
/// @param nameEn 英文名称
/// @param color 物品在格子里显示的底色
/// @param glyph 显示在格子中央的短符号
@NotNullByDefault
public record CraftItem(String id, String nameZh, String nameEn, Color color, String glyph) {

    /// 返回当前界面语言下应显示的名称。
    ///
    /// @return 中文界面返回中文名称，其他界面返回英文名称
    public String displayName() {
        return I18n.isUseChinese() ? nameZh : nameEn;
    }
}
