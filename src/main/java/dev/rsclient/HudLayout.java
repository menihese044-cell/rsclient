package dev.rsclient;

import java.util.List;

/** Daftar grup HUD yang bisa digeser + posisi default-nya. Offset disimpan di config (pos_<id>_x/y). */
public final class HudLayout {
    public static final class G {
        public final String id, label, kx, ky;
        public final int w, h;
        public final double fx, fy; // titik pivot skala (0..1 dalam kotak)

        G(String id, String label, int w, int h, double fx, double fy) {
            this.id = id; this.label = label; this.w = w; this.h = h; this.fx = fx; this.fy = fy;
            this.kx = "pos_" + id + "_x";
            this.ky = "pos_" + id + "_y";
        }
    }

    public static final List<G> ALL = List.of(
            new G("info", "Info panel", 110, 48, 0, 0),
            new G("keys", "Keystrokes", 64, 62, 0, 1),
            new G("effects", "Potion Effects", 110, 33, 0, 0),
            new G("armor", "Armor Status", 22, 76, 1, 1),
            new G("inv", "Inventory HUD", 166, 58, 1, 0.5),
            new G("target", "Target HUD", 124, 32, 0, 0),
            new G("shield", "Side Shield", 24, 24, 0, 0.5),
            new G("perf", "Perf Stats", 100, 48, 0, 0),
            new G("stats", "Stats lengkap", 150, 200, 0, 0),
            new G("day", "Siklus hari", 120, 14, 0, 0)
    );

    public static G get(String id) {
        for (G g : ALL) if (g.id.equals(id)) return g;
        return null;
    }

    /** Pojok kiri-atas default tiap grup (sebelum skala dan offset). */
    public static double[] topLeft(String id, int sw, int sh) {
        return switch (id) {
            case "info" -> new double[]{6, 6};
            case "keys" -> new double[]{6, sh - 72};
            case "effects" -> new double[]{6, 72};
            case "armor" -> new double[]{sw - 27, sh - 97};
            case "inv" -> new double[]{sw - 173, sh / 2.0 - 30};
            case "target" -> new double[]{sw / 2.0 + 18, sh / 2.0 + 12};
            case "shield" -> new double[]{3, sh / 2.0 + 7};
            case "perf" -> new double[]{sw - 112, 6};
            case "stats" -> new double[]{6, sh / 2.0 - 100};
            case "day" -> new double[]{sw / 2.0 - 60, 24};
            default -> new double[]{0, 0};
        };
    }

    /** Kotak grup di layar setelah skala + offset: {x, y, w, h}. */
    public static double[] box(G g, int sw, int sh, float s, double ox, double oy) {
        double[] tl = topLeft(g.id, sw, sh);
        double px = tl[0] + g.fx * g.w, py = tl[1] + g.fy * g.h;
        return new double[]{px + (tl[0] - px) * s + ox, py + (tl[1] - py) * s + oy, g.w * s, g.h * s};
    }

    public static void resetPositions() {
        RsConfig c = RsConfig.get();
        for (G g : ALL) { c.setVal(g.kx, 0); c.setVal(g.ky, 0); }
    }

    private HudLayout() {}
}
