package dev.rsclient;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

/**
 * Color picker buat warna garis Block Outline (target 0) atau warna fill (target 1).
 * Cincin luar = hue, kotak di tengah = saturasi (kiri ke kanan) dan kecerahan (atas ke bawah). Live preview.
 */
public class OutlineColorScreen extends Screen {
    private static final int R_OUT = 84, R_IN = 66, RING_STEPS = 4, SEG = 120;
    private static final int SQ = 92, GRID = 23, CELL = SQ / GRID;
    private final Screen parent;
    private final int target;
    private final int pw = 330, ph = 250;
    private float hue, sat, val;
    private int px, py, cx, cy, sqX, sqY;
    private int mode;               // 0 diam, 1 geser cincin hue, 2 geser kotak, -1 klik tombol
    private boolean wasDown, first = true;
    private Runnable pending;
    private String toast = "";
    private long toastUntil;

    public OutlineColorScreen(Screen parent, int target) {
        super(Text.literal("Color Picker"));
        this.parent = parent;
        this.target = target;
    }

    @Override
    protected void init() {
        px = (width - pw) / 2;
        py = Math.max(4, (height - ph) / 2);
        cx = px + 112;
        cy = py + 126;
        sqX = cx - SQ / 2;
        sqY = cy - SQ / 2;
        RsConfig cfg = RsConfig.get();
        float[] hsv = Hex.rgbToHsv(target == 0 ? BlockOutline.outlineRgb(cfg) : BlockOutline.fillRgb(cfg));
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
        long win = MinecraftClient.getInstance().getWindow().getHandle();
        TextRenderer tr = textRenderer;
        int accent = HudStyle.accent;

        boolean down = GLFW.glfwGetMouseButton(win, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        if (first) { wasDown = down; first = false; }
        if (down && !wasDown) {
            mode = 0;
            double ddx = mx - cx, ddy = my - cy;
            double dd = Math.sqrt(ddx * ddx + ddy * ddy);
            if (dd >= R_IN - 2 && dd <= R_OUT + 4) mode = 1;
            else if (Gfx.in(mx, my, sqX, sqY, SQ, SQ)) mode = 2;
            else if (Gfx.in(mx, my, px + 240, py + 160, 76, 18)) { copyHex(win); mode = -1; }
            else if (Gfx.in(mx, my, px + 240, py + 184, 76, 18)) { pasteHex(win); mode = -1; }
            else if (Gfx.in(mx, my, px + 240, py + 208, 76, 18)) {
                pending = () -> MinecraftClient.getInstance().setScreen(parent);
                mode = -1;
            }
        }
        if (down && mode > 0) {
            if (mode == 1) {
                double dx = mx - cx, dy = my - cy;
                double ang = Math.toDegrees(Math.atan2(-dy, dx));
                if (ang < 0) ang += 360;
                hue = (float) ang;
            } else {
                sat = clamp01((mx - sqX) / (float) SQ);
                val = 1f - clamp01((my - sqY) / (float) SQ);
            }
            applyLive();
        }
        if (!down) mode = 0;
        wasDown = down;

        int rgb = Hex.hsvToRgb(hue, sat, val);
        Gfx.rrect(ctx, px, py, pw, ph, 7, Gfx.argb(0xD0, 0x0C0C14));
        ctx.fill(px + 14, py, px + pw - 14, py + 1, accent);
        ctx.drawText(tr, "COLOR PICKER", px + 12, py + 10, 0xFFFFFFFF, true);

        // cincin hue di luar
        for (int k = 0; k < RING_STEPS; k++) {
            double rr = R_IN + (k + 0.5) * (R_OUT - R_IN) / RING_STEPS;
            for (int a = 0; a < SEG; a++) {
                double ang = Math.toRadians(a * 360.0 / SEG);
                int x = cx + (int) Math.round(Math.cos(ang) * rr);
                int y = cy - (int) Math.round(Math.sin(ang) * rr);
                ctx.fill(x - 3, y - 3, x + 3, y + 3, 0xFF000000 | Hex.hsvToRgb((float) (a * 360.0 / SEG), 1f, 1f));
            }
        }

        // kotak saturasi (kiri ke kanan) dan kecerahan (atas ke bawah) di tengah
        for (int i = 0; i < GRID; i++) {
            float s = (i + 0.5f) / GRID;
            for (int j = 0; j < GRID; j++) {
                float v = 1f - (j + 0.5f) / GRID;
                ctx.fill(sqX + i * CELL, sqY + j * CELL, sqX + (i + 1) * CELL, sqY + (j + 1) * CELL,
                        0xFF000000 | Hex.hsvToRgb(hue, s, v));
            }
        }
        int edge = 0x66FFFFFF;
        ctx.fill(sqX - 1, sqY - 1, sqX + SQ + 1, sqY, edge);
        ctx.fill(sqX - 1, sqY + SQ, sqX + SQ + 1, sqY + SQ + 1, edge);
        ctx.fill(sqX - 1, sqY, sqX, sqY + SQ, edge);
        ctx.fill(sqX + SQ, sqY, sqX + SQ + 1, sqY + SQ, edge);

        // penanda hue di cincin dan penanda saturasi-kecerahan di kotak
        double hr = Math.toRadians(hue), rm = (R_IN + R_OUT) / 2.0;
        int hx = cx + (int) Math.round(Math.cos(hr) * rm);
        int hy = cy - (int) Math.round(Math.sin(hr) * rm);
        ctx.fill(hx - 5, hy - 5, hx + 6, hy + 6, 0xFFFFFFFF);
        ctx.fill(hx - 3, hy - 3, hx + 4, hy + 4, 0xFF000000 | Hex.hsvToRgb(hue, 1f, 1f));
        int svx = sqX + Math.round(sat * SQ), svy = sqY + Math.round((1f - val) * SQ);
        ctx.fill(svx - 5, svy - 5, svx + 6, svy + 6, 0xFFFFFFFF);
        ctx.fill(svx - 3, svy - 3, svx + 4, svy + 4, 0xFF000000 | rgb);

        // preview + angka + tombol
        ctx.drawText(tr, target == 0 ? "Target: garis" : "Target: fill", px + 240, py + 26, accent, false);
        Gfx.rrect(ctx, px + 240, py + 40, 76, 36, 6, 0xFF000000 | rgb);
        ctx.drawText(tr, Hex.format(rgb), px + 240, py + 82, 0xFFFFFFFF, true);
        ctx.drawText(tr, "R " + ((rgb >> 16) & 255), px + 240, py + 96, 0xFFCCCCCC, false);
        ctx.drawText(tr, "G " + ((rgb >> 8) & 255), px + 240, py + 107, 0xFFCCCCCC, false);
        ctx.drawText(tr, "B " + (rgb & 255), px + 240, py + 118, 0xFFCCCCCC, false);
        btn(ctx, tr, px + 240, py + 160, 76, "Copy HEX", Gfx.in(mx, my, px + 240, py + 160, 76, 18), false);
        btn(ctx, tr, px + 240, py + 184, 76, "Paste HEX", Gfx.in(mx, my, px + 240, py + 184, 76, 18), false);
        btn(ctx, tr, px + 240, py + 208, 76, "Done", Gfx.in(mx, my, px + 240, py + 208, 76, 18), true);
        if (System.currentTimeMillis() < toastUntil) {
            ctx.drawText(tr, Gfx.fit(tr, toast, pw - 28), px + 14, py + 228, accent, false);
        }
    }

    /** Warna langsung masuk ke setelan (live preview). */
    private void applyLive() {
        int rgb = Hex.hsvToRgb(hue, sat, val);
        RsConfig c = RsConfig.get();
        String p = target == 0 ? "blockOutline" : "blockOutlineFill";
        c.setVal(p + "R", (rgb >> 16) & 255);
        c.setVal(p + "G", (rgb >> 8) & 255);
        c.setVal(p + "B", rgb & 255);
        c.setVal(target == 0 ? "blockOutlinePreset" : "blockOutlineFillPreset", target == 0 ? 5 : 6);
    }

    private void copyHex(long win) {
        GLFW.glfwSetClipboardString(win, Hex.format(Hex.hsvToRgb(hue, sat, val)));
        showToast("HEX disalin");
    }

    private void pasteHex(long win) {
        int rgb = Hex.parse(GLFW.glfwGetClipboardString(win));
        if (rgb < 0) { showToast("HEX salah"); return; }
        float[] h = Hex.rgbToHsv(rgb);
        hue = h[0];
        sat = h[1];
        val = h[2];
        applyLive();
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
