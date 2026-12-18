package dev.rsclient;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.client.option.SimpleOption;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;

/** Logic tick (20x/detik, bukan per-frame) buat fitur visual & FPS. Tanpa mixin = aman buat Sodium/Iris. */
public final class Features {
    private static boolean nvApplied, dynActive, zoomActive, particlesApplied;
    private static int savedFps, savedFov, tickCount;
    private static Enum<?> savedParticles;

    /** True kalau night vision yang aktif itu buatan Fullbright (biar nggak muncul di Potion Effects). */
    public static boolean fakeNightVision() { return nvApplied; }

    public static void tick(MinecraftClient mc) {
        RsConfig cfg = RsConfig.get();

        while (RsClientMod.openGui.wasPressed()) {
            if (mc.currentScreen == null) mc.setScreen(new RsScreen());
        }

        fullbright(mc, cfg);
        zoom(mc, cfg);
        dynamicFps(mc, cfg);
        particles(mc, cfg);
        weather(mc, cfg);
        profileTick(mc, cfg);
        visualSwaps(mc, cfg);
        EntityCulling.tick();
        CullBudget.newTick(Adaptive.level);
        BlockEntityCulling.tick();
        Adaptive.tick(mc, cfg);
        ParticleFilter.newTick();
        PerfStats.tick(mc);

        if (tickCount % 10 == 0) { ParticleFilter.refresh(); EntityCulling.refresh(); BlockEntityCulling.refresh(); }
        if (++tickCount % 100 == 0) RsConfig.saveIfDirty();
    }

    /** Fullbright = night vision client-side (visual doang, server nggak tau). */
    private static void fullbright(MinecraftClient mc, RsConfig cfg) {
        ClientPlayerEntity p = mc.player;
        if (p == null) { nvApplied = false; return; }
        if (cfg.on("fullbright")) {
            StatusEffectInstance cur = p.getStatusEffect(StatusEffects.NIGHT_VISION);
            if (cur == null || (nvApplied && cur.getDuration() < 4000)) {
                p.addStatusEffect(new StatusEffectInstance(
                        StatusEffects.NIGHT_VISION, 20000, 0, false, false, false));
                nvApplied = true;
            }
        } else if (nvApplied) {
            p.removeStatusEffect(StatusEffects.NIGHT_VISION);
            nvApplied = false;
        }
    }

    /** Zoom = tahan C, FOV diturunin lalu dibalikin pas lepas. */
    private static void zoom(MinecraftClient mc, RsConfig cfg) {
        SimpleOption<Integer> fov = mc.options.getFov();
        boolean want = cfg.on("zoom") && mc.player != null && mc.currentScreen == null
                && RsClientMod.zoomKey.isPressed();
        if (want) {
            if (!zoomActive) { savedFov = fov.getValue(); zoomActive = true; }
            int target = (int) cfg.val("zoomFov");
            if (fov.getValue() != target) fov.setValue(target);
        } else if (zoomActive) {
            fov.setValue(savedFov);
            zoomActive = false;
        }
    }

    /**
     * Dynamic FPS = FPS diturunin pas window nggak fokus (alt-tab) ATAU pas menu/pause kebuka (Menu FPS Cap),
     * balik normal setelahnya. Nggak pernah NAIKIN FPS di atas setelan pemain.
     */
    private static void dynamicFps(MinecraftClient mc, RsConfig cfg) {
        SimpleOption<Integer> fps = mc.options.getMaxFps();
        Screen sc = mc.currentScreen;
        boolean menu = sc != null && !(sc instanceof RsScreen) && !(sc instanceof HudEditorScreen);
        int want = -1;
        if (cfg.on("dynamicFps") && !mc.isWindowFocused()) want = (int) cfg.val("dynamicFpsLimit");
        else if (cfg.on("menuFpsCap") && menu) want = (int) cfg.val("menuFps");
        int cur = dynActive ? savedFps : fps.getValue();
        if (want > 0 && want < cur) {
            if (!dynActive) { savedFps = fps.getValue(); dynActive = true; }
            if (fps.getValue() != want) fps.setValue(want);
        } else if (dynActive) {
            fps.setValue(savedFps);
            dynActive = false;
        }
    }

    /** Clean Particles = pakai opsi partikel bawaan (Decreased/Minimal), dibalikin kalau dimatiin. */
    private static void particles(MinecraftClient mc, RsConfig cfg) {
        setParticles(mc.options.getParticles(), cfg);
    }

    // Generic biar nggak perlu nulis nama class enum-nya (nama itu beda-beda tiap versi).
    @SuppressWarnings("unchecked")
    private static <E extends Enum<E>> void setParticles(SimpleOption<E> po, RsConfig cfg) {
        if (cfg.on("cleanParticles")) {
            E[] all = po.getValue().getDeclaringClass().getEnumConstants();
            int idx = Math.min(all.length - 1, cfg.val("particleLevel") >= 1 ? 2 : 1);
            E target = all[idx]; // urutan enum: ALL(0), DECREASED(1), MINIMAL(2)
            if (!particlesApplied) { savedParticles = po.getValue(); particlesApplied = true; }
            if (po.getValue() != target) po.setValue(target);
        } else if (particlesApplied) {
            po.setValue((E) savedParticles);
            particlesApplied = false;
        }
    }

    /** Weather Changer = cuma di client (visual). 0 Default, 1 Clear, 2 Rain, 3 Thunder. */
    private static void weather(MinecraftClient mc, RsConfig cfg) {
        int mode = (int) cfg.val("weather");
        ClientWorld w = mc.world;
        if (mode == 0 || w == null) return;
        w.setRainGradient(mode == 1 ? 0f : 1f);
        w.setThunderGradient(mode == 3 ? 1f : 0f);
    }

