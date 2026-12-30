package com.hardwarestudio.gui;

import net.minecraft.client.gui.GuiGraphics;

final class EditorRendering {
    private EditorRendering() {
    }

    @SuppressWarnings("deprecation")
    static void draw(GuiGraphics graphics, Runnable render) {
        graphics.drawManaged(render);
    }
}
