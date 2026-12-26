package dev.rsclient;

import net.minecraft.client.MinecraftClient;

/**
 * Anggaran raycast occlusion per tick. Pas pemain ngebut (elytra / sprint-lompat), anggarannya dipangkas
 * dan occlusion dilewati, karena chunk lagi banyak kemuat dan hasil culling bakal cepat basi.
 */
public final class CullBudget {
    private static int used, lastUsed;
    private static int max = 96;
    private static boolean fast;

    /** Dipanggil tiap tick. */
    public static void newTick(int adaptLevel) {
        lastUsed = used;
        used = 0;
        MinecraftClient mc = MinecraftClient.getInstance();
        fast = mc.player != null && mc.player.getVelocity().lengthSquared() > 0.6;
        int base = adaptLevel <= 0 ? 96 : (adaptLevel == 1 ? 72 : (adaptLevel == 2 ? 48 : 24));
        max = fast ? Math.min(base, 16) : base;
    }

    /** true = pemain lagi ngebut, kerja culling dikurangin. */
    public static boolean fast() { return fast; }

    /** Ambil anggaran sebanyak cost ray. false = habis, pakai hasil lama / anggap terlihat. */
    public static boolean take(int cost) {
        if (used + cost > max) return false;
        used += cost;
        return true;
    }

    /** Pemakaian anggaran tick terakhir, buat statistik HUD. */
    public static String stats() { return lastUsed + "/" + max; }

    private CullBudget() {}
}
