package dev.rsclient;

/**
 * Anggaran raycast occlusion per tick (dipakai bareng entity & block entity). Biar biaya culling
 * nggak ikut naik waktu banyak mob / chest di sekitar. Makin tinggi level Adaptive, makin kecil anggarannya.
 */
public final class CullBudget {
    private static int used;
    private static int max = 96;

    /** Dipanggil tiap tick. */
    public static void newTick(int adaptLevel) {
        used = 0;
        max = adaptLevel <= 0 ? 96 : (adaptLevel == 1 ? 72 : (adaptLevel == 2 ? 48 : 24));
    }

    /** Ambil anggaran sebanyak cost ray. false = habis, pakai hasil lama / anggap terlihat. */
    public static boolean take(int cost) {
        if (used + cost > max) return false;
        used += cost;
        return true;
    }

    private CullBudget() {}
}
