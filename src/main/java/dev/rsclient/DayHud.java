package dev.rsclient;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;

/**
 * Hitung mundur ke siang atau malam, pakai jam dunia (24000 tick per hari, 20 tick per detik).
 * Malam dimulai di tick 12000 (matahari terbenam), siang dimulai lagi di tick 0.
 */
public final class DayHud {
    private static final long DAY = 24000L, NIGHT_START = 12000L;

    public static void render(DrawContext ctx, RenderTickCounter tc) {
        MinecraftClient mc = MinecraftClient.getInstance();
        RsConfig cfg = RsConfig.get();
        if (!cfg.on("dayCycle") || mc.world == null || mc.player == null || mc.options.hudHidden) return;
        HudStyle.refresh();
        TextRenderer tr = mc.textRenderer;

        long tick = mc.world.getLevelProperties().getTimeOfDay() % DAY;
        if (tick < 0) tick += DAY;
        String msg;
        if (tick < NIGHT_START) {
            msg = "Malam dalam " + fmt((NIGHT_START - tick) / 20.0);
        } else {
            msg = "Siang dalam " + fmt((DAY - tick) / 20.0);
        }

        int w = tr.getWidth(msg) + 14, h = 14;
        boolean pushed = HudStyle.begin(ctx, "day");
        double[] tl = HudLayout.topLeft("day", ctx.getScaledWindowWidth(), ctx.getScaledWindowHeight());
        int x = (int) tl[0], y = (int) tl[1];
        HudStyle.panel(ctx, x, y, w, h);
        HudStyle.drawText(ctx, tr, msg, x + 7, y + 3);
        HudStyle.end(ctx, pushed);
    }

    /** Detik ke format m:ss. */
    private static String fmt(double seconds) {
        int s = (int) Math.max(0, Math.round(seconds));
        return (s / 60) + ":" + String.format("%02d", s % 60);
    }

    private DayHud() {}
}
