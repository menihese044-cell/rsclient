package dev.rsclient;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.ArrayList;
import java.util.List;

/**
 * Main Menu custom TANPA mixin: tombol vanilla (aksinya sudah benar) digeser ke kiri-bawah, sisanya
 * disembunyiin, lalu digambar ulang. Kalau salah satu dari 4 tombol nggak ketemu, menu vanilla
 * dibiarkan utuh (anti kehilangan tombol Quit). Kalau ada frame video, video menutupi layar.
 */
public final class MainMenu {
    private static final String[] KEYS = {"menu.singleplayer", "menu.multiplayer", "menu.options", "menu.quit"};
    private static final List<ClickableWidget> BTNS = new ArrayList<>();
    private static Screen current;

    public static void register() {
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            if (!(screen instanceof TitleScreen) || !RsConfig.get().on("mainMenu")) return;
            layout(screen, scaledHeight);
            if (BTNS.size() == 4 && RsConfig.get().on("menuVideo")) MenuVideo.start();
            if (current != screen) {
                current = screen;
                ScreenEvents.afterRender(screen).register(MainMenu::draw);
                ScreenEvents.remove(screen).register(s -> MenuVideo.stop());
            }
        });
    }

    private static void layout(Screen screen, int h) {
        BTNS.clear();
        List<String> wanted = new ArrayList<>();
        for (String k : KEYS) wanted.add(Text.translatable(k).getString());

        ClickableWidget[] found = new ClickableWidget[4];
        for (ClickableWidget b : Screens.getButtons(screen)) {
            int idx = wanted.indexOf(b.getMessage().getString());
            if (idx >= 0 && found[idx] == null) found[idx] = b;
        }
        for (ClickableWidget f : found) if (f == null) return; // aman: biarin vanilla

        for (ClickableWidget b : Screens.getButtons(screen)) {
            boolean keep = false;
            for (ClickableWidget f : found) if (f == b) keep = true;
            if (!keep) { b.visible = false; b.active = false; }
        }
        for (int i = 0; i < 4; i++) {
            found[i].setX(20);
            found[i].setY(h - 40 - (3 - i) * 26);
            found[i].setWidth(150);
            BTNS.add(found[i]);
        }
    }

    private static void draw(Screen screen, DrawContext ctx, int mouseX, int mouseY, float delta) {
        if (BTNS.size() != 4) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        TextRenderer tr = mc.textRenderer;
        RsConfig cfg = RsConfig.get();
        int accent = HudStyle.accentColor(cfg);
        int w = screen.width, h = screen.height;

        boolean video = cfg.on("menuVideo") && MenuVideo.draw(ctx, w, h);
        if (video) {
            ctx.fill(0, 0, w, h, Gfx.argb((int) (cfg.val("menuDim") * 2.55), 0x000000));
            // gradasi gelap di kiri biar tombol selalu jelas
            for (int i = 0; i < 6; i++) ctx.fill(0, 0, 60 + i * 30, h, Gfx.argb(0x10, 0x000000));
            // logo RS besar (skala 3x)
            var m = ctx.getMatrices();
            m.pushMatrix();
            m.translate(22f, 22f);
            m.scale(3f, 3f);
            ctx.drawText(tr, Text.literal("RS CLIENT").formatted(Formatting.BOLD), 0, 0, 0xFFFFFFFF, true);
            m.popMatrix();
            ctx.fill(22, 54, 22 + 70, 56, accent);
        }

        int top = BTNS.get(0).getY() - 34;
        ctx.fill(0, top, 190, h, 0x99000000);
        ctx.fill(0, top, 190, top + 2, accent);
        ctx.drawText(tr, Text.literal("RS CLIENT").formatted(Formatting.BOLD), 20, top + 8, 0xFFFFFFFF, true);
        ctx.drawText(tr, "Beta 0.3.3", 20, top + 20, accent, false);

        for (int i = 0; i < 4; i++) {
            ClickableWidget b = BTNS.get(i);
            int x = b.getX(), y = b.getY(), bw = b.getWidth(), bh = b.getHeight();
            boolean hov = b.isHovered();
            ctx.fill(x, y, x + bw, y + bh, hov ? 0xF02A1F44 : 0xE00B0B10);
            ctx.fill(x, y, x + 2, y + bh, hov ? accent : 0xFF3A3A44);
            int tx = x + 10;
            if (i == 3) { // tombol Quit: badge RS
                ctx.fill(x + 8, y + 4, x + 24, y + 16, accent);
                ctx.drawText(tr, "RS", x + 11, y + 6, 0xFF000000, false);
                tx = x + 30;
            }
            ctx.drawText(tr, b.getMessage(), tx, y + (bh - 8) / 2, 0xFFFFFFFF, true);
        }
    }

    private MainMenu() {}
}
