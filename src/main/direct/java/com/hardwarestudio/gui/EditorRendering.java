package com.hardwarestudio.gui;

import net.minecraft.client.gui.GuiGraphics;

final class EditorRendering {
    private EditorRendering() {
    }

    static void draw(GuiGraphics graphics, Runnable render) {
        render.run();
    }
}
