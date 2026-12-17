package dev.rsclient;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;

/**
 * Time Changer (client-side): jam langit diatur di sisi lu aja. Server tetap jalan normal.
 * Mode 0 (Default) nggak mengubah apa pun. Server ngirim jam lagi tiap detik, jadi balik normal otomatis.
 */
public final class TimeChanger {
    private static final long[] FIXED = {1000, 6000, 12000, 14000}; // Day, Noon, Sunset, Night
    private static long cycle;

    public static void tick(MinecraftClient mc) {
        ClientWorld w = mc.world;
        if (w == null) return;
        int mode = (int) RsConfig.get().val("timeMode");
        if (mode <= 0 || mode > 5) { cycle = 0; return; }
        if (!(w.getLevelProperties() instanceof ClientWorld.Properties p)) return;
        long t;
        if (mode == 5) {
            cycle = (cycle + 12) % 24000L; // satu hari penuh ~ 40 detik
            t = cycle;
        } else {
            t = FIXED[mode - 1];
        }
        p.setTimeOfDay(t);
    }

    private TimeChanger() {}
}
