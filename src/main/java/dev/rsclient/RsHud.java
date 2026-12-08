package dev.rsclient;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/** Semua HUD digambar di sini. Cuma gambar modul yang ON, nggak ada scan dunia. */
public final class RsHud {
    private static final int ACCENT = 0xFFB388FF;
    private static final ArrayDeque<Long> LMB = new ArrayDeque<>();
    private static final ArrayDeque<Long> RMB = new ArrayDeque<>();
    private static final List<String> LINES = new ArrayList<>();
    private static boolean lWas, rWas;

    public static void render(DrawContext ctx, RenderTickCounter tickCounter) {
        MinecraftClient mc = MinecraftClient.getInstance();
        ClientPlayerEntity p = mc.player;
        if (p == null || mc.options.hudHidden) return;

        RsConfig cfg = RsConfig.get();
        TextRenderer tr = mc.textRenderer;
        pollClicks(mc, cfg);

        int alpha = (int) (cfg.val("hudOpacity") * 2.55) & 0xFF;
        int bg = alpha << 24; // hitam + transparansi

        // ---- panel teks kiri-atas ----
        LINES.clear();
        if (cfg.on("fps")) LINES.add("FPS  " + mc.getCurrentFps());
        if (cfg.on("cps")) LINES.add("CPS  " + count(LMB) + " | " + count(RMB));
        if (cfg.on("ping")) LINES.add("Ping " + ping(mc, p) + " ms");
        if (cfg.on("coords")) {
            LINES.add("XYZ  " + (int) Math.floor(p.getX()) + " / "
                    + (int) Math.floor(p.getY()) + " / " + (int) Math.floor(p.getZ()));
        }
        if (cfg.on("direction")) LINES.add("Dir  " + dir(p));
        if (!LINES.isEmpty()) panel(ctx, tr, 6, 6, bg);

        // ---- keystrokes kiri-bawah ----
        if (cfg.on("keystrokes")) {
            int x = 6, y = ctx.getScaledWindowHeight() - 72;
            key(ctx, tr, x + 22, y, 20, 20, "W", mc.options.forwardKey.isPressed(), bg);
            key(ctx, tr, x, y + 22, 20, 20, "A", mc.options.leftKey.isPressed(), bg);
            key(ctx, tr, x + 22, y + 22, 20, 20, "S", mc.options.backKey.isPressed(), bg);
            key(ctx, tr, x + 44, y + 22, 20, 20, "D", mc.options.rightKey.isPressed(), bg);
            key(ctx, tr, x, y + 44, 31, 18, "LMB", lWas, bg);
            key(ctx, tr, x + 33, y + 44, 31, 18, "RMB", rWas, bg);
        }

        // ---- inventory HUD: PERSIS 27 slot (slot 9..35), tanpa hotbar/armor/offhand ----
        if (cfg.on("invhud")) {
            PlayerInventory inv = p.getInventory();
            int x0 = ctx.getScaledWindowWidth() - 9 * 18 - 8;
            int y0 = ctx.getScaledWindowHeight() / 2 - 27;
            ctx.fill(x0 - 3, y0 - 3, x0 + 9 * 18 + 1, y0 + 3 * 18 + 1, bg);
            ctx.fill(x0 - 3, y0 - 3, x0 + 9 * 18 + 1, y0 - 1, ACCENT);
            for (int r = 0; r < 3; r++) {
                for (int c = 0; c < 9; c++) {
                    ItemStack s = inv.getStack(9 + r * 9 + c);
                    if (s.isEmpty()) continue;
                    ctx.drawItem(s, x0 + c * 18, y0 + r * 18);
                    ctx.drawStackOverlay(tr, s, x0 + c * 18, y0 + r * 18);
                }
            }
        }
    }

    private static void panel(DrawContext ctx, TextRenderer tr, int x, int y, int bg) {
        int w = 0;
        for (String s : LINES) w = Math.max(w, tr.getWidth(s));
        w += 10;
        int h = LINES.size() * 11 + 4;
        ctx.fill(x, y, x + w, y + h, bg);
        ctx.fill(x, y, x + 2, y + h, ACCENT);
        for (int i = 0; i < LINES.size(); i++) {
            ctx.drawText(tr, LINES.get(i), x + 6, y + 3 + i * 11, 0xFFFFFFFF, true);
        }
    }

    private static void key(DrawContext ctx, TextRenderer tr, int x, int y, int w, int h,
                            String label, boolean down, int bg) {
        ctx.fill(x, y, x + w, y + h, down ? 0xCCFFFFFF : (bg | 0x101018));
        int tw = tr.getWidth(label);
        ctx.drawText(tr, label, x + (w - tw) / 2, y + (h - 8) / 2,
                down ? 0xFF000000 : 0xFFFFFFFF, false);
    }

    /** Klik dibaca per-frame lewat GLFW (bukan per-tick) biar CPS akurat. Cuma jalan kalau CPS/Keystrokes ON. */
    private static void pollClicks(MinecraftClient mc, RsConfig cfg) {
        if (!cfg.on("cps") && !cfg.on("keystrokes")) return;
        long win = mc.getWindow().getHandle();
        boolean inGame = mc.currentScreen == null;
        boolean l = inGame && GLFW.glfwGetMouseButton(win, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        boolean r = inGame && GLFW.glfwGetMouseButton(win, GLFW.GLFW_MOUSE_BUTTON_RIGHT) == GLFW.GLFW_PRESS;
        long now = System.currentTimeMillis();
        if (l && !lWas) LMB.addLast(now);
        if (r && !rWas) RMB.addLast(now);
        lWas = l;
        rWas = r;
        while (!LMB.isEmpty() && now - LMB.peekFirst() > 1000) LMB.pollFirst();
        while (!RMB.isEmpty() && now - RMB.peekFirst() > 1000) RMB.pollFirst();
    }

    private static int count(ArrayDeque<Long> q) { return q.size(); }

    private static int ping(MinecraftClient mc, ClientPlayerEntity p) {
        if (mc.getNetworkHandler() == null) return 0;
        PlayerListEntry e = mc.getNetworkHandler().getPlayerListEntry(p.getUuid());
        return e == null ? 0 : e.getLatency();
    }

    private static String dir(ClientPlayerEntity p) {
        return switch (p.getHorizontalFacing()) {
            case NORTH -> "N (-Z)";
            case SOUTH -> "S (+Z)";
            case EAST -> "E (+X)";
            default -> "W (-X)";
        };
    }

    private RsHud() {}
}
