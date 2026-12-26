package dev.rsclient;

import java.util.List;

/** Daftar semua modul + slider. Nambah modul baru = nambah 1 baris di sini. */
public final class Modules {
    public record Toggle(String id, String name, String category, boolean def) {}
    public record Slider(String id, String name, String category,
                         double min, double max, double def, boolean integer, String[] labels) {}

    public static final List<Toggle> TOGGLES = List.of(
            // Combat
            new Toggle("targetHud", "Target HUD", "Combat", false),
            new Toggle("hitIndicator", "Hit Indicator", "Combat", false),
            new Toggle("crosshair", "Custom Crosshair", "Combat", false),
            new Toggle("sideShield", "Side Shield", "Combat", false),
            // Visuals
            new Toggle("fullbright", "Fullbright", "Visuals", false),
            new Toggle("zoom", "Zoom (hold C)", "Visuals", true),
            new Toggle("cleanParticles", "Clean Particles (vanilla level)", "Visuals", false),
            new Toggle("blockOutline", "Block Outline (garis blok yang dibidik)", "Visuals", true),
            new Toggle("blockOutlineFill", "Block Outline: pakai fill", "Visuals", false),
            new Toggle("blockOutlineGlow", "Block Outline: glow", "Visuals", true),
            new Toggle("hideExplosion", "Custom: hide Explosion", "Visuals", false),
            new Toggle("hideSmoke", "Custom: hide Smoke", "Visuals", false),
            new Toggle("hideFire", "Custom: hide Fire", "Visuals", false),
            new Toggle("hidePotion", "Custom: hide Potion", "Visuals", false),
            new Toggle("hideDamage", "Custom: hide Damage", "Visuals", false),
            new Toggle("hideBlock", "Custom: hide Block", "Visuals", false),
            new Toggle("hideWater", "Custom: hide Water", "Visuals", false),
            new Toggle("hideWeather", "Custom: hide Weather", "Visuals", false),
            new Toggle("hideEnchant", "Custom: hide Enchantment", "Visuals", false),
            new Toggle("hideCrit", "Custom: hide Critical Hit", "Visuals", false),
            new Toggle("hideTotem", "Custom: hide Totem", "Visuals", false),
            new Toggle("hideEndRod", "Custom: hide End Rod", "Visuals", false),
            new Toggle("hideHeart", "Custom: hide Heart", "Visuals", false),
            new Toggle("hideNote", "Custom: hide Note", "Visuals", false),
            new Toggle("hideSweep", "Custom: hide Sweep Attack", "Visuals", false),
            new Toggle("hideFirework", "Custom: hide Firework", "Visuals", false),
            new Toggle("hideSoul", "Custom: hide Soul", "Visuals", false),
            new Toggle("hideSnow", "Custom: hide Snowflake", "Visuals", false),
            // HUD
            new Toggle("fps", "FPS Display", "HUD", true),
            new Toggle("cps", "CPS Counter", "HUD", false),
            new Toggle("keystrokes", "Keystrokes", "HUD", false),
            new Toggle("armor", "Armor Status", "Survival", true),
            new Toggle("durability", "Durability Warning", "Survival", true),
            new Toggle("effects", "Potion Effects", "Survival", true),
            new Toggle("hudShadow", "HUD Text Shadow", "HUD", true),
            new Toggle("hudBar", "HUD Accent Bar", "HUD", true),
            new Toggle("ping", "Ping Display", "HUD", false),
            new Toggle("coords", "Coordinates", "Survival", true),
            new Toggle("direction", "Direction HUD", "Survival", true),
            new Toggle("invhud", "Inventory HUD (27 slot)", "Survival", true),
            // Performance
            new Toggle("adaptive", "Adaptive Performance (auto saat FPS anjlok)", "Performance", true),
            new Toggle("entLimiter", "Entity Limiter (batas mob sejenis digambar)", "Performance", true),
            new Toggle("beCull", "Block Entity Culling (chest/sign/bed/dll)", "Performance", true),
            new Toggle("beOcc", "Block Entity di balik tembok disembunyiin", "Performance", true),
            new Toggle("occCull", "Occlusion Culling (entity di balik tembok)", "Performance", true),
            new Toggle("occPlayers", "Occlusion termasuk pemain (hati2 PvP)", "Performance", false),
            new Toggle("noClouds", "No Clouds (awan hilang)", "Performance", false),
            new Toggle("noShadows", "No Shadows (entity + smooth light)", "Performance", false),
            new Toggle("noStars", "No Stars (bintang hilang)", "Performance", false),
            new Toggle("dropCull", "Drop Culling (item/XP jauh)", "Performance", true),
            new Toggle("decorCull", "Decor Culling (frame/stand/lukisan)", "Performance", true),
            new Toggle("menuFpsCap", "Menu FPS Cap", "Performance", false),
            new Toggle("perfStats", "Perf Stats HUD (avg / 1% low)", "Performance", false),
            new Toggle("statsFull", "FPS: statistik lengkap", "HUD", true),
            new Toggle("dayCycle", "Survival: hitung mundur siang/malam", "Survival", true),
            // Settings
            new Toggle("dynamicFps", "Dynamic FPS", "Settings", true),
            new Toggle("mainMenu", "Custom Main Menu (restart game)", "Settings", false),
            new Toggle("menuVideo", "Menu Video Background", "Settings", true),
            new Toggle("menuSkinPanel", "Panel karakter di main menu", "Settings", true)
    );