    // ------------------------------------------------------------ Performance Profiles
    // urutan: view, sim, entityScale, biomeBlend, mipmap, cloud(0 off/1 fast/2 fancy), graphics(0 fast/1 fancy),
    //         shadows, cleanVisual, particleBudget, dropCull, dropDist, decorCull, decorDist, menuFps,
    //         chunkBuilder(0 threaded/1 semi/2 blocking), noClouds, noShadows, occCull
    private static final double[][] PRESETS = {
            {8, 5, 0.5, 0, 2, 0, 0, 0, 2, 200, 1, 20, 1, 32, 30, 0, 1, 1, 1},   // Ultra Performance
            {12, 8, 1.0, 1, 2, 1, 1, 1, 1, 400, 1, 32, 1, 48, 60, 1, 0, 0, 1},  // Balanced (default)
            {16, 10, 1.5, 3, 4, 2, 1, 1, 0, 0, 0, 32, 0, 48, 60, 2, 0, 0, 0},   // Visual Quality
    };

    /** Profil cuma diterapkan saat pemain MENGGANTINYA (bukan tiap launch), biar setelan manual nggak ketimpa. */
    private static void profileTick(MinecraftClient mc, RsConfig cfg) {
        int p = (int) cfg.val("perfProfile");
        int applied = (int) cfg.val("perfApplied");
        if (p == applied) return;
        cfg.setVal("perfApplied", p);
        applyProfile(mc, p);
    }

    public static void applyProfile(MinecraftClient mc, int p) {
        if (p < 0 || p >= PRESETS.length) return; // 3 = Custom: nggak ngubah apa-apa
        double[] v = PRESETS[p];
        var o = mc.options;
        o.getViewDistance().setValue((int) v[0]);
        o.getSimulationDistance().setValue((int) v[1]);
        o.getEntityDistanceScaling().setValue(v[2]);
        o.getBiomeBlendRadius().setValue((int) v[3]);
        o.getMipmapLevels().setValue((int) v[4]);
        setEnum(o.getCloudRenderMode(), (int) v[5]);
        setEnum(o.getPreset(), (int) v[6]);
        o.getEntityShadows().setValue(v[7] > 0);
        RsConfig c = RsConfig.get();
        c.setVal("cleanVisual", v[8]);
        c.setVal("particleBudget", v[9]);
        c.set("dropCull", v[10] > 0);
        c.setVal("dropDist", v[11]);
        c.set("decorCull", v[12] > 0);
        c.setVal("decorDist", v[13]);
        c.setVal("menuFps", v[14]);
        c.set("noClouds", v[16] > 0);
        c.set("noShadows", v[17] > 0);
        c.set("occCull", v[18] > 0);
        o.write();
    }

    // ------------------------------------------------------------ No Clouds / No Shadows (opsi video bawaan)
    private static final class Swap { boolean applied; Object saved; }
    private static final Swap CLOUDS = new Swap(), SHADOWS = new Swap(), AO = new Swap();

    private static void visualSwaps(MinecraftClient mc, RsConfig cfg) {
        swap(mc.options.getCloudRenderMode(), cfg.on("noClouds"), CLOUDS);
        boolean ns = cfg.on("noShadows");
        swap(mc.options.getEntityShadows(), ns, SHADOWS); // bayangan entity
        swap(mc.options.getAo(), ns, AO);                  // smooth lighting (bayangan halus antar blok)
    }

    /** Matikan opsi (Boolean -> false, enum -> konstanta pertama = OFF), balikin ke nilai asli kalau dimatiin. */
    @SuppressWarnings("unchecked")
    private static <T> void swap(SimpleOption<T> o, boolean want, Swap s) {
        if (want) {
            if (!s.applied) { s.saved = o.getValue(); s.applied = true; }
            T cur = o.getValue();
            T off = cur;
            if (cur instanceof Boolean) off = (T) Boolean.FALSE;
            else if (cur instanceof Enum<?> en) off = (T) en.getDeclaringClass().getEnumConstants()[0];
            if (!off.equals(cur)) o.setValue(off);
        } else if (s.applied) {
            o.setValue((T) s.saved);
            s.applied = false;
        }
    }

    /** Set opsi enum tanpa nulis nama class-nya (nama beda-beda tiap versi). */
    private static <E extends Enum<E>> void setEnum(SimpleOption<E> o, int idx) {
        E[] all = o.getValue().getDeclaringClass().getEnumConstants();
        o.setValue(all[Math.max(0, Math.min(all.length - 1, idx))]);
    }

    /** Tombol di GUI: setelan ringan buat PC kentang. */
    /** Mode ringan: matiin fitur tambahan RS yang makan CPU atau render. Buat ngecek mana yang bikin lag. */
    public static void lightMode() {
        RsConfig c = RsConfig.get();
        for (String id : new String[]{"occCull", "beOcc", "beCull", "entLimiter", "adaptive", "menuFpsCap",
                "dropCull", "decorCull", "blockOutlineFill", "blockOutlineGlow", "menuVideo", "perfStats"}) {
            c.set(id, false);
        }
        RsConfig.save();
    }

    public static void lowEndPreset(MinecraftClient mc) {
        mc.options.getViewDistance().setValue(8);
        mc.options.getSimulationDistance().setValue(6);
        mc.options.getEntityDistanceScaling().setValue(0.75);
        mc.options.write();
    }

    private Features() {}
}
