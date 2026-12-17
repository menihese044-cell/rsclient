package dev.rsclient;

import java.util.Arrays;

/**
 * Profil game sekali klik: ngatur toggle HUD/combat + Clean Visual sesuai gaya main.
 * Nggak nyentuh setelan video (render distance, dll) dan nggak ngubah toggle yang nggak ada di daftar.
 */
public final class GameProfiles {
    public static final String[] NAMES = {"Sword PvP", "UHC", "Survival", "Low-End"};

    private static final String[][] ON = {
            {"targetHud", "hitIndicator", "crosshair", "armor", "durability", "effects",
                    "fps", "cps", "keystrokes", "zoom", "dynamicFps"},
            {"targetHud", "hitIndicator", "armor", "durability", "effects",
                    "fps", "coords", "direction", "invhud", "dynamicFps"},
            {"armor", "durability", "effects", "fps", "coords", "direction", "invhud", "dynamicFps"},
            {"fps", "dynamicFps", "menuFpsCap", "dropCull", "decorCull", "occCull",
                    "entLimiter", "beCull", "adaptive", "noShadows", "noClouds"}
    };

    /** Clean Visual per profil: 0 Off, 1 Balanced, 2 Low. */
    private static final int[] CLEAN = {1, 1, 0, 2};

    /** Toggle yang disentuh profil. Yang di luar daftar ini dibiarin seperti sekarang. */
    private static final String[] AFFECTED = {
            "targetHud", "hitIndicator", "crosshair", "sideShield", "zoom",
            "fps", "cps", "keystrokes", "armor", "durability", "effects", "ping",
            "coords", "direction", "invhud", "dynamicFps",
            "dropCull", "decorCull", "occCull", "entLimiter", "beCull", "adaptive",
            "noShadows", "noClouds", "menuFpsCap"};

    public static void apply(int idx) {
        if (idx < 0 || idx >= NAMES.length) return;
        RsConfig c = RsConfig.get();
        var on = Arrays.asList(ON[idx]);
        for (String id : AFFECTED) c.set(id, on.contains(id));
        c.setVal("cleanVisual", CLEAN[idx]);
        RsConfig.save();
    }

    private GameProfiles() {}
}
