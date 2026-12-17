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

        updateTint();
        int top = BTNS.get(0).getY() - 34;
        int cx0 = 10, cy0 = top - 6, cw = 182, ch = h - 12 - cy0;
        int hi = Gfx.mix(0xFF000000 | tintCol(1.7f), 0xFFFFFFFF, 0.30f);

        // bayangan lembut + kartu kaca
        Gfx.rrect(ctx, cx0 - 3, cy0 - 3, cw + 6, ch + 6, 12, Gfx.argb(0x20, 0x000000));
        Gfx.rrect(ctx, cx0, cy0, cw, ch, 9, Gfx.argb(0x9A, tintCol(0.26f)));
        Gfx.rrect(ctx, cx0 + 12, cy0 + 1, cw - 24, 2, 1, Gfx.argb(0xB0, hi));

        ctx.drawText(tr, Text.literal("RS CLIENT").formatted(Formatting.BOLD), 22, top + 6, 0xFFFFFFFF, true);
        ctx.drawText(tr, "Beta 0.3.11", 22, top + 18, hi, false);

        for (int i = 0; i < 4; i++) {
            ClickableWidget b = BTNS.get(i);
            int x = b.getX(), y = b.getY(), bw = b.getWidth(), bh = b.getHeight();
            HOV[i] += ((b.isHovered() ? 1f : 0f) - HOV[i]) * 0.25f;
            int normal = Gfx.argb(0x66, tintCol(0.15f));
            int hover = Gfx.argb(0xC8, Gfx.mix(0xFF000000 | tintCol(1.3f), 0xFFFFFFFF, 0.22f) & 0xFFFFFF);
            Gfx.rrect(ctx, x, y, bw, bh, 6, Gfx.mix(normal, hover, HOV[i]));
            if (HOV[i] > 0.05f) Gfx.rrect(ctx, x + 5, y + 5, 2, bh - 10, 1, Gfx.argb((int) (255 * HOV[i]), accent));
            int tx = x + 13 + Math.round(HOV[i] * 2);
            if (i == 3) { // tombol Quit: badge RS
                Gfx.rrect(ctx, x + 8, y + 4, 16, 12, 3, accent);
                ctx.drawText(tr, "RS", x + 11, y + 6, 0xFF000000, false);
                tx = x + 31;
            }
            ctx.drawText(tr, b.getMessage(), tx, y + (bh - 8) / 2, 0xFFFFFFFF, true);
        }
    }

    // ---- warna kaca = rata-rata warna video di area tombol (halus, nggak kedip) ----
    private static final float[] HOV = new float[4];
    private static float tr0 = -1, tg0, tb0;

    private static void updateTint() {
        int t = MenuVideo.tint();
        float r, g, b;
        if (t < 0) { r = 70; g = 46; b = 100; }
        else { r = (t >> 16) & 255; g = (t >> 8) & 255; b = t & 255; }
        if (tr0 < 0) { tr0 = r; tg0 = g; tb0 = b; }
        tr0 += (r - tr0) * 0.05f; tg0 += (g - tg0) * 0.05f; tb0 += (b - tb0) * 0.05f;
    }

    private static int tintCol(float m) {
        return ((int) Math.min(255, tr0 * m) << 16) | ((int) Math.min(255, tg0 * m) << 8) | (int) Math.min(255, tb0 * m);
    }

    private MainMenu() {}
}
