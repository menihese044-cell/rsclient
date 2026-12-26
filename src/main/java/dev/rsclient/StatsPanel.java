package dev.rsclient;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.entity.Entity;

import java.util.ArrayList;
import java.util.List;

/** Panel statistik lengkap: FPS (avg, 1%, 0.1%, min, max), frame time, ping, RAM, GPU, render, culling, makanan, dan koordinat. */
public final class StatsPanel {
    private static int frameN;
    private static int entityCount;

    public static void render(DrawContext ctx, RenderTickCounter tc) {
        MinecraftClient mc = MinecraftClient.getInstance();
        RsConfig cfg = RsConfig.get();
        if (!cfg.on("statsFull") || mc.player == null || mc.world == null || mc.options.hudHidden) return;
        HudStyle.refresh();
        TextRenderer tr = mc.textRenderer;
        if (++frameN % 20 == 1) {
            int n = 0;
            for (Entity e : mc.world.getEntities()) n++;
            entityCount = n;
        }
        List<String> lines = build(mc);
        int w = 0;
        for (String s : lines) w = Math.max(w, tr.getWidth(s));
        w += 12;
        int h = lines.size() * 11 + 6;
        boolean t = HudStyle.begin(ctx, "stats");
        double[] tl = HudLayout.topLeft("stats", ctx.getScaledWindowWidth(), ctx.getScaledWindowHeight());
        int x = (int) tl[0], y = (int) tl[1];
        HudStyle.panel(ctx, x, y, w, h);
        for (int i = 0; i < lines.size(); i++) {
            HudStyle.drawText(ctx, tr, lines.get(i), x + 8, y + 3 + i * 11);
        }
        HudStyle.end(ctx, t);
    }

    private static List<String> build(MinecraftClient mc) {
        List<String> o = new ArrayList<>();
        double avg = PerfStats.avgFps();
        o.add("FPS " + mc.getCurrentFps() + "  avg " + r(avg));
        o.add("1% low " + r(PerfStats.low1Fps()) + "  0.1% low " + r(PerfStats.low01Fps()));
        o.add("Min " + r(PerfStats.minFps()) + "  Max " + r(PerfStats.maxFps()));
        o.add("Frame " + (avg > 0 ? String.format("%.1f", 1000f / avg) : "-") + " ms");
        PlayerListEntry pe = mc.getNetworkHandler() == null ? null
                : mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
        o.add("Ping " + (pe == null ? "-" : String.valueOf(pe.getLatency())) + " ms");
        Runtime rt = Runtime.getRuntime();
        long usedMb = (rt.totalMemory() - rt.freeMemory()) / 1048576L;
        long maxMb = rt.maxMemory() / 1048576L;
        o.add("RAM " + usedMb + "/" + maxMb + " MB");
        o.add("CPU thread " + rt.availableProcessors());
        o.add("GPU " + SystemInfo.gpuName());
        int mf = mc.options.getMaxFps().getValue();
        boolean vs = mc.options.getEnableVsync().getValue();
        o.add("Render " + mc.options.getViewDistance().getValue() + " | Sim " + mc.options.getSimulationDistance().getValue());
        o.add("MaxFPS " + (mf >= 260 ? "inf" : String.valueOf(mf)) + " | VSync " + (vs ? "on" : "off"));
        o.add("Adaptive L" + Adaptive.level + " | Cull " + CullBudget.stats());
        o.add("Entity " + entityCount);
        o.add("Food " + mc.player.getHungerManager().getFoodLevel() + "/20 | Sat " + r(mc.player.getHungerManager().getSaturationLevel()));
        o.add("XYZ " + (int) Math.floor(mc.player.getX()) + " " + (int) Math.floor(mc.player.getY())
                + " " + (int) Math.floor(mc.player.getZ()));
        return o;
    }

    private static String r(double v) {
        return String.valueOf(Math.round(v));
    }

    private StatsPanel() {}
}
