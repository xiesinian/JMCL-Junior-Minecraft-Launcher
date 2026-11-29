/*
 * Hello Minecraft! Launcher
 * Copyright (C) 2020  huangyuhui <huanghongxun2008@126.com> and contributors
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
package org.jackhuang.hmcl.ui.decorator;

import javafx.beans.binding.Bindings;
import javafx.scene.Node;
import javafx.scene.control.Control;
import javafx.scene.control.Skin;
import javafx.scene.control.SkinBase;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.jackhuang.hmcl.ui.FXUtils;

public class DecoratorAnimatedPage extends Control {

    protected final VBox top = new VBox();
    protected final VBox left = new VBox();
    protected final StackPane center = new StackPane();

    {
        getStyleClass().add("gray-background");
    }

    protected void setTop(Node... children) {
        top.getChildren().setAll(children);
    }

    protected void setLeft(Node... children) {
        left.getChildren().setAll(children);
    }

    protected void setCenter(Node... children) {
        center.getChildren().setAll(children);
    }

    public VBox getTop() {
        return top;
    }

    public VBox getLeft() {
        return left;
    }

    public StackPane getCenter() {
        return center;
    }

    @Override
    protected Skin<?> createDefaultSkin() {
        return new DecoratorAnimatedPageSkin<>(this);
    }

    public static class DecoratorAnimatedPageSkin<T extends DecoratorAnimatedPage> extends SkinBase<T> {

        protected DecoratorAnimatedPageSkin(T control) {
            super(control);

            BorderPane pane = new BorderPane();
            pane.setTop(control.top);
            pane.setLeft(control.left);
            FXUtils.setLimitWidth(control.left, 200);
            pane.setCenter(control.center);
            getChildren().setAll(pane);

            // An empty top bar or sidebar must not reserve layout space, so that the PCL style layout keeps the
            // navigation bar on top and the default layout keeps the sidebar on the left.
            control.top.managedProperty().bind(Bindings.isNotEmpty(control.top.getChildren()));
            control.left.managedProperty().bind(Bindings.isNotEmpty(control.left.getChildren()));
        }

        protected void setTop(Node... children) {
            getSkinnable().setTop(children);
        }

        protected void setLeft(Node... children) {
            getSkinnable().setLeft(children);
        }

        protected void setCenter(Node... children) {
            getSkinnable().setCenter(children);
        }

    }

}
