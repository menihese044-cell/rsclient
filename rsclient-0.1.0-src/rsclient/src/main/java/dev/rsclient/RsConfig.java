package dev.rsclient;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/** Config JSON di .minecraft/config/rsclient.json. Disimpan saat GUI ditutup / tiap ~5 detik kalau berubah. */
public final class RsConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static RsConfig inst = new RsConfig();
    private static boolean dirty;

    public Map<String, Boolean> toggles = new LinkedHashMap<>();
    public Map<String, Double> values = new LinkedHashMap<>();

    public static RsConfig get() { return inst; }

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("rsclient.json");
    }

    public boolean on(String id) {
        Boolean b = toggles.get(id);
        return b != null ? b : Modules.defToggle(id);
    }

    public void set(String id, boolean v) { toggles.put(id, v); dirty = true; }

    public double val(String id) {
        Double d = values.get(id);
        return d != null ? d : Modules.defValue(id);
    }

    public void setVal(String id, double v) { values.put(id, v); dirty = true; }

    public static void load() {
        Path p = path();
        try {
            if (Files.exists(p)) {
                RsConfig c = GSON.fromJson(Files.readString(p), RsConfig.class);
                if (c != null) {
                    if (c.toggles == null) c.toggles = new LinkedHashMap<>();
                    if (c.values == null) c.values = new LinkedHashMap<>();
                    inst = c;
                }
            }
        } catch (Exception e) {
            RsClientMod.LOG.warn("Config rusak, pakai default", e);
        }
    }

    public static void save() {
        try {
            Files.writeString(path(), GSON.toJson(inst));
            dirty = false;
        } catch (IOException e) {
            RsClientMod.LOG.warn("Gagal save config", e);
        }
    }

    public static void saveIfDirty() { if (dirty) save(); }

    public static void reset() {
        inst = new RsConfig();
        save();
    }

    private RsConfig() {}
}
