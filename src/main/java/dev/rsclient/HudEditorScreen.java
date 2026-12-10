package dev.rsclient;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

/** Editor posisi HUD: drag kotak pakai mouse. Klik dibaca lewat GLFW polling (nggak tergantung versi API input). */
public class HudEditorScreen extends Screen {
    private final Screen parent;
    private String dragging;
    private double gdx, gdy;
    private boolean wasDown, first = true;
    private Runnable pending;

    public HudEditorScreen(Screen parent) {
        super(Text.literal("HUD Editor"));
        this.parent = parent;
    }

    // Tanpa @Override: kalau signature beda, cuma fallback ke background bawaan.
    public void renderBackground(DrawContext ctx, int mx, int my, float delta) {
        ctx.fill(0, 0, width, height, 0x66000000);
    }

    public boolean shouldPause() { return false; }

    public void close() { MinecraftClient.getInstance().setScreen(parent); }

    public void removed() { RsConfig.saveIfDirty(); }

    @Override
    public void render(DrawContext ctx, int mx, int my, float delta) {
        if (pending != null) { Runnable r = pending; pending = null; r.run(); return; }
        super.render(ctx, mx, my, delta);
        HudStyle.refresh();
        TextRenderer tr = textRenderer;
        RsConfig cfg = RsConfig.get();
        int accent = HudStyle.accent;
        float s = HudStyle.scale;

        boolean down = GLFW.glfwGetMouseButton(MinecraftClient.getInstance().getWindow().getHandle(),
                GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        if (first) { wasDown = down; first = false; }

        // tombol bawah
        int by = height - 28, bw = 90;
        int doneX = width / 2 + 4, resetX = width / 2 - 4 - bw;
        if (down && !wasDown) {
            if (Gfx.in(mx, my, doneX, by, bw, 18)) {
                pending = () -> MinecraftClient.getInstance().setScreen(parent);
            } else if (Gfx.in(mx, my, resetX, by, bw, 18)) {
                HudLayout.resetPositions();
            } else {
                for (int i = HudLayout.ALL.size() - 1; i >= 0; i--) {
                    HudLayout.G g = HudLayout.ALL.get(i);
                    double[] b = HudLayout.box(g, width, height, s, cfg.val(g.kx), cfg.val(g.ky));
                    if (mx >= b[0] && mx < b[0] + b[2] && my >= b[1] && my < b[1] + b[3]) {
                        dragging = g.id;
                        gdx = mx - b[0];
                        gdy = my - b[1];
                        break;
                    }
                }
            }
        }

        if (down && dragging != null) {
            HudLayout.G g = HudLayout.get(dragging);
            if (g != null) {
                double[] base = HudLayout.box(g, width, height, s, 0, 0);
                double ox = (mx - gdx) - base[0];
                double oy = (my - gdy) - base[1];
                ox = Math.max(-base[0], Math.min(width - base[2] - base[0], ox));
                oy = Math.max(-base[1], Math.min(height - base[3] - base[1], oy));
                cfg.setVal(g.kx, Math.round(ox));
                cfg.setVal(g.ky, Math.round(oy));
            }
        }
        if (!down) {
            if (dragging != null) RsConfig.saveIfDirty();
            dragging = null;
        }
        wasDown = down;

        // kotak grup
        for (HudLayout.G g : HudLayout.ALL) {
            double[] b = HudLayout.box(g, width, height, s, cfg.val(g.kx), cfg.val(g.ky));
            int x = (int) b[0], y = (int) b[1], w = (int) b[2], h = (int) b[3];
            boolean act = g.id.equals(dragging);
            Gfx.rrect(ctx, x, y, w, h, 3, Gfx.argb(act ? 0x66 : 0x38, accent));
            ctx.fill(x, y, x + w, y + 1, accent);
            ctx.fill(x, y + h - 1, x + w, y + h, accent);
            ctx.fill(x, y, x + 1, y + h, accent);
            ctx.fill(x + w - 1, y, x + w, y + h, accent);
            int ly = y > 12 ? y - 10 : y + h + 2;
            ctx.drawText(tr, g.label, x, ly, 0xFFFFFFFF, true);
        }

        // petunjuk
        String hint = "Seret kotak buat mindahin HUD   |   ESC atau Done = selesai";
        int hw = tr.getWidth(hint);
        Gfx.rrect(ctx, (width - hw) / 2 - 8, 6, hw + 16, 16, 5, 0xAA000000);
        ctx.drawText(tr, hint, (width - hw) / 2, 10, 0xFFFFFFFF, false);

        button(ctx, tr, resetX, by, bw, "Reset posisi", Gfx.in(mx, my, resetX, by, bw, 18), false);
        button(ctx, tr, doneX, by, bw, "Done", Gfx.in(mx, my, doneX, by, bw, 18), true);
    }

    private static void button(DrawContext ctx, TextRenderer tr, int x, int y, int w, String label,
                               boolean hov, boolean primary) {
        int col = primary ? Gfx.argb(hov ? 0xFF : 0xCC, HudStyle.accent)
                : Gfx.argb(hov ? 0x55 : 0x33, 0xFFFFFF);
        Gfx.rrect(ctx, x, y, w, 18, 5, col);
        ctx.drawText(tr, label, x + (w - tr.getWidth(label)) / 2, y + 5,
                primary ? 0xFF000000 : 0xFFFFFFFF, false);
    }
}
