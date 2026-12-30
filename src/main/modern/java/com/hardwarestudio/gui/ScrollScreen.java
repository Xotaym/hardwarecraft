package com.hardwarestudio.gui;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

abstract class ScrollScreen extends Screen {
    ScrollScreen(Component title) {
        super(title);
    }

    @Override
    public final boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        return scroll(mouseX, mouseY, scrollX, scrollY);
    }

    protected boolean scroll(double mouseX, double mouseY, double scrollX, double scrollY) {
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }
}
