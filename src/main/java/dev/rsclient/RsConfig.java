package dev.rsclient;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

/** Config JSON: config/rsclient.json (otomatis). Export/import lewat clipboard atau config/rsclient/. */
public final class RsConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Pattern POS_KEY = Pattern.compile("pos_[a-z]+_[xy]");
    private static final int MAX_IMPORT = 200_000;
    private static RsConfig inst = new RsConfig();
    private static boolean dirty;

    public Map<String, Boolean> toggles = new LinkedHashMap<>();
    public Map<String, Double> values = new LinkedHashMap<>();

    public static RsConfig get() { return inst; }

    private static Path cfgFile() { return FabricLoader.getInstance().getConfigDir().resolve("rsclient.json"); }
    private static Path dir() { return FabricLoader.getInstance().getConfigDir().resolve("rsclient"); }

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
        Path p = cfgFile();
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
            Path p = cfgFile();
            Files.createDirectories(p.getParent());
            Files.writeString(p, GSON.toJson(inst));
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

    /** Isi config sekarang sebagai JSON (buat disalin / diekspor). */
    public static String toJson() { return GSON.toJson(inst); }

    /** Simpan ekspor ke config/rsclient/export.json. Return path, atau null kalau gagal. */
    public static String exportFile() {
        try {
            Path p = dir().resolve("export.json");
            Files.createDirectories(p.getParent());
            Files.writeString(p, toJson());
            return p.toString();
        } catch (IOException e) {
            return null;
        }
    }

    /** Import dari config/rsclient/import.json. Return null = sukses, selain itu pesan singkat. */
    public static String importFile() {
        try {
            Path p = dir().resolve("import.json");
            if (!Files.exists(p)) return "import.json nggak ada";
            if (Files.size(p) > MAX_IMPORT) return "File kebesaran";
            return importJson(Files.readString(p));
        } catch (IOException e) {
            return "Gagal baca file";
        }
    }

    /**
     * Import = ganti semua setelan RS dengan isi JSON. Cuma kunci yang dikenal yang diterima,
     * angka di-clamp ke rentang slider. Return null = sukses, selain itu pesan singkat.
     */
    public static String importJson(String json) {
        if (json == null || json.isBlank()) return "Kosong";
        if (json.length() > MAX_IMPORT) return "Kebesaran";
        RsConfig in;
        try {
            in = GSON.fromJson(json, RsConfig.class);
        } catch (Exception e) {
            return "Format rusak";
        }
        if (in == null) return "Kosong";

        RsConfig out = new RsConfig();
        int n = 0;
        if (in.toggles != null) {
            for (Map.Entry<String, Boolean> e : in.toggles.entrySet()) {
                if (e.getValue() != null && isToggle(e.getKey())) {
                    out.toggles.put(e.getKey(), e.getValue());
                    n++;
                }
            }
        }
        if (in.values != null) {
            for (Map.Entry<String, Double> e : in.values.entrySet()) {
                String k = e.getKey();
                Double boxed = e.getValue();
                if (k == null || boxed == null) continue;
                double v = boxed;
                if (!Double.isFinite(v)) continue;
                Modules.Slider s = slider(k);
                if (s != null) {
                    double c = Math.max(s.min(), Math.min(s.max(), v));
                    out.values.put(k, s.integer() ? (double) Math.round(c) : c);
                    n++;
                } else if (POS_KEY.matcher(k).matches()) {
                    out.values.put(k, Math.max(-4000.0, Math.min(4000.0, v)));
                    n++;
                }
            }
        }
        if (n == 0) return "Nggak ada setelan yang cocok";
        // Import nggak boleh ikut ngubah profil performa (render distance dll) secara diam-diam.
        out.values.put("perfApplied", out.val("perfProfile"));
        inst = out;
        save();
        return null;
    }

    private static boolean isToggle(String k) {
        if (k == null) return false;
        for (Modules.Toggle t : Modules.TOGGLES) if (t.id().equals(k)) return true;
        return false;
    }

    private static Modules.Slider slider(String k) {
        for (Modules.Slider s : Modules.SLIDERS) if (s.id().equals(k)) return s;
        return null;
    }

    private RsConfig() {}
}
