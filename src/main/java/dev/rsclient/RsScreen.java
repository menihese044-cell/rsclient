package dev.rsclient;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** GUI F9: panel kaca transparan, tab kiri, toggle switch, slider halus. Klik dibaca lewat GLFW polling. */
public class RsScreen extends Screen {
    private static final String[] CATS = {"Visuals", "Combat", "Survival", "HUD", "Performance", "Settings"};
    private static final int ROW_H = 22, PITCH = 24, SIDEBAR = 96;
    private static String category = "Visuals";

    private enum Kind { TOGGLE, SLIDER, ACTION, HEADER }

    private static final class Row {
        final Kind kind;
        final String id, name, cat;
        final Modules.Slider slider;
        final Runnable action;
        float knob, hover;

        Row(Kind kind, String id, String name, String cat, Modules.Slider slider, Runnable action) {
            this.kind = kind; this.id = id; this.name = name; this.cat = cat;
            this.slider = slider; this.action = action;
        }
    }

    private final List<Row> rows = new ArrayList<>();
    private List<Row> vis = new ArrayList<>();
    private TextFieldWidget search;
    private Row dragging;
    private Runnable pending;
    private boolean wasDown, first = true;
    private int px, py, pw, ph, rv, scroll, cx, cy, cw;
    private String toast = "";
    private long toastUntil;

    private final Screen parent;

    public RsScreen() { this(null); }

    public RsScreen(Screen parent) { super(Text.literal("RS Client")); this.parent = parent; }

    private static long win() { return MinecraftClient.getInstance().getWindow().getHandle(); }

    private void showToast(String s) {
        toast = s;
        toastUntil = System.currentTimeMillis() + 2500;
    }

    @Override
    protected void init() {
        rows.clear();
        scroll = 0;
        first = true;
        pw = Math.min(420, width - 16);
        rv = Math.max(4, Math.min(9, (height - 86) / PITCH));
        ph = Math.max(240, 70 + rv * PITCH);
        px = (width - pw) / 2;
        py = Math.max(4, (height - ph) / 2);
        cx = px + SIDEBAR + 8;
        cy = py + 36;
        cw = pw - SIDEBAR - 16;

        search = new TextFieldWidget(textRenderer, cx + 8, py + 13, cw - 16, 10, Text.literal("Search"));
        search.setDrawsBackground(false);
        search.setPlaceholder(Text.literal("Search modules..."));
        search.setChangedListener(s -> scroll = 0);
        addSelectableChild(search);

        buildRows();
    }

    private static Row action(String name, String cat, Runnable r) {
        return new Row(Kind.ACTION, name, name, cat, null, r);
    }

    /** Baris yang udah dipasang, biar nggak dobel waktu daftar umum dibangun. */
    private final java.util.Set<String> added = new java.util.HashSet<>();

    private void addToggle(String id, String cat) {
        for (Modules.Toggle t : Modules.TOGGLES) {
            if (t.id().equals(id)) {
                added.add(id);
                rows.add(new Row(Kind.TOGGLE, t.id(), t.name(), cat, null, null));
                return;
            }
        }
    }

    private void addSlider(String id, String cat) {
        for (Modules.Slider s : Modules.SLIDERS) {
            if (s.id().equals(id)) {
                added.add(id);
                rows.add(new Row(Kind.SLIDER, s.id(), s.name(), cat, s, null));
                return;
            }
        }
    }

    private void addHeader(String text, String cat) {
        rows.add(new Row(Kind.HEADER, text, text, cat, null, null));
    }

