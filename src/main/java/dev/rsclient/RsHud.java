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

/** Semua HUD info digambar di sini. Cuma gambar modul yang ON, nggak ada scan dunia. */
public final class RsHud {
    private static final ArrayDeque<Long> LMB = new ArrayDeque<>();
    private static final ArrayDeque<Long> RMB = new ArrayDeque<>();
    private static final List<String> LINES = new ArrayList<>();
    private static boolean lWas, rWas;

    public static void render(DrawContext ctx, RenderTickCounter tickCounter) {
        PerfStats.frame();
        MinecraftClient mc = MinecraftClient.getInstance();
        ClientPlayerEntity p = mc.player;
        if (p == null || mc.options.hudHidden) return;

        RsConfig cfg = RsConfig.get();
        TextRenderer tr = mc.textRenderer;
        HudStyle.refresh();
        pollClicks(mc, cfg);

        // ---- panel info ----
        LINES.clear();
        if (cfg.on("fps")) LINES.add("FPS  " + mc.getCurrentFps());
        if (cfg.on("cps")) LINES.add("CPS  " + LMB.size() + " | " + RMB.size());
        if (cfg.on("ping")) LINES.add("Ping " + ping(mc, p) + " ms");
        if (cfg.on("coords")) {
            LINES.add("XYZ  " + (int) Math.floor(p.getX()) + " / "
                    + (int) Math.floor(p.getY()) + " / " + (int) Math.floor(p.getZ()));
        }
        if (cfg.on("direction")) LINES.add("Dir  " + dir(p));
        if (!LINES.isEmpty()) {
            boolean t = HudStyle.begin(ctx, "info");
            int w = 0;
            for (String s : LINES) w = Math.max(w, tr.getWidth(s));
            w += 10;
            HudStyle.panel(ctx, 6, 6, w, LINES.size() * 11 + 4);
            for (int i = 0; i < LINES.size(); i++) HudStyle.drawText(ctx, tr, LINES.get(i), 12, 9 + i * 11);
            HudStyle.end(ctx, t);
        }

        // ---- perf stats ----
        if (cfg.on("perfStats") || PerfStats.benching()) {
            boolean t = HudStyle.begin(ctx, "perf");
            String[] pl = PerfStats.lines();
            int w = 0;
            for (String s : pl) w = Math.max(w, tr.getWidth(s));
            int px0 = ctx.getScaledWindowWidth() - 112;
            HudStyle.panel(ctx, px0, 6, w + 10, pl.length * 11 + 4);
            for (int i = 0; i < pl.length; i++) HudStyle.drawText(ctx, tr, pl[i], px0 + 6, 9 + i * 11);
            HudStyle.end(ctx, t);
        }

        // ---- keystrokes ----
        if (cfg.on("keystrokes")) {
            boolean t = HudStyle.begin(ctx, "keys");
            int x = 6, y = ctx.getScaledWindowHeight() - 72;
            key(ctx, tr, x + 22, y, 20, 20, "W", mc.options.forwardKey.isPressed());
            key(ctx, tr, x, y + 22, 20, 20, "A", mc.options.leftKey.isPressed());
            key(ctx, tr, x + 22, y + 22, 20, 20, "S", mc.options.backKey.isPressed());
            key(ctx, tr, x + 44, y + 22, 20, 20, "D", mc.options.rightKey.isPressed());
            key(ctx, tr, x, y + 44, 31, 18, "LMB", lWas);
            key(ctx, tr, x + 33, y + 44, 31, 18, "RMB", rWas);
            HudStyle.end(ctx, t);
        }

        // ---- inventory HUD: PERSIS 27 slot (slot 9..35), tanpa hotbar/armor/offhand ----
        if (cfg.on("invhud")) {
            boolean t = HudStyle.begin(ctx, "inv");
            PlayerInventory inv = p.getInventory();
            int x0 = ctx.getScaledWindowWidth() - 9 * 18 - 8;
            int y0 = ctx.getScaledWindowHeight() / 2 - 27;
            HudStyle.panel(ctx, x0 - 3, y0 - 3, 166, 58);
            for (int r = 0; r < 3; r++) {
                for (int c = 0; c < 9; c++) {
                    ItemStack s = inv.getStack(9 + r * 9 + c);
                    if (s.isEmpty()) continue;
                    ctx.drawItem(s, x0 + c * 18, y0 + r * 18);
                    ctx.drawStackOverlay(tr, s, x0 + c * 18, y0 + r * 18);
                }
            }
            HudStyle.end(ctx, t);
        }
    }

    private static void key(DrawContext ctx, TextRenderer tr, int x, int y, int w, int h,
                            String label, boolean down) {
        ctx.fill(x, y, x + w, y + h, down ? Gfx.argb(0xDD, HudStyle.accent) : HudStyle.keyBg());
        int tw = tr.getWidth(label);
        ctx.drawText(tr, label, x + (w - tw) / 2, y + (h - 8) / 2,
                down ? 0xFF000000 : HudStyle.textColor, false);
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
