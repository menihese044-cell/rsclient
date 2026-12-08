package dev.rsclient;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.ParticlesMode;
import net.minecraft.client.option.SimpleOption;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;

/** Logic tick (20x/detik, bukan per-frame) buat fitur visual & FPS. Tanpa mixin = aman buat Sodium/Iris. */
public final class Features {
    private static boolean nvApplied, dynActive, zoomActive, particlesApplied;
    private static int savedFps, savedFov, tickCount;
    private static ParticlesMode savedParticles;

    public static void tick(MinecraftClient mc) {
        RsConfig cfg = RsConfig.get();

        while (RsClientMod.openGui.wasPressed()) {
            if (mc.currentScreen == null) mc.setScreen(new RsScreen());
        }

        fullbright(mc, cfg);
        zoom(mc, cfg);
        dynamicFps(mc, cfg);
        particles(mc, cfg);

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

    /** Dynamic FPS = FPS diturunin pas window nggak fokus (alt-tab), balik normal pas fokus lagi. */
    private static void dynamicFps(MinecraftClient mc, RsConfig cfg) {
        SimpleOption<Integer> fps = mc.options.getMaxFps();
        boolean away = !mc.isWindowFocused();
        if (cfg.on("dynamicFps") && away) {
            if (!dynActive) { savedFps = fps.getValue(); dynActive = true; }
            int t = (int) cfg.val("dynamicFpsLimit");
            if (fps.getValue() != t) fps.setValue(t);
        } else if (dynActive) {
            fps.setValue(savedFps);
            dynActive = false;
        }
    }

    /** Clean Particles = pakai opsi partikel bawaan (Decreased/Minimal), dibalikin kalau dimatiin. */
    private static void particles(MinecraftClient mc, RsConfig cfg) {
        SimpleOption<ParticlesMode> po = mc.options.getParticles();
        if (cfg.on("cleanParticles")) {
            ParticlesMode target = cfg.val("particleLevel") >= 1
                    ? ParticlesMode.MINIMAL : ParticlesMode.DECREASED;
            if (!particlesApplied) { savedParticles = po.getValue(); particlesApplied = true; }
            if (po.getValue() != target) po.setValue(target);
        } else if (particlesApplied) {
            po.setValue(savedParticles);
            particlesApplied = false;
        }
    }

    /** Tombol di GUI: setelan ringan buat PC kentang. */
    public static void lowEndPreset(MinecraftClient mc) {
        mc.options.getViewDistance().setValue(8);
        mc.options.getSimulationDistance().setValue(6);
        mc.options.getEntityDistanceScaling().setValue(0.75);
        mc.options.write();
    }

    private Features() {}
}
