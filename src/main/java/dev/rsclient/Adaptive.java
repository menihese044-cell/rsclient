package dev.rsclient;

import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;

/**
 * Adaptive Performance: kalau FPS jatuh di bawah target selama beberapa detik, level naik (0..3) dan
 * Particle Budget / jarak culling / Entity Limiter diperketat otomatis. Kalau FPS sudah aman cukup lama,
 * level turun lagi. Cuma memutar knob murah (nggak ngubah render distance -> nggak ada reload chunk).
 * Level cuma berubah saat pemain di dalam dunia, fokus, dan nggak lagi buka menu.
 */
public final class Adaptive {
    public static volatile int level = 0;
    private static int tickN, badSec, goodSec, cooldown;

    public static void tick(MinecraftClient mc, RsConfig cfg) {
        if (!cfg.on("adaptive")) {
            if (level != 0) { level = 0; applyNow(); }
            return;
        }
        if (++tickN % 20 != 0) return; // 1x per detik
        boolean eligible = mc.world != null && mc.player != null && mc.currentScreen == null
                && mc.isWindowFocused() && PerfStats.ready();
        if (!eligible) { badSec = 0; goodSec = 0; return; }
        if (cooldown > 0) { cooldown--; return; }

        double target = cfg.val("adaptTarget");
        int cap = mc.options.getMaxFps().getValue();
        if (cap < 260) target = Math.min(target, cap * 0.95); // jangan salahin limiter FPS bikinan sendiri
        double avg = PerfStats.avgFps(), low = PerfStats.low1Fps();
        if (avg <= 0) return;

        if (low < target * 0.80 || avg < target * 0.88) { badSec++; goodSec = 0; }
        else if (avg > target * 1.30 && low > target * 0.95) { goodSec++; badSec = 0; }
        else { badSec = 0; goodSec = 0; }

        if (badSec >= 3 && level < 3) set(mc, level + 1);
        else if (goodSec >= 12 && level > 0) set(mc, level - 1);
    }

    private static void set(MinecraftClient mc, int lv) {
        level = lv;
        badSec = 0;
        goodSec = 0;
        cooldown = 6; // tunggu statistik FPS "ngejar" setelah perubahan
        applyNow();
        if (mc.player != null) mc.player.sendMessage(Text.literal("[RS] Adaptive Performance: level " + lv), true);
    }

    private static void applyNow() {
        ParticleFilter.refresh();
        EntityCulling.refresh();
        BlockEntityCulling.refresh();
    }

    private Adaptive() {}
}
