package dev.rsclient;

import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleType;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;

import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Clean Visual: nyaring partikel per kategori. Kategori tiap jenis partikel di-cache (cuma dihitung sekali),
 * dan daftar yang disembunyiin di-refresh dari tick, bukan tiap partikel -> murah.
 * Indikator PvP (Damage + Critical Hit) TIDAK ikut disembunyiin di preset Balanced/Low.
 */
public final class ParticleFilter {
    private static final int NONE = -1, EXPLOSION = 0, SMOKE = 1, FIRE = 2, POTION = 3, DAMAGE = 4,
            BLOCK = 5, WATER = 6, WEATHER = 7, ENCHANT = 8, CRIT = 9, COUNT = 10;

    private static final Map<ParticleType<?>, Integer> CACHE = new ConcurrentHashMap<>();
    private static volatile boolean[] hidden = new boolean[COUNT];
    private static volatile boolean any = false;
    private static volatile int budget = 0; // 0 = nonaktif
    private static int spawned = 0;

    /** Dipanggil dari tick (tiap ~10 tick) buat baca config terbaru. */
    public static void refresh() {
        RsConfig c = RsConfig.get();
        int mode = (int) c.val("cleanVisual"); // 0 Off, 1 Balanced, 2 Low, 3 Custom
        int lv = Adaptive.level;
        if (mode != 3 && lv > 0) mode = Math.max(mode, lv >= 3 ? 2 : (lv == 2 ? 1 : 0));
        boolean[] h = new boolean[COUNT];
        switch (mode) {
            case 1 -> { h[SMOKE] = true; h[FIRE] = true; h[BLOCK] = true; h[WATER] = true; h[WEATHER] = true; }
            case 2 -> { Arrays.fill(h, true); h[DAMAGE] = false; h[CRIT] = false; }
            case 3 -> {
                h[EXPLOSION] = c.on("hideExplosion");
                h[SMOKE] = c.on("hideSmoke");
                h[FIRE] = c.on("hideFire");
                h[POTION] = c.on("hidePotion");
                h[DAMAGE] = c.on("hideDamage");
                h[BLOCK] = c.on("hideBlock");
                h[WATER] = c.on("hideWater");
                h[WEATHER] = c.on("hideWeather");
                h[ENCHANT] = c.on("hideEnchant");
                h[CRIT] = c.on("hideCrit");
            }
            default -> { }
        }
        boolean a = false;
        for (boolean b : h) a |= b;
        hidden = h;
        any = a;
        int b = (int) c.val("particleBudget");
        if (lv > 0) { int cap = lv == 1 ? 250 : (lv == 2 ? 120 : 60); b = b <= 0 ? cap : Math.min(b, cap); }
        budget = b;
    }

    /** Reset hitungan partikel per tick (dipanggil dari tick). */
    public static void newTick() { spawned = 0; }

    /**
     * Dipanggil dari mixin tiap partikel mau dibuat. true = boleh muncul.
     * Particle Budget: batas jumlah partikel baru per tick. Indikator PvP (crit/damage) SELALU lolos.
     */
    public static boolean allow(ParticleEffect effect) {
        int bud = budget;
        if (!any && bud <= 0) return true;
        ParticleType<?> t = effect.getType();
        int cat = CACHE.computeIfAbsent(t, ParticleFilter::catOf);
        if (cat >= 0 && hidden[cat]) return false;
        if (bud > 0 && cat != CRIT && cat != DAMAGE) {
            if (++spawned > bud) return false;
        }
        return true;
    }

    private static int catOf(ParticleType<?> t) {
        Identifier id = Registries.PARTICLE_TYPE.getId(t);
        if (id == null) return NONE;
        return switch (id.getPath()) {
            case "explosion", "explosion_emitter" -> EXPLOSION;
            case "smoke", "large_smoke", "campfire_cosy_smoke", "campfire_signal_smoke", "white_smoke" -> SMOKE;
            case "flame", "small_flame", "soul_fire_flame", "lava" -> FIRE;
            case "effect", "entity_effect", "instant_effect", "witch" -> POTION;
            case "damage_indicator" -> DAMAGE;
            case "block", "falling_dust", "dust_pillar" -> BLOCK;
            case "splash", "bubble", "bubble_pop", "bubble_column_up", "current_down",
                 "dripping_water", "falling_water", "fishing", "underwater", "dolphin" -> WATER;
            case "rain" -> WEATHER;
            case "enchant" -> ENCHANT;
            case "crit", "enchanted_hit" -> CRIT;
            default -> NONE;
        };
    }

    private ParticleFilter() {}
}
