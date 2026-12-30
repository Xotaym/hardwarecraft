package com.hardwarestudio;

import com.hardwarestudio.gui.MainDashboardScreen;
import com.hardwarestudio.gui.SerialMonitorScreen;
import com.hardwarestudio.tasks.BuildJob;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class HardwareStudioClient implements ClientModInitializer {
    public static final Logger LOGGER = LoggerFactory.getLogger("hardwarestudio");

    @Override
    public void onInitializeClient() {
        Studio studio = new Studio(FabricLoader.getInstance().getConfigDir(), FabricLoader.getInstance().getGameDir());
        KeyMapping openKey = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.hardwarestudio.open",
                InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F8, "key.categories.hardwarestudio"));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (openKey.consumeClick()) {
                if (client.screen == null) {
                    studio.refresh();
                    client.setScreen(new MainDashboardScreen(studio));
                }
            }
            BuildJob completed = studio.job();
            if (studio.takeAutoSerial(completed)) {
                client.setScreen(new SerialMonitorScreen(studio, client.screen, completed));
            }
        });
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> studio.shutdown());
    }
}
