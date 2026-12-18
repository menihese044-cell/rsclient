package dev.rsclient;

import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ClickableWidget;
import org.lwjgl.glfw.GLFW;

/**
 * Tata letak main menu: top bar (menu + info), panel Singleplayer/Multiplayer dengan tombol Play di kanan,
 * kartu profil di kiri bawah, dan karakter di tengah. Tombol vanilla diposisikan di bawah tombol Play dan
 * pill Options/Quit, jadi klik tetap ngejalanin aksi vanilla.
 */
public final class MenuExtras {
    private static boolean wasDown;
    private static float lookX, lookY;
    private static int tab;                      // 0 Singleplayer, 1 Multiplayer
    private static MinecraftClient cur;
    private static int accentNow, mxNow, myNow;
    private static boolean clickNow;

    public static void draw(Screen screen, DrawContext ctx, int mouseX, int mouseY, float delta) {
        MinecraftClient mc = MinecraftClient.getInstance();
        RsConfig cfg = RsConfig.get();
        if (!cfg.on("mainMenu")) return;
        cur = mc;
        int w = screen.width, h = screen.height;
        TextRenderer tr = mc.textRenderer;
        accentNow = HudStyle.accentColor(cfg);
        mxNow = mouseX;
        myNow = mouseY;
        boolean down = GLFW.glfwGetMouseButton(mc.getWindow().getHandle(), GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        clickNow = down && !wasDown;
        wasDown = down;

        int px = w - 210, py = h / 2 - 110;
        placeWidgets(screen, w, h, px, py);

        drawTopBar(ctx, tr, w);
        drawPlay(ctx, tr, px, py);
        drawProfile(ctx, tr, h);
        drawPills(ctx, tr, w, h);
        if (cfg.on("menuSkinPanel")) drawSkinPanel(ctx, tr, w, h);
    }

    /** Tombol vanilla diposisikan di atas kotak yang digambar, jadi klik kena ke sana. Sisanya disembunyiin. */
    private static void placeWidgets(Screen screen, int w, int h, int px, int py) {
        ClickableWidget sp = MainMenu.BTN[0], mp = MainMenu.BTN[1], op = MainMenu.BTN[2], qt = MainMenu.BTN[3];
        ClickableWidget active = tab == 0 ? sp : mp;
        ClickableWidget other = tab == 0 ? mp : sp;
        if (active != null) {
            active.visible = true;
            active.active = true;
            active.setX(px + 6);
            active.setY(py + 40);
            active.setWidth(178);
        }
        if (other != null) {
            other.visible = false;
            other.active = false;
        }
        if (op != null) {
            op.visible = true;
            op.active = true;
            op.setX(w - 180);
            op.setY(h - 34);
            op.setWidth(80);
        }
        if (qt != null) {
            qt.visible = true;
            qt.active = true;
            qt.setX(w - 92);
            qt.setY(h - 34);
            qt.setWidth(80);
        }
        for (ClickableWidget b : Screens.getButtons(screen)) {
            if (b != sp && b != mp && b != op && b != qt) {
                b.visible = false;
                b.active = false;
            }
        }
    }

    private static void drawTopBar(DrawContext ctx, TextRenderer tr, int w) {
        ctx.fill(0, 0, w, 22, 0xB8080810);
        ctx.fill(0, 21, w, 22, accentNow);
        Gfx.rrect(ctx, 8, 4, 18, 13, 3, accentNow);
        ctx.drawText(tr, "RS", 11, 7, 0xFF000000, false);
        ctx.drawText(tr, "CLIENT", 30, 7, 0xFFFFFFFF, true);

        String[] items = {"Modules", "Tema: " + Themes.current(), "Skin: " + SkinPreview.label()};
        int gap = 8, total = 0;
        for (String s : items) total += tr.getWidth(s) + 14;
        total += gap * (items.length - 1);
        int x = w / 2 - total / 2;
        for (int i = 0; i < items.length; i++) {
            int iw = tr.getWidth(items[i]) + 14;
            boolean hov = Gfx.in(mxNow, myNow, x, 3, iw, 16);
            Gfx.rrect(ctx, x, 3, iw, 16, 5, Gfx.argb(hov ? 0x66 : 0x22, accentNow));
            ctx.drawText(tr, items[i], x + 7, 7, 0xFFFFFFFF, false);
            if (clickNow && hov) {
                if (i == 0) cur.execute(() -> cur.setScreen(new RsScreen()));
                else if (i == 1) Themes.next();
                else SkinPreview.cycle(1);
            }
            x += iw + gap;
        }
        String ver = "RS Client 0.3.21";
        ctx.drawText(tr, ver, w - tr.getWidth(ver) - 8, 7, 0xFF9A9AB0, false);
    }

    private static void drawPlay(DrawContext ctx, TextRenderer tr, int px, int py) {
        int pw = 190, ph = 112;
        Gfx.rrect(ctx, px, py, pw, ph, 8, Gfx.argb(0xA8, 0x080810));
        ctx.fill(px + 14, py, px + pw - 14, py + 1, accentNow);
        tabBtn(ctx, tr, px + 6, py + 8, 92, "Singleplayer", 0);
        tabBtn(ctx, tr, px + 100, py + 8, 84, "Multiplayer", 1);

        // kotak Play: tombol vanilla ada persis di bawahnya, jadi klik diteruskan ke sana
        int bx = px + 6, by = py + 40, bw = 178, bh = 20;
        boolean hov = Gfx.in(mxNow, myNow, bx, by, bw, bh);
        Gfx.rrect(ctx, bx, by, bw, bh, 6, Gfx.argb(hov ? 0xFF : 0xDD, accentNow));
        String label = tab == 0 ? "Play" : "Join";
        ctx.drawText(tr, label, bx + (bw - tr.getWidth(label)) / 2, by + 6, 0xFF000000, false);
        String info = tab == 0 ? "Dunia lokal, langsung main" : "Pilih server dari daftar";
        ctx.drawText(tr, info, px + 8, py + 70, 0xFF9A9AB0, false);
    }

    private static void tabBtn(DrawContext ctx, TextRenderer tr, int x, int y, int w, String label, int idx) {
        boolean sel = tab == idx;
        boolean hov = Gfx.in(mxNow, myNow, x, y, w, 20);
        Gfx.rrect(ctx, x, y, w, 20, 5, Gfx.argb(sel ? 0x66 : (hov ? 0x33 : 0x18), accentNow));
        ctx.drawText(tr, label, x + (w - tr.getWidth(label)) / 2, y + 6, sel ? 0xFFFFFFFF : 0xFFAAAAAA, false);
        if (clickNow && hov) tab = idx;
    }

    private static void drawProfile(DrawContext ctx, TextRenderer tr, int h) {
        int x = 16, y = h - 66, pw = 210, ph = 50;
        Gfx.rrect(ctx, x, y, pw, ph, 8, Gfx.argb(0xA8, 0x080810));
        SkinPreview.drawHead(ctx, x + 10, y + 9, 3);
        String name = cur.getSession().getUsername();
        ctx.drawText(tr, name, x + 44, y + 12, 0xFFFFFFFF, true);
        ctx.drawText(tr, "Akun aktif", x + 44, y + 26, 0xFF9A9AB0, false);
    }

    private static void drawPills(DrawContext ctx, TextRenderer tr, int w, int h) {
        pill(ctx, tr, w - 180, h - 34, 80, "Options", false);
        pill(ctx, tr, w - 92, h - 34, 80, "Quit", true);
    }

    private static void pill(DrawContext ctx, TextRenderer tr, int x, int y, int w, String label, boolean danger) {
        boolean hov = Gfx.in(mxNow, myNow, x, y, w, 20);
        int col = danger ? (hov ? 0xCCFF5252 : 0x66FF5252) : Gfx.argb(hov ? 0x88 : 0x44, accentNow);
        if (danger) Gfx.rrect(ctx, x, y, w, 20, 6, col);
        else Gfx.rrect(ctx, x, y, w, 20, 6, col);
        ctx.drawText(tr, label, x + (w - tr.getWidth(label)) / 2, y + 6, 0xFFFFFFFF, false);
    }

    private static void drawSkinPanel(DrawContext ctx, TextRenderer tr, int w, int h) {
        int px = w / 2 - 10, py = h / 2 - 118, pw = 164, ph = 236;
        int k = 6;
        int cx = px + pw / 2;
        int topY = py + 34;
        // arah pandang: kepala dan mata ikut mouse, pelan-pelan
        float tx = clamp((mxNow - cx) / 140f);
        float ty = clamp((myNow - (topY + 24)) / 140f);
        lookX += (tx - lookX) * 0.18f;
        lookY += (ty - lookY) * 0.18f;

        Gfx.rrect(ctx, px, py, pw, ph, 8, Gfx.argb(0xA8, 0x080810));
        ctx.fill(px + 14, py, px + pw - 14, py + 1, accentNow);
        ctx.drawText(tr, "KARAKTER", px + 12, py + 10, 0xFFFFFFFF, true);
        SkinPreview.draw(ctx, cx, topY, k, lookX, lookY);

        int by = py + ph - 30;
        boolean hovL = Gfx.in(mxNow, myNow, px + 10, by, 26, 18);
        boolean hovR = Gfx.in(mxNow, myNow, px + pw - 36, by, 26, 18);
        Gfx.rrect(ctx, px + 10, by, 26, 18, 5, Gfx.argb(hovL ? 0x80 : 0x40, accentNow));
        Gfx.rrect(ctx, px + pw - 36, by, 26, 18, 5, Gfx.argb(hovR ? 0x80 : 0x40, accentNow));
        ctx.drawText(tr, "<", px + 19, by + 5, 0xFFFFFFFF, false);
        ctx.drawText(tr, ">", px + pw - 29, by + 5, 0xFFFFFFFF, false);
        String name = SkinPreview.label();
        ctx.drawText(tr, Gfx.fit(tr, name, pw - 90), px + 44, by + 5, 0xFFFFFFFF, false);
        if (clickNow && hovL) SkinPreview.cycle(-1);
        if (clickNow && hovR) SkinPreview.cycle(1);
    }

    private static float clamp(float v) {
        return Math.max(-1f, Math.min(1f, v));
    }

    private MenuExtras() {}
}
