package dev.rsclient;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class RsClientMod implements ClientModInitializer {
    public static final String ID = "rsclient";
    public static final Logger LOG = LoggerFactory.getLogger("RS Client");

    public static KeyBinding openGui;
    public static KeyBinding zoomKey;
    public static KeyBinding companionKey;

    @Override
    public void onInitializeClient() {
        RsConfig.load();
        MainMenu.register();

        KeyBinding.Category cat = KeyBinding.Category.create(Identifier.of(ID, "main"));
        openGui = KeyBindingHelper.registerKeyBinding(
                new KeyBinding("key.rsclient.gui", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_F9, cat));
        companionKey = KeyBindingHelper.registerKeyBinding(
                new KeyBinding("key.rsclient.companion", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_K, cat));
        zoomKey = KeyBindingHelper.registerKeyBinding(
                new KeyBinding("key.rsclient.zoom", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_C, cat));

        HudElementRegistry.addLast(Identifier.of(ID, "hud"), RsHud::render);
        HudElementRegistry.addLast(Identifier.of(ID, "combat"), Combat::render);
        HudElementRegistry.addLast(Identifier.of(ID, "companion"), Companion::render);
        // Crosshair vanilla diganti kalau Custom Crosshair ON, kalau OFF tetap vanilla.
        HudElementRegistry.replaceElement(VanillaHudElements.CROSSHAIR, original -> (ctx, tc) -> {
            if (RsConfig.get().on("crosshair")) Combat.renderCrosshair(ctx);
            else original.render(ctx, tc);
        });

        ClientTickEvents.END_CLIENT_TICK.register(Features::tick);
        ClientTickEvents.END_CLIENT_TICK.register(Combat::tick);
        ClientTickEvents.END_CLIENT_TICK.register(Companion::tick);
        ClientTickEvents.END_CLIENT_TICK.register(TimeChanger::tick);

        LOG.info("RS Client 0.3.15 loaded. Tekan F9!");
    }
}
