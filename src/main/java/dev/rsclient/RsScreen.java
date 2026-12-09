package dev.rsclient;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.SliderWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** GUI F9: sidebar kategori, search, toggle, slider, Save/Reset/Close. Scroll pakai mouse wheel. */
public class RsScreen extends Screen {
    private static final int ROWS = 7, PW = 340, PH = 224;
    private static final int ACCENT = 0xFFB388FF;
    private static final String[] CATS = {"Combat", "Visuals", "HUD", "Settings"};
    private static String category = "Visuals";

    private record Entry(ClickableWidget w, String cat, String name) {}

    private final List<Entry> entries = new ArrayList<>();
    private final List<ButtonWidget> catButtons = new ArrayList<>();
    private TextFieldWidget search;
    private int px, py, scroll, shown;

    public RsScreen() { super(Text.literal("RS Client")); }

    @Override
    protected void init() {
        entries.clear();
        catButtons.clear();
        scroll = 0;
        px = width / 2 - PW / 2;
        py = Math.max(4, (height - PH) / 2);

        for (int i = 0; i < CATS.length; i++) {
            String c = CATS[i];
            ButtonWidget b = ButtonWidget.builder(Text.literal(c), btn -> { category = c; scroll = 0; layout(); })
                    .dimensions(px + 8, py + 30 + i * 24, 72, 20).build();
            catButtons.add(addDrawableChild(b));
        }

        search = new TextFieldWidget(textRenderer, px + 88, py + 4, 244, 18, Text.literal("Search"));
        search.setPlaceholder(Text.literal("Search modules..."));
        search.setChangedListener(s -> { scroll = 0; layout(); });
        addDrawableChild(search);

        for (Modules.Toggle m : Modules.TOGGLES) {
            ButtonWidget b = ButtonWidget.builder(toggleLabel(m), btn -> {
                RsConfig c = RsConfig.get();
                c.set(m.id(), !c.on(m.id()));
                btn.setMessage(toggleLabel(m));
            }).dimensions(0, 0, 244, 20).build();
            entries.add(new Entry(addDrawableChild(b), m.category(), m.name()));
        }

        for (Modules.Slider s : Modules.SLIDERS) {
            entries.add(new Entry(addDrawableChild(new ValueSlider(0, 0, 244, 20, s)), s.category(), s.name()));
        }

        ButtonWidget low = ButtonWidget.builder(Text.literal("Apply Low-End Preset"),
                btn -> Features.lowEndPreset(MinecraftClient.getInstance()))
                .dimensions(0, 0, 244, 20).build();
        entries.add(new Entry(addDrawableChild(low), "Settings", "Low-End Preset"));

        int by = py + PH - 28;
        addDrawableChild(ButtonWidget.builder(Text.literal("Save"), b -> RsConfig.save())
                .dimensions(px + 88, by, 78, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Reset All"), b -> {
            RsConfig.reset();
            MinecraftClient.getInstance().setScreen(new RsScreen());
        }).dimensions(px + 171, by, 78, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Close"), b -> close())
                .dimensions(px + 254, by, 78, 20).build());

        layout();
    }

    private static Text toggleLabel(Modules.Toggle m) {
        boolean on = RsConfig.get().on(m.id());
        return Text.literal(m.name() + ": ")
                .append(Text.literal(on ? "ON" : "OFF").formatted(on ? Formatting.GREEN : Formatting.RED));
    }

    /** Atur widget mana yang tampil (filter kategori / search) + posisi sesuai scroll. */
    private void layout() {
        String q = search == null ? "" : search.getText().toLowerCase(Locale.ROOT).trim();
        List<Entry> vis = new ArrayList<>();
        for (Entry e : entries) {
            e.w().visible = false;
            boolean match = q.isEmpty() ? e.cat().equals(category) : e.name().toLowerCase(Locale.ROOT).contains(q);
            if (match) vis.add(e);
        }
        shown = vis.size();
        scroll = Math.max(0, Math.min(scroll, Math.max(0, shown - ROWS)));
        for (int i = 0; i < ROWS && i + scroll < shown; i++) {
            ClickableWidget w = vis.get(i + scroll).w();
            w.visible = true;
            w.setX(px + 88);
            w.setY(py + 28 + i * 22);
        }
        for (int i = 0; i < catButtons.size(); i++) {
            boolean sel = q.isEmpty() && CATS[i].equals(category);
            catButtons.get(i).setMessage(Text.literal((sel ? "> " : "") + CATS[i]));
        }
    }

    // Sengaja tanpa @Override: kalau signature beda di versi lain, nggak bikin compile error.
    public boolean mouseScrolled(double mx, double my, double hAmount, double vAmount) {
        scroll -= (int) Math.signum(vAmount);
        layout();
        return true;
    }

    // Background kustom: dim gelap + panel hitam transparan + garis ungu.
    public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float delta) {
        ctx.fill(0, 0, width, height, 0xB0050508);
        ctx.fill(px, py, px + PW, py + PH, 0xE00B0B10);
        ctx.fill(px, py, px + PW, py + 2, ACCENT);
        ctx.fill(px + 84, py + 26, px + 85, py + PH - 8, 0x40FFFFFF);
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        ctx.drawText(textRenderer, "RS CLIENT", px + 10, py + 9, 0xFFFFFFFF, true);
        ctx.drawText(textRenderer, "Beta 0.3.0", px + 10, py + PH - 20, 0xFFB388FF, false);
        if (shown == 0) {
            String msg = category.equals("Combat") && search.getText().isEmpty()
                    ? "Combat: Beta 0.3.0 (soon!)" : "Nggak ada hasil :(";
            ctx.drawText(textRenderer, msg, px + 92, py + 34, 0xFFAAAAAA, false);
        }
    }

    private static final class ValueSlider extends SliderWidget {
        private final Modules.Slider def;

        ValueSlider(int x, int y, int w, int h, Modules.Slider d) {
            super(x, y, w, h, Text.empty(), (RsConfig.get().val(d.id()) - d.min()) / (d.max() - d.min()));
            this.def = d;
            updateMessage();
        }

        private double real() {
            double v = def.min() + value * (def.max() - def.min());
            return def.integer() ? Math.round(v) : v;
        }

        @Override
        protected void updateMessage() {
            if (def == null) return;
            double v = real();
            String txt;
            if (def.labels() != null) {
                int i = (int) Math.max(0, Math.min(def.labels().length - 1, v));
                txt = def.labels()[i];
            } else {
                txt = String.valueOf((int) v);
            }
            setMessage(Text.literal(def.name() + ": " + txt));
        }

        @Override
        protected void applyValue() { RsConfig.get().setVal(def.id(), real()); }
    }
}
