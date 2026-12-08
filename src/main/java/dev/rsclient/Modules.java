package dev.rsclient;

import java.util.List;

/** Daftar semua modul + slider. Nambah modul baru = nambah 1 baris di sini. */
public final class Modules {
    public record Toggle(String id, String name, String category, boolean def) {}
    public record Slider(String id, String name, String category,
                         double min, double max, double def, boolean integer, String[] labels) {}

    public static final List<Toggle> TOGGLES = List.of(
            // Visuals
            new Toggle("fullbright", "Fullbright", "Visuals", false),
            new Toggle("zoom", "Zoom (hold C)", "Visuals", true),
            new Toggle("cleanParticles", "Clean Particles", "Visuals", false),
            // HUD
            new Toggle("fps", "FPS Display", "HUD", true),
            new Toggle("cps", "CPS Counter", "HUD", true),
            new Toggle("keystrokes", "Keystrokes", "HUD", true),
            new Toggle("ping", "Ping Display", "HUD", false),
            new Toggle("coords", "Coordinates", "HUD", false),
            new Toggle("direction", "Direction HUD", "HUD", false),
            new Toggle("invhud", "Inventory HUD (27 slot)", "HUD", false),
            // Settings
            new Toggle("dynamicFps", "Dynamic FPS", "Settings", true)
    );

    public static final List<Slider> SLIDERS = List.of(
            new Slider("zoomFov", "Zoom FOV", "Visuals", 30, 70, 30, true, null),
            new Slider("particleLevel", "Particle Level", "Visuals", 0, 1, 0, true,
                    new String[]{"Decreased", "Minimal"}),
            new Slider("hudOpacity", "HUD Opacity %", "HUD", 0, 100, 45, true, null),
            new Slider("dynamicFpsLimit", "Background FPS", "Settings", 10, 60, 15, true, null)
    );

    public static boolean defToggle(String id) {
        for (Toggle t : TOGGLES) if (t.id().equals(id)) return t.def();
        return false;
    }

    public static double defValue(String id) {
        for (Slider s : SLIDERS) if (s.id().equals(id)) return s.def();
        return 0;
    }

    private Modules() {}
}