    public static final List<Slider> SLIDERS = List.of(
            // Combat
            new Slider("crosshairStyle", "Crosshair Style", "Combat", 0, 2, 0, true,
                    new String[]{"Cross", "Dot", "Circle"}),
            new Slider("crosshairColor", "Crosshair Color", "Combat", 0, 4, 1, true,
                    new String[]{"White", "Purple", "Cyan", "Red", "Green"}),
            new Slider("crosshairSize", "Crosshair Size", "Combat", 2, 12, 5, true, null),
            new Slider("crosshairGap", "Crosshair Gap", "Combat", 0, 8, 2, true, null),
            // Visuals
            new Slider("zoomFov", "Zoom FOV", "Visuals", 30, 70, 30, true, null),
            new Slider("blockOutlinePreset", "Warna garis", "Visuals", 0, 5, 0, true,
                    new String[]{"Purple", "Cyan", "Red", "Green", "White", "Custom RGB"}),
            new Slider("blockOutlineR", "Garis Custom R", "Visuals", 0, 255, 255, true, null),
            new Slider("blockOutlineG", "Garis Custom G", "Visuals", 0, 255, 255, true, null),
            new Slider("blockOutlineB", "Garis Custom B", "Visuals", 0, 255, 255, true, null),
            new Slider("blockOutlineThickness", "Ketebalan garis", "Visuals", 1, 5, 2, true, null),
            new Slider("blockOutlineAlpha", "Transparansi garis %", "Visuals", 20, 100, 100, true, null),
            new Slider("blockOutlineFillPreset", "Warna fill", "Visuals", 0, 6, 0, true,
                    new String[]{"Purple", "Cyan", "Red", "Green", "White", "Sama kayak garis", "Custom RGB"}),
            new Slider("blockOutlineFillAlpha", "Transparansi fill %", "Visuals", 0, 100, 35, true, null),
            new Slider("blockOutlineFillR", "Fill Custom R", "Visuals", 0, 255, 255, true, null),
            new Slider("blockOutlineFillG", "Fill Custom G", "Visuals", 0, 255, 255, true, null),
            new Slider("blockOutlineFillB", "Fill Custom B", "Visuals", 0, 255, 255, true, null),
            new Slider("particleLevel", "Particle Level", "Visuals", 0, 1, 0, true,
                    new String[]{"Decreased", "Minimal"}),
            new Slider("cleanVisual", "Clean Visual", "Visuals", 0, 3, 0, true,
                    new String[]{"Off", "Balanced", "Low (max FPS)", "Custom"}),
            new Slider("weather", "Weather Changer", "Visuals", 0, 3, 0, true,
                    new String[]{"Default", "Clear", "Rain", "Thunder"}),
            new Slider("timeMode", "Time Changer", "Visuals", 0, 5, 0, true,
                    new String[]{"Default", "Day", "Noon", "Sunset", "Night", "Cycle"}),
            // HUD
            new Slider("hudOpacity", "HUD Opacity %", "HUD", 0, 100, 45, true, null),
            new Slider("hudScale", "HUD Size %", "HUD", 50, 200, 100, true, null),
            new Slider("hudBgStyle", "HUD Background", "HUD", 0, 2, 0, true,
                    new String[]{"Solid", "Glass", "None"}),
            new Slider("hudTextColor", "HUD Text Color", "HUD", 0, 2, 0, true,
                    new String[]{"White", "Light Gray", "Accent"}),
            new Slider("durabilityPct", "Warn below %", "Survival", 5, 50, 10, true, null),
            // Performance
            new Slider("perfProfile", "Performance Profile", "Performance", 0, 3, 1, true,
                    new String[]{"Ultra Performance", "Balanced", "Visual Quality", "Custom"}),
            new Slider("particleBudget", "Particle Budget (0=off)", "Performance", 0, 1000, 400, true, null),
            new Slider("dropDist", "Drop Cull Distance", "Performance", 8, 64, 32, true, null),
            new Slider("decorDist", "Decor Cull Distance", "Performance", 16, 96, 48, true, null),
            new Slider("adaptTarget", "Adaptive target FPS", "Performance", 30, 240, 60, true, null),
            new Slider("entLimit", "Entity Limiter max per jenis", "Performance", 10, 200, 48, true, null),
            new Slider("limitSafe", "Limiter: zona aman (blok)", "Performance", 6, 32, 12, true, null),
            new Slider("beDist", "Block Entity Cull Distance", "Performance", 16, 96, 48, true, null),
            new Slider("occDist", "Occlusion min distance", "Performance", 6, 48, 14, true, null),
            new Slider("menuFps", "Menu FPS Cap value", "Performance", 15, 120, 60, true, null),
            // Settings
            new Slider("accentPreset", "Accent Color", "Settings", 0, 6, 0, true,
                    new String[]{"Purple", "Cyan", "Red", "Green", "White", "Gold", "Custom RGB"}),
            new Slider("accentR", "Custom Red", "Settings", 0, 255, 179, true, null),
            new Slider("accentG", "Custom Green", "Settings", 0, 255, 136, true, null),
            new Slider("accentB", "Custom Blue", "Settings", 0, 255, 255, true, null),
            new Slider("menuDim", "Menu Video Dim %", "Settings", 0, 80, 25, true, null),
            new Slider("guiOpacity", "GUI Opacity %", "Settings", 20, 95, 62, true, null),
            new Slider("menuSkin", "Skin di main menu (0 = default)", "Settings", 0, 20, 0, true, null),
            new Slider("dynamicFpsLimit", "Background FPS", "Settings", 10, 60, 15, true, null)
    );

    public static boolean defToggle(String id) {
        for (Toggle t : TOGGLES) if (t.id().equals(id)) return t.def();
        return false;
    }

    public static double defValue(String id) {
        for (Slider s : SLIDERS) if (s.id().equals(id)) return s.def();
        if (id.equals("perfApplied")) return 1; // = Balanced, supaya launch pertama nggak ngubah setelan video pemain
        return 0;
    }

    private Modules() {}
}
