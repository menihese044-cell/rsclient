package dev.rsclient;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

/**
 * Color picker warna accent: kotak saturasi/kecerahan + bar hue. Hasilnya langsung kepasang (live preview).
 * HEX bisa disalin dan ditempel lewat clipboard. Gambar cuma dihitung saat layar ini kebuka.
 */
public class ColorPickerScreen extends Screen {
    private static final int SV = 160, GRID = 20, CELL = SV / GRID, HUE_SEG = 30, HUE_W = 14;
    private final Screen parent;
    private final int pw = 300, ph = 240;
    private float hue, sat, val;
    private int px, py, x0, y0, hx;
    private int mode;              // 0 diam, 1 geser kotak SV, 2 geser bar hue, -1 klik tombol
    private boolean wasDown, first = true;
    private Runnable pending;
    private String toast = "";
    private long toastUntil;

    public ColorPickerScreen(Screen parent) {
        super(Text.literal("Color Picker"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        px = (width - pw) / 2;
        py = Math.max(4, (height - ph) / 2);
        x0 = px + 14;
        y0 = py + 30;
        hx = x0 + SV + 18;
        float[] hsv = Hex.rgbToHsv(HudStyle.accentColor(RsConfig.get()) & 0xFFFFFF);
        hue = hsv[0];
        sat = hsv[1];
        val = hsv[2];
        first = true;
    }

    // tanpa @Override: kalau signature beda di versi lain, tetap aman
    public void renderBackground(DrawContext ctx, int mx, int my, float delta) {
        ctx.fill(0, 0, width, height, 0x55000000);
    }

    public boolean shouldPause() { return false; }

    public void close() { MinecraftClient.getInstance().setScreen(parent); }

    public void removed() { RsConfig.saveIfDirty(); }

    @Override
    public void render(DrawContext ctx, int mx, int my, float delta) {
        if (pending != null) { Runnable r = pending; pending = null; r.run(); return; }
        super.render(ctx, mx, my, delta);
        HudStyle.refresh();
        MinecraftClient mc = MinecraftClient.getInstance();
        long win = mc.getWindow().getHandle();
        TextRenderer tr = textRenderer;
        int accent = HudStyle.accent;

        boolean down = GLFW.glfwGetMouseButton(win, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        if (first) { wasDown = down; first = false; }

        int by = py + ph - 30, bw = 86;
        int[] bx = {px + 14, px + 107, px + 200};
        if (down && !wasDown) {
            mode = 0;
            if (Gfx.in(mx, my, x0, y0, SV, SV)) mode = 1;
            else if (Gfx.in(mx, my, hx - 4, y0, HUE_W + 8, SV)) mode = 2;
            else if (Gfx.in(mx, my, bx[0], by, bw, 18)) { copyHex(win); mode = -1; }
            else if (Gfx.in(mx, my, bx[1], by, bw, 18)) { pasteHex(win); mode = -1; }
            else if (Gfx.in(mx, my, bx[2], by, bw, 18)) {
                pending = () -> MinecraftClient.getInstance().setScreen(parent);
                mode = -1;
            }
        }
        if (down && mode > 0) {
            if (mode == 1) {
                sat = clamp01((mx - x0) / (float) SV);
                val = 1f - clamp01((my - y0) / (float) SV);
            } else {
                hue = clamp01((my - y0) / (float) SV) * 360f;
            }
            applyLive();
        }
        if (!down) mode = 0;
        wasDown = down;

        int rgb = currentRgb();
        RsConfig cfg = RsConfig.get();

        // panel
        Gfx.rrect(ctx, px, py, pw, ph, 7, Gfx.argb((int) (cfg.val("guiOpacity") * 2.55), 0x0C0C14));
        ctx.fill(px + 14, py, px + pw - 14, py + 1, accent);
        ctx.drawText(tr, "COLOR PICKER", px + 12, py + 10, 0xFFFFFFFF, true);

        // kotak saturasi / kecerahan
        for (int i = 0; i < GRID; i++) {
            float s = (i + 0.5f) / GRID;
            for (int j = 0; j < GRID; j++) {
                float v = 1f - (j + 0.5f) / GRID;
                ctx.fill(x0 + i * CELL, y0 + j * CELL, x0 + (i + 1) * CELL, y0 + (j + 1) * CELL,
                        0xFF000000 | Hex.hsvToRgb(hue, s, v));
            }
        }
        int white = 0x66FFFFFF;
        ctx.fill(x0 - 1, y0 - 1, x0 + SV + 1, y0, white);
        ctx.fill(x0 - 1, y0 + SV, x0 + SV + 1, y0 + SV + 1, white);
        ctx.fill(x0 - 1, y0, x0, y0 + SV, white);
        ctx.fill(x0 + SV, y0, x0 + SV + 1, y0 + SV, white);

        // penanda kotak SV
        int mxp = x0 + Math.round(sat * SV), myp = y0 + Math.round((1f - val) * SV);
        ctx.fill(mxp - 4, myp - 4, mxp + 5, myp + 5, 0xFFFFFFFF);
        ctx.fill(mxp - 2, myp - 2, mxp + 3, myp + 3, 0xFF000000 | rgb);

        // bar hue
        for (int k = 0; k < HUE_SEG; k++) {
            int y1 = y0 + k * SV / HUE_SEG;
            int y2 = y0 + (k + 1) * SV / HUE_SEG;
            ctx.fill(hx, y1, hx + HUE_W, y2, 0xFF000000 | Hex.hsvToRgb(k * 360f / HUE_SEG, 1f, 1f));
        }
        int hy = y0 + Math.round(hue / 360f * SV);
        ctx.fill(hx - 3, hy - 1, hx + HUE_W + 3, hy + 2, 0xFFFFFFFF);

        // preview + angka
        int prx = px + 214;
        Gfx.rrect(ctx, prx, py + 30, 72, 40, 6, 0xFF000000 | rgb);
        ctx.drawText(tr, Hex.format(rgb), prx, py + 76, 0xFFFFFFFF, true);
        ctx.drawText(tr, "R " + ((rgb >> 16) & 255), prx, py + 92, 0xFFCCCCCC, false);
        ctx.drawText(tr, "G " + ((rgb >> 8) & 255), prx, py + 103, 0xFFCCCCCC, false);
        ctx.drawText(tr, "B " + (rgb & 255), prx, py + 114, 0xFFCCCCCC, false);

        // toast kecil
        if (System.currentTimeMillis() < toastUntil) {
            ctx.drawText(tr, Gfx.fit(tr, toast, pw - 28), px + 14, py + ph - 46, accent, false);
        }

        // tombol
        btn(ctx, tr, bx[0], by, bw, "Copy HEX", Gfx.in(mx, my, bx[0], by, bw, 18), false);
        btn(ctx, tr, bx[1], by, bw, "Paste HEX", Gfx.in(mx, my, bx[1], by, bw, 18), false);
        btn(ctx, tr, bx[2], by, bw, "Done", Gfx.in(mx, my, bx[2], by, bw, 18), true);
    }

    private int currentRgb() { return Hex.hsvToRgb(hue, sat, val); }

    /** Tulis warna sekarang ke accent (langsung kelihatan di HUD & menu). */
    private void applyLive() {
        int rgb = currentRgb();
        setAccent(rgb);
    }

    private static void setAccent(int rgb) {
        RsConfig c = RsConfig.get();
        c.setVal("accentR", (rgb >> 16) & 255);
        c.setVal("accentG", (rgb >> 8) & 255);
        c.setVal("accentB", rgb & 255);
        c.setVal("accentPreset", 6); // 6 = Custom RGB
    }

    private void copyHex(long win) {
        GLFW.glfwSetClipboardString(win, Hex.format(currentRgb()));
        showToast("HEX disalin");
    }

    private void pasteHex(long win) {
        int rgb = Hex.parse(GLFW.glfwGetClipboardString(win));
        if (rgb < 0) { showToast("HEX salah"); return; }
        float[] hsv = Hex.rgbToHsv(rgb);
        hue = hsv[0];
        sat = hsv[1];
        val = hsv[2];
        setAccent(rgb);
        showToast("HEX OK");
    }

    private void showToast(String s) {
        toast = s;
        toastUntil = System.currentTimeMillis() + 2500;
    }

    private static float clamp01(float x) { return Math.max(0f, Math.min(1f, x)); }

    private static void btn(DrawContext ctx, TextRenderer tr, int x, int y, int w, String label,
                            boolean hov, boolean primary) {
        int col = primary ? Gfx.argb(hov ? 0xFF : 0xCC, HudStyle.accent)
                : Gfx.argb(hov ? 0x50 : 0x2A, 0xFFFFFF);
        Gfx.rrect(ctx, x, y, w, 18, 5, col);
        ctx.drawText(tr, label, x + (w - tr.getWidth(label)) / 2, y + 5,
                primary ? 0xFF000000 : 0xFFFFFFFF, false);
    }
}