    /** Tab Visuals: dikelompokin biar rapi. Partikel custom dikumpulin di satu tombol. */
    private void buildVisuals() {
        String c = "Visuals";
        addHeader("Clean Visual", c);
        addSlider("cleanVisual", c);
        addSlider("particleLevel", c);
        addToggle("cleanParticles", c);
        rows.add(action("Custom partikel >", c, () -> { category = "VisualsParticles"; scroll = 0; }));

        addHeader("Block Outline", c);
        addToggle("blockOutline", c);
        addToggle("blockOutlineFill", c);
        addToggle("blockOutlineGlow", c);
        rows.add(action("Warna garis: color wheel", c, () -> {
            pending = () -> MinecraftClient.getInstance().setScreen(new OutlineColorScreen(this, 0));
        }));
        rows.add(action("Warna fill: color wheel", c, () -> {
            pending = () -> MinecraftClient.getInstance().setScreen(new OutlineColorScreen(this, 1));
        }));
        addSlider("blockOutlinePreset", c);
        addSlider("blockOutlineThickness", c);
        addSlider("blockOutlineAlpha", c);
        addSlider("blockOutlineFillPreset", c);
        addSlider("blockOutlineFillAlpha", c);
        addHeader("Warna custom", c);
        addSlider("blockOutlineR", c);
        addSlider("blockOutlineG", c);
        addSlider("blockOutlineB", c);
        addSlider("blockOutlineFillR", c);
        addSlider("blockOutlineFillG", c);
        addSlider("blockOutlineFillB", c);

        addHeader("Visual lain", c);
        addToggle("fullbright", c);
        addToggle("zoom", c);
        addSlider("zoomFov", c);
        addSlider("weather", c);
        addSlider("timeMode", c);
    }

    /** Tab Survival: info dan peringatan HUD buat survival, plus profil survival. */
    private void buildSurvival() {
        String c = "Survival";
        addHeader("Info di layar", c);
        addToggle("armor", c);
        addToggle("effects", c);
        addToggle("coords", c);
        addToggle("direction", c);
        addToggle("invhud", c);
        addHeader("Peringatan", c);
        addToggle("durability", c);
        addSlider("durabilityPct", c);
        addHeader("Profil", c);
        rows.add(action("Profil game: Survival", c, () -> {
            int idx = java.util.Arrays.asList(GameProfiles.NAMES).indexOf("Survival");
            if (idx >= 0) GameProfiles.apply(idx);
            showToast("Survival aktif");
        }));
    }

    /** Sub-menu partikel custom, dibuka dari tombol "Custom partikel >". */
    private void buildParticles() {
        String c = "VisualsParticles";
        rows.add(action("< Kembali ke Visuals", c, () -> { category = "Visuals"; scroll = 0; }));
        addHeader("Aktif kalau Clean Visual = Custom", c);
        for (String id : ParticleFilter.HIDE_IDS) addToggle(id, c);
    }

    private void buildRows() {
        added.clear();
        added.addAll(java.util.Arrays.asList(ParticleFilter.HIDE_IDS));
        for (String c : CATS) {
            if (c.equals("Visuals")) buildVisuals();
            if (c.equals("HUD")) {
                rows.add(action("Edit HUD Layout (drag & drop)", c, () -> {
                    pending = () -> MinecraftClient.getInstance().setScreen(new HudEditorScreen(this));
                }));
                rows.add(action("Reset HUD positions", c, HudLayout::resetPositions));
            }
            if (c.equals("Performance")) {
                rows.add(action("System Doctor (cek GPU / RAM + saran)", c, () -> {
                    pending = () -> MinecraftClient.getInstance().setScreen(new SystemDoctorScreen(this));
                }));
                rows.add(action("Run 30s Benchmark (hasil ke file)", c, () -> {
                    pending = () -> {
                        MinecraftClient m = MinecraftClient.getInstance();
                        m.setScreen(null);
                        PerfStats.startBenchmark(m, 30);
                    };
                }));
                rows.add(action("Mode ringan (matiin fitur berat RS)", c,
                        () -> Features.lightMode()));
                rows.add(action("Apply Low-End Preset (view/sim distance)", c,
                        () -> Features.lowEndPreset(MinecraftClient.getInstance())));
            }
            if (c.equals("Survival")) buildSurvival();
            if (c.equals("Settings")) {
                for (int t = 0; t < Themes.NAMES.length; t++) {
                    final int ti = t;
                    rows.add(action("Tema: " + Themes.NAMES[t], c, () -> Themes.apply(ti)));
                }
                for (int i = 0; i < GameProfiles.NAMES.length; i++) {
                    if (GameProfiles.NAMES[i].equals("Survival")) continue;
                    final int idx = i;
                    rows.add(action("Profil game: " + GameProfiles.NAMES[i], c, () -> {
                        GameProfiles.apply(idx);
                        showToast(GameProfiles.NAMES[idx] + " aktif");
                    }));
                }
                rows.add(action("Buka Color Picker (visual + HEX)", c, () -> {
                    pending = () -> MinecraftClient.getInstance().setScreen(new ColorPickerScreen(this));
                }));
                rows.add(action("Export config (salin + file)", c, () -> {
                    String path = RsConfig.exportFile();
                    GLFW.glfwSetClipboardString(win(), RsConfig.toJson());
                    showToast(path == null ? "Export gagal" : "Export OK");
                }));
                rows.add(action("Import config dari clipboard", c, () -> {
                    String clip = GLFW.glfwGetClipboardString(win());
                    String err = clip == null ? "Clipboard kosong" : RsConfig.importJson(clip);
                    showToast(err == null ? "Import OK" : err);
                }));
                rows.add(action("Import config dari file (import.json)", c, () -> {
                    String err = RsConfig.importFile();
                    showToast(err == null ? "Import OK" : err);
                }));
            }
            for (Modules.Toggle t : Modules.TOGGLES) {
                if (t.category().equals(c) && !added.contains(t.id())) { added.add(t.id()); rows.add(new Row(Kind.TOGGLE, t.id(), t.name(), c, null, null)); }
            }
            for (Modules.Slider s : Modules.SLIDERS) {
                if (s.category().equals(c) && !added.contains(s.id())) { added.add(s.id()); rows.add(new Row(Kind.SLIDER, s.id(), s.name(), c, s, null)); }
            }
        }
        buildParticles();
    }

