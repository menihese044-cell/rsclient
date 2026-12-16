package dev.rsclient;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/** Layar System Doctor: hasil cek + tombol Copy / Save. Klik dibaca via GLFW polling. */
public class SystemDoctorScreen extends Screen {
    private record Row(int level, String text) {}

    private final Screen parent;
    private final List<Row> rows = new ArrayList<>();
    private List<SystemInfo.Line> lines;
    private int scroll, px, py, pw, ph, vis;
    private boolean wasDown, first = true;
    private Runnable pending;
    private String toast = "";
    private long toastUntil;

    public SystemDoctorScreen(Screen parent) {
        super(Text.literal("System Doctor"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        first = true;
        scroll = 0;
        lines = SystemInfo.report(MinecraftClient.getInstance());
        pw = Math.min(480, width - 16);
        ph = Math.min(height - 12, 280);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        vis = Math.max(4, (ph - 66) / 11);
        rows.clear();
        for (SystemInfo.Line l : lines) {
            boolean cont = l.text().startsWith(" ");
            String pre = cont ? "" : (l.level() == 2 ? "[!] " : (l.level() == 1 ? "[OK] " : "[i] "));
            List<String> w = Gfx.wrap(textRenderer, pre + l.text().trim(), pw - 28);
            for (int i = 0; i < w.size(); i++) rows.add(new Row(l.level(), (cont && i == 0 ? "     " : "") + w.get(i)));
        }
    }

    // tanpa @Override: kalau signature beda di versi lain, tetap aman
    public void renderBackground(DrawContext ctx, int mx, int my, float delta) {
        ctx.fill(0, 0, width, height, 0x66000000);
    }

    public boolean mouseScrolled(double mx, double my, double h, double v) {
        scroll -= (int) Math.signum(v);
        return true;
    }

    public boolean shouldPause() { return false; }

    public void close() { MinecraftClient.getInstance().setScreen(parent); }

    @Override
    public void render(DrawContext ctx, int mx, int my, float delta) {
        if (pending != null) { Runnable r = pending; pending = null; r.run(); return; }
        super.render(ctx, mx, my, delta);
        HudStyle.refresh();
        TextRenderer tr = textRenderer;
        int accent = HudStyle.accent;
        MinecraftClient mc = MinecraftClient.getInstance();

        boolean down = GLFW.glfwGetMouseButton(mc.getWindow().getHandle(), GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        if (first) { wasDown = down; first = false; }
        scroll = Math.max(0, Math.min(scroll, Math.max(0, rows.size() - vis)));

        int by = py + ph - 26, bw = 78;
        int closeX = px + pw - 12 - bw, saveX = closeX - bw - 6, copyX = saveX - bw - 6;
        if (down && !wasDown) {
            if (Gfx.in(mx, my, copyX, by, bw, 18)) {
                GLFW.glfwSetClipboardString(mc.getWindow().getHandle(), SystemInfo.toText(lines));
                toast = "Laporan disalin ke clipboard";
                toastUntil = System.currentTimeMillis() + 2500;
            } else if (Gfx.in(mx, my, saveX, by, bw, 18)) {
                String path = SystemInfo.save(lines);
                toast = path == null ? "Gagal menyimpan" : "Disimpan: config/rsclient/system_report.txt";
                toastUntil = System.currentTimeMillis() + 3000;
            } else if (Gfx.in(mx, my, closeX, by, bw, 18)) {
                pending = () -> MinecraftClient.getInstance().setScreen(parent);
            }
        }
        wasDown = down;

        Gfx.rrect(ctx, px, py, pw, ph, 7, Gfx.argb((int) (RsConfig.get().val("guiOpacity") * 2.55), 0x0C0C14));
        ctx.fill(px + 14, py, px + pw - 14, py + 1, accent);
        Gfx.rrect(ctx, px + 12, py + 11, 20, 13, 3, accent);
        ctx.drawText(tr, "RS", px + 16, py + 14, 0xFF000000, false);
        ctx.drawText(tr, "System Doctor", px + 38, py + 14, 0xFFFFFFFF, true);
        ctx.drawText(tr, "Cek PC / laptop lu", px + pw - 12 - tr.getWidth("Cek PC / laptop lu"), py + 14, 0xFF888888, false);

        for (int i = 0; i < vis && i + scroll < rows.size(); i++) {
            Row r = rows.get(i + scroll);
            int col = r.level() == 2 ? 0xFFFFB74D : (r.level() == 1 ? 0xFF69F0AE : 0xFFCCCCCC);
            ctx.drawText(tr, r.text(), px + 14, py + 36 + i * 11, col, false);
        }
        if (rows.size() > vis) {
            int th = vis * 11;
            Gfx.rrect(ctx, px + pw - 8, py + 36, 3, th, 1, Gfx.argb(0x20, 0xFFFFFF));
            int kh = Math.max(12, th * vis / rows.size());
            int ky = py + 36 + (th - kh) * scroll / Math.max(1, rows.size() - vis);
            Gfx.rrect(ctx, px + pw - 8, ky, 3, kh, 1, accent);
        }

        btn(ctx, tr, copyX, by, bw, "Copy", Gfx.in(mx, my, copyX, by, bw, 18), true);
        btn(ctx, tr, saveX, by, bw, "Save file", Gfx.in(mx, my, saveX, by, bw, 18), false);
        btn(ctx, tr, closeX, by, bw, "Close", Gfx.in(mx, my, closeX, by, bw, 18), false);
        if (System.currentTimeMillis() < toastUntil) ctx.drawText(tr, toast, px + 14, by + 5, 0xFFFFFFFF, true);
    }

    private static void btn(DrawContext ctx, TextRenderer tr, int x, int y, int w, String label, boolean hov, boolean primary) {
        int col = primary ? Gfx.argb(hov ? 0xFF : 0xCC, HudStyle.accent) : Gfx.argb(hov ? 0x50 : 0x2A, 0xFFFFFF);
        Gfx.rrect(ctx, x, y, w, 18, 5, col);
        ctx.drawText(tr, label, x + (w - tr.getWidth(label)) / 2, y + 5, primary ? 0xFF000000 : 0xFFFFFFFF, false);
    }
}
