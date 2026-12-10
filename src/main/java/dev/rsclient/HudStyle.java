package dev.rsclient;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;

/** Gaya HUD global (warna aksen, background, teks, skala) + transform posisi/skala per grup. */
public final class HudStyle {
    private static final int[] PRESETS = {0xFFB388FF, 0xFF4DD0E1, 0xFFFF5252, 0xFF69F0AE, 0xFFFFFFFF, 0xFFFFD54F};

    public static int accent = PRESETS[0];
    public static int textColor = 0xFFFFFFFF;
    public static int bgFill = 0x70000000;
    public static int bgStyle = 0;
    public static boolean shadow = true, bar = true;
    public static float scale = 1f;

    public static int accentColor(RsConfig c) {
        int p = (int) c.val("accentPreset");
        if (p >= 0 && p < PRESETS.length) return PRESETS[p];
        return 0xFF000000 | (((int) c.val("accentR") & 255) << 16)
                | (((int) c.val("accentG") & 255) << 8) | ((int) c.val("accentB") & 255);
    }

    /** Dipanggil sekali per frame sebelum gambar HUD/GUI. */
    public static void refresh() {
        RsConfig c = RsConfig.get();
        accent = accentColor(c);
        int tp = (int) c.val("hudTextColor");
        textColor = tp == 1 ? 0xFFCCCCCC : (tp == 2 ? accent : 0xFFFFFFFF);
        bgStyle = (int) c.val("hudBgStyle");
        int a = ((int) (c.val("hudOpacity") * 2.55)) & 0xFF;
        if (bgStyle == 0) bgFill = a << 24;
        else if (bgStyle == 1) bgFill = Gfx.argb((int) (a * 0.7), 0x1A1A26);
        else bgFill = 0;
        shadow = c.on("hudShadow");
        bar = c.on("hudBar");
        scale = (float) (c.val("hudScale") / 100.0);
    }

    public static int keyBg() { return bgStyle == 2 ? 0x30000000 : bgFill; }

    public static void panel(DrawContext ctx, int x, int y, int w, int h) {
        if (bgStyle != 2) ctx.fill(x, y, x + w, y + h, bgFill);
        if (bgStyle == 1) {
            int bc = 0x38FFFFFF;
            ctx.fill(x, y, x + w, y + 1, bc);
            ctx.fill(x, y + h - 1, x + w, y + h, bc);
            ctx.fill(x, y, x + 1, y + h, bc);
            ctx.fill(x + w - 1, y, x + w, y + h, bc);
        }
        if (bar) ctx.fill(x, y, x + 2, y + h, accent);
    }

    public static void drawText(DrawContext ctx, TextRenderer tr, String s, int x, int y) {
        ctx.drawText(tr, s, x, y, textColor, shadow);
    }

    /** Mulai grup: geser + skala sesuai setelan. Return true kalau transform dipasang (wajib end()). */
    public static boolean begin(DrawContext ctx, String id) {
        HudLayout.G g = HudLayout.get(id);
        if (g == null) return false;
        RsConfig c = RsConfig.get();
        float ox = (float) c.val(g.kx), oy = (float) c.val(g.ky);
        if (scale == 1f && ox == 0f && oy == 0f) return false;
        double[] tl = HudLayout.topLeft(id, ctx.getScaledWindowWidth(), ctx.getScaledWindowHeight());
        float px = (float) (tl[0] + g.fx * g.w), py = (float) (tl[1] + g.fy * g.h);
        var m = ctx.getMatrices();
        m.pushMatrix();
        m.translate(px + ox, py + oy);
        m.scale(scale, scale);
        m.translate(-px, -py);
        return true;
    }

    public static void end(DrawContext ctx, boolean pushed) {
        if (pushed) ctx.getMatrices().popMatrix();
    }

    private HudStyle() {}
}
