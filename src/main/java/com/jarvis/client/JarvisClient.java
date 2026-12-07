package com.jarvis.client;

import com.jarvis.client.hud.DropScan;
import com.jarvis.client.hud.JarvisHud;
import com.jarvis.client.hud.PerimeterScan;
import com.jarvis.client.hud.XRay;
import com.jarvis.item.JarvisGlassesItem;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

public class JarvisClient implements ClientModInitializer {
    public static KeyBinding toggleKey;
    public static KeyBinding xrayKey;
    public static KeyBinding scanKey;
    public static boolean hudEnabled = true;

    @Override
    public void onInitializeClient() {
        toggleKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.jarvis.toggle_hud",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_H,
                "category.jarvis"
        ));
        xrayKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.jarvis.toggle_xray",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_X,
                "category.jarvis"
        ));

        scanKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.jarvis.scan",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_B,
                "category.jarvis"
        ));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (toggleKey.wasPressed()) {
                hudEnabled = !hudEnabled;
                if (client.player != null) {
                    client.player.sendMessage(
                            Text.literal("J.A.R.V.I.S HUD " + (hudEnabled ? "ONLINE" : "OFFLINE")), true);
                }
            }

            while (xrayKey.wasPressed()) {
                if (client.player == null) continue;
                if (!JarvisGlassesItem.isWearing(client.player)) {
                    client.player.sendMessage(Text.literal("Wear the J.A.R.V.I.S glasses to use X-ray"), true);
                } else {
                    XRay.enabled = !XRay.enabled;
                    client.player.sendMessage(
                            Text.literal("J.A.R.V.I.S X-RAY " + (XRay.enabled ? "ONLINE" : "OFFLINE")), true);
                }
            }

            while (scanKey.wasPressed()) {
                if (client.player == null) continue;
                if (!JarvisGlassesItem.isWearing(client.player)) {
                    client.player.sendMessage(Text.literal("Wear the J.A.R.V.I.S glasses to scan"), true);
                } else {
                    PerimeterScan.start(client);
                }
            }

            // X-ray switches off by itself when the glasses come off
            if (XRay.enabled && (client.player == null || !JarvisGlassesItem.isWearing(client.player))) {
                XRay.enabled = false;
            }

            XRay.tick(client);
            PerimeterScan.tick(client);
            DropScan.tick(client);
            JarvisHud.tick(client);
        });

        HudRenderCallback.EVENT.register(JarvisHud::render);
        WorldRenderEvents.LAST.register(context -> {
            XRay.render(context);
            PerimeterScan.render(context);
            DropScan.render(context);
        });
    }
}