    private void computeVisible() {
        String q = search.getText().toLowerCase(Locale.ROOT).trim();
        vis = new ArrayList<>();
        for (Row r : rows) {
            boolean m = q.isEmpty() ? r.cat.equals(category) : r.name.toLowerCase(Locale.ROOT).contains(q);
            if (m) vis.add(r);
        }
        scroll = Math.max(0, Math.min(scroll, Math.max(0, vis.size() - rv)));
    }

    private int trackX() { return cx + (int) (cw * 0.42); }
    private int trackW() { return cw - (int) (cw * 0.42) - 82; }

    // Tanpa @Override di method ini: kalau signature beda di versi lain, game tetap jalan.
    public boolean mouseScrolled(double mx, double my, double hAmount, double vAmount) {
        scroll -= (int) Math.signum(vAmount);
        return true;
    }

    public void renderBackground(DrawContext ctx, int mx, int my, float delta) {
        ctx.fill(0, 0, width, height, 0x55000000); // dim tipis, tanpa blur -> dunia tetap kelihatan
    }

    public boolean shouldPause() { return false; } // live preview: game nggak ke-pause

    public void removed() { RsConfig.saveIfDirty(); }

    @Override
    public void render(DrawContext ctx, int mx, int my, float delta) {
        if (pending != null) { Runnable r = pending; pending = null; r.run(); return; }
        super.render(ctx, mx, my, delta);
        HudStyle.refresh();

        boolean down = GLFW.glfwGetMouseButton(win(), GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        if (first) { wasDown = down; first = false; }
        computeVisible();
        if (down && !wasDown) press(mx, my);
        if (down && dragging != null) drag(mx);
        if (!down) {
            if (dragging != null) RsConfig.saveIfDirty();
            dragging = null;
        }
        wasDown = down;

        // ambil config SETELAH klik diproses (import bisa ngganti objeknya)
        RsConfig cfg = RsConfig.get();
        TextRenderer tr = textRenderer;
        int accent = HudStyle.accent;

        // ---------- panel kaca ----------
        Gfx.rrect(ctx, px, py, pw, ph, 7, Gfx.argb((int) (cfg.val("guiOpacity") * 2.55), 0x0C0C14));
        int bc = Gfx.argb(0x30, 0xFFFFFF);
        ctx.fill(px + 7, py + ph - 1, px + pw - 7, py + ph, bc);
        ctx.fill(px, py + 7, px + 1, py + ph - 7, bc);
        ctx.fill(px + pw - 1, py + 7, px + pw, py + ph - 7, bc);
        ctx.fill(px + 14, py, px + pw - 14, py + 1, accent);
        Gfx.rrect(ctx, px + 6, py + 34, SIDEBAR - 4, ph - 40, 5, Gfx.argb(0x30, 0x000000));

        // brand
        Gfx.rrect(ctx, px + 12, py + 11, 20, 13, 3, accent);
        ctx.drawText(tr, "RS", px + 16, py + 14, 0xFF000000, false);
        ctx.drawText(tr, "CLIENT", px + 38, py + 14, 0xFFFFFFFF, true);
        ctx.drawText(tr, "v0.3.28", px + 14, py + ph - 16, 0xFF777777, false);

        // search
        Gfx.rrect(ctx, cx, py + 8, cw, 18, 5, Gfx.argb(0x28, 0xFFFFFF));
        search.render(ctx, mx, my, delta);

        // ---------- tab kategori ----------
        boolean searching = !search.getText().trim().isEmpty();
        for (int i = 0; i < CATS.length; i++) {
            int ty = py + 40 + i * 26;
            boolean sel = !searching && category.startsWith(CATS[i]);
            boolean hov = Gfx.in(mx, my, px + 10, ty, SIDEBAR - 8, 22);
            if (sel) {
                Gfx.rrect(ctx, px + 10, ty, SIDEBAR - 8, 22, 5, Gfx.argb(0x44, accent));
                ctx.fill(px + 10, ty + 5, px + 12, ty + 17, accent);
            } else if (hov) {
                Gfx.rrect(ctx, px + 10, ty, SIDEBAR - 8, 22, 5, Gfx.argb(0x16, 0xFFFFFF));
            }
            ctx.drawText(tr, CATS[i], px + 22, ty + 7, sel ? 0xFFFFFFFF : 0xFFAAAAAA, false);
        }

        // ---------- baris modul ----------
        for (int i = 0; i < rv && i + scroll < vis.size(); i++) {
            Row r = vis.get(i + scroll);
            int y = cy + i * PITCH;
            boolean hov = Gfx.in(mx, my, cx, y, cw, ROW_H);
            r.hover += ((hov ? 1f : 0f) - r.hover) * 0.3f;
            if (r.kind == Kind.HEADER) {
                ctx.drawText(tr, r.name, cx + 4, y + 7, accent, true);
                ctx.fill(cx + 4, y + ROW_H - 2, cx + cw - 4, y + ROW_H - 1, 0x33FFFFFF);
                continue;
            }
            if (r.kind == Kind.ACTION) {
                Gfx.rrect(ctx, cx, y, cw, ROW_H, 5, Gfx.argb((int) (0x28 + 0x30 * r.hover), accent));
                ctx.drawText(tr, r.name, cx + 8, y + 7, 0xFFFFFFFF, false);
                ctx.drawText(tr, ">", cx + cw - 14, y + 7, accent, false);
                continue;
            }
            Gfx.rrect(ctx, cx, y, cw, ROW_H, 5, Gfx.argb((int) (14 + 22 * r.hover), 0xFFFFFF));
            if (r.kind == Kind.TOGGLE) {
                boolean on = cfg.on(r.id);
                r.knob += ((on ? 1f : 0f) - r.knob) * 0.35f;
                ctx.drawText(tr, Gfx.fit(tr, r.name, cw - 56), cx + 8, y + 7, 0xFFFFFFFF, false);
                int bx = cx + cw - 34, by = y + (ROW_H - 12) / 2;
                Gfx.rrect(ctx, bx, by, 26, 12, 6, Gfx.mix(0x55FFFFFF, accent, r.knob));
                Gfx.rrect(ctx, bx + 2 + Math.round(r.knob * 14), by + 2, 8, 8, 4, 0xFFFFFFFF);
            } else {
                Modules.Slider s = r.slider;
                double v = cfg.val(s.id());
                float n = (float) Math.max(0, Math.min(1, (v - s.min()) / (s.max() - s.min())));
                int tx = trackX(), tw = trackW();
                ctx.drawText(tr, Gfx.fit(tr, r.name, tx - cx - 14), cx + 8, y + 7, 0xFFFFFFFF, false);
                int ty = y + ROW_H / 2 - 2;
                Gfx.rrect(ctx, tx, ty, tw, 4, 2, Gfx.argb(0x40, 0xFFFFFF));
                Gfx.rrect(ctx, tx, ty, Math.max(4, Math.round(n * tw)), 4, 2, accent);
                Gfx.rrect(ctx, tx + Math.round(n * tw) - 4, y + ROW_H / 2 - 4, 8, 8, 4, 0xFFFFFFFF);
                String val = valueText(s, v);
                ctx.drawText(tr, val, cx + cw - 8 - tr.getWidth(val), y + 7, accent, false);
            }
        }
        if (vis.isEmpty()) {
            ctx.drawText(tr, "Nggak ada hasil :(", cx + 8, cy + 8, 0xFF999999, false);
        }

        // scrollbar
        if (vis.size() > rv) {
            int th = rv * PITCH - 4;
            Gfx.rrect(ctx, cx + cw + 2, cy, 3, th, 1, Gfx.argb(0x20, 0xFFFFFF));
            int kh = Math.max(12, th * rv / vis.size());
            int ky = cy + (th - kh) * scroll / Math.max(1, vis.size() - rv);
            Gfx.rrect(ctx, cx + cw + 2, ky, 3, kh, 1, accent);
        }

        // ---------- footer ----------
        int fy = py + ph - 26, bw = 66;
        int closeX = cx + cw - bw, resetX = closeX - bw - 6, saveX = resetX - bw - 6;
        if (System.currentTimeMillis() < toastUntil) {
            ctx.drawText(tr, Gfx.fit(tr, toast, saveX - (cx + 4) - 8), cx + 4, fy + 5, 0xFFFFFFFF, true);
        }
        footer(ctx, tr, saveX, fy, bw, "Save", Gfx.in(mx, my, saveX, fy, bw, 18), true);
        footer(ctx, tr, resetX, fy, bw, "Reset All", Gfx.in(mx, my, resetX, fy, bw, 18), false);
        footer(ctx, tr, closeX, fy, bw, "Close", Gfx.in(mx, my, closeX, fy, bw, 18), false);
    }

    private static void footer(DrawContext ctx, TextRenderer tr, int x, int y, int w, String label,
                               boolean hov, boolean primary) {
        int col = primary ? Gfx.argb(hov ? 0xFF : 0xCC, HudStyle.accent)
                : Gfx.argb(hov ? 0x50 : 0x2A, 0xFFFFFF);
        Gfx.rrect(ctx, x, y, w, 18, 5, col);
        ctx.drawText(tr, label, x + (w - tr.getWidth(label)) / 2, y + 5,
                primary ? 0xFF000000 : 0xFFFFFFFF, false);
    }

    private static String valueText(Modules.Slider s, double v) {
        if (s.labels() != null) {
            int i = (int) Math.max(0, Math.min(s.labels().length - 1, Math.round(v)));
            return s.labels()[i];
        }
        return String.valueOf((int) Math.round(v));
    }

    private void press(int mx, int my) {
        for (int i = 0; i < CATS.length; i++) {
            if (Gfx.in(mx, my, px + 10, py + 40 + i * 26, SIDEBAR - 8, 22)) {
                category = CATS[i];
                search.setText("");
                scroll = 0;
                return;
            }
        }
        int fy = py + ph - 26, bw = 66;
        int closeX = cx + cw - bw, resetX = closeX - bw - 6, saveX = resetX - bw - 6;
        if (Gfx.in(mx, my, saveX, fy, bw, 18)) { RsConfig.save(); showToast("Tersimpan"); return; }
        if (Gfx.in(mx, my, resetX, fy, bw, 18)) { RsConfig.reset(); showToast("Di-reset"); return; }
        if (Gfx.in(mx, my, closeX, fy, bw, 18)) {
            pending = () -> MinecraftClient.getInstance().setScreen(parent);
            return;
        }
        for (int i = 0; i < rv && i + scroll < vis.size(); i++) {
            int y = cy + i * PITCH;
            if (!Gfx.in(mx, my, cx, y, cw, ROW_H)) continue;
            Row r = vis.get(i + scroll);
            switch (r.kind) {
                case TOGGLE -> {
                    RsConfig c = RsConfig.get();
                    c.set(r.id, !c.on(r.id));
                }
                case SLIDER -> {
                    if (mx >= trackX() - 8) { dragging = r; drag(mx); }
                }
                case ACTION -> r.action.run();
            }
            return;
        }
    }

    private void drag(int mx) {
        Modules.Slider s = dragging.slider;
        double n = Math.max(0, Math.min(1, (mx - trackX()) / (double) trackW()));
        double v = s.min() + n * (s.max() - s.min());
        if (s.integer()) v = Math.round(v);
        RsConfig.get().setVal(s.id(), v);
    }
}
