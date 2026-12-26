package dev.rsclient;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import org.lwjgl.glfw.GLFW;

/** Tombol kecil "RS Client" di pojok kanan bawah main menu vanilla. Klik = buka menu RS (F9). */
public final class MenuButton {
    private static Screen current;
    private static boolean wasDown;

    public static void register() {
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            if (!(screen instanceof TitleScreen)) return;
            if (current != screen) {
                current = screen;
                ScreenEvents.afterRender(screen).register(MenuButton::draw);
            }
        });
    }

    private static void draw(Screen screen, DrawContext ctx, int mouseX, int mouseY, float delta) {
        MinecraftClient mc = MinecraftClient.getInstance();
        int x = screen.width - 96, y = screen.height - 26, bw = 88, bh = 20;
        boolean hov = Gfx.in(mouseX, mouseY, x, y, bw, bh);
        int accent = HudStyle.accentColor(RsConfig.get());
        Gfx.rrect(ctx, x, y, bw, bh, 6, Gfx.argb(hov ? 0xCC : 0x88, 0x080810));
        Gfx.rrect(ctx, x, y + bh - 2, bw, 2, 1, accent);
        ctx.drawText(mc.textRenderer, "RS Client", x + 14, y + 5, 0xFFFFFFFF, false);
        boolean down = GLFW.glfwGetMouseButton(mc.getWindow().getHandle(), GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        if (down && !wasDown && hov) mc.execute(() -> mc.setScreen(new RsScreen(screen)));
        wasDown = down;
    }

    private MenuButton() {}
}
