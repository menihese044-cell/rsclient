package dev.rsclient;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

/** Color wheel buat warna garis Block Outline (target 0) atau warna fill (target 1). Live preview. */
public class OutlineColorScreen extends Screen {
    private static final int R = 84, RINGS = 10, SEG = 72;
    private static final int BAR_W = 14, BAR_H = 168;
    private final Screen parent;
    private final int target;
    private final int pw = 330, ph = 250;
    private float hue, sat, val;
    private int px, py, cx, cy, bx, by;
    private int mode;
    private boolean wasDown, first = true;
    private Runnable pending;
    private String toast = "";
    private long toastUntil;

    public OutlineColorScreen(Screen parent, int target) {
        super(Text.literal("Color Wheel"));
        this.parent = parent;
        this.target = target;
    }

    @Override
    protected void init() {
        px = (width - pw) / 2;
        py = Math.max(4, (height - ph) / 2);
        cx = px + 112;
        cy = py + 126;
        bx = px + 214;
        by = py + 40;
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
            if (ddx * ddx + ddy * ddy <= (R + 4) * (R + 4)) mode = 1;
            else if (Gfx.in(mx, my, bx - 3, by, BAR_W + 6, BAR_H)) mode = 2;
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
                sat = (float) Math.min(1.0, Math.sqrt(dx * dx + dy * dy) / R);
            } else {
                val = 1f - clamp01((my - by) / (float) BAR_H);
            }
            applyLive();
        }
        if (!down) mode = 0;
        wasDown = down;

        int rgb = Hex.hsvToRgb(hue, sat, val);
        Gfx.rrect(ctx, px, py, pw, ph, 7, Gfx.argb(0xD0, 0x0C0C14));
        ctx.fill(px + 14, py, px + pw - 14, py + 1, accent);
        ctx.drawText(tr, "COLOR WHEEL", px + 12, py + 10, 0xFFFFFFFF, true);

        // roda warna: sudut = warna (hue), jarak dari tengah = saturasi
        for (int k = 0; k < RINGS; k++) {
            double rr = (k + 0.5) / RINGS * R;
            float s = (float) (rr / R);
            for (int a = 0; a < SEG; a++) {
                double ang = Math.toRadians(a * 360.0 / SEG);
                int x = cx + (int) Math.round(Math.cos(ang) * rr);
                int y = cy - (int) Math.round(Math.sin(ang) * rr);
                ctx.fill(x - 4, y - 4, x + 4, y + 4, 0xFF000000 | Hex.hsvToRgb((float) (a * 360.0 / SEG), s, val));
            }
        }
        // penanda posisi warna sekarang
        double mrad = Math.toRadians(hue);
        int mx2 = cx + (int) Math.round(Math.cos(mrad) * sat * R);
        int my2 = cy - (int) Math.round(Math.sin(mrad) * sat * R);
        ctx.fill(mx2 - 5, my2 - 5, mx2 + 6, my2 + 6, 0xFFFFFFFF);
        ctx.fill(mx2 - 3, my2 - 3, mx2 + 4, my2 + 4, 0xFF000000 | rgb);

        // bar kecerahan
        int steps = 24;
        for (int i = 0; i < steps; i++) {
            int y1 = by + i * BAR_H / steps, y2 = by + (i + 1) * BAR_H / steps;
            float v = 1f - (i + 0.5f) / steps;
            ctx.fill(bx, y1, bx + BAR_W, y2, 0xFF000000 | Hex.hsvToRgb(hue, sat, v));
        }
        int vy = by + Math.round((1f - val) * BAR_H);
        ctx.fill(bx - 3, vy - 1, bx + BAR_W + 3, vy + 2, 0xFFFFFFFF);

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

    /** Warna langsung masuk ke setelan (live preview). Warna garis pakai custom RGB, fill juga. */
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
