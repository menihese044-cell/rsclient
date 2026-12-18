package dev.rsclient;

/** Tema warna RS Client: sekali klik buat ganti warna aksen (dipakai menu, HUD, dan GUI). */
public final class Themes {
    public static final String[] NAMES = {"Purple", "Campfire", "Ocean", "Forest"};
    private static final int[] RGB = {0xB388FF, 0xFF9A3C, 0x3CC8FF, 0x6BDC78};

    public static void apply(int i) {
        int idx = Math.floorMod(i, NAMES.length);
        int rgb = RGB[idx];
        RsConfig c = RsConfig.get();
        c.setVal("accentR", (rgb >> 16) & 255);
        c.setVal("accentG", (rgb >> 8) & 255);
        c.setVal("accentB", rgb & 255);
        c.setVal("accentPreset", 6);
        c.setVal("themeIdx", idx);
        RsConfig.save();
    }

    public static void next() {
        apply((int) RsConfig.get().val("themeIdx") + 1);
    }

    public static String current() {
        return NAMES[Math.floorMod((int) RsConfig.get().val("themeIdx"), NAMES.length)];
    }

    private Themes() {}
}
