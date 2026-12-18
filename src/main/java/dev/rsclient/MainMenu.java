package dev.rsclient;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;

/**
 * Main Menu RS Client: background video (kalau ada) + dim. Tombol vanilla tetap dipakai buat aksinya,
 * tampilan dan posisinya diatur MenuExtras. Kalau video nggak ada, panorama vanilla dipakai.
 */
public final class MainMenu {
    static final String[] KEYS = {"menu.singleplayer", "menu.multiplayer", "menu.options", "menu.quit"};
    /** Tombol vanilla: 0 Singleplayer, 1 Multiplayer, 2 Options, 3 Quit. Null kalau nggak ketemu. */
    static final ClickableWidget[] BTN = new ClickableWidget[4];
    private static Screen current;

    public static void register() {
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            if (!(screen instanceof TitleScreen) || !RsConfig.get().on("mainMenu")) return;
            find(screen);
            if (RsConfig.get().on("menuVideo")) MenuVideo.start();
            if (current != screen) {
                current = screen;
                ScreenEvents.afterRender(screen).register(MainMenu::draw);
                ScreenEvents.afterRender(screen).register(MenuExtras::draw);
                ScreenEvents.remove(screen).register(s -> MenuVideo.stop());
            }
        });
    }

    private static void find(Screen screen) {
        List<String> wanted = new ArrayList<>();
        for (String k : KEYS) wanted.add(Text.translatable(k).getString());
        for (int i = 0; i < 4; i++) BTN[i] = null;
        for (ClickableWidget b : Screens.getButtons(screen)) {
            int idx = wanted.indexOf(b.getMessage().getString());
            if (idx >= 0 && BTN[idx] == null) BTN[idx] = b;
        }
    }

    private static void draw(Screen screen, DrawContext ctx, int mouseX, int mouseY, float delta) {
        RsConfig cfg = RsConfig.get();
        if (!cfg.on("menuVideo")) return;
        int w = screen.width, h = screen.height;
        if (!MenuVideo.draw(ctx, w, h)) return;
        ctx.fill(0, 0, w, h, Gfx.argb((int) (cfg.val("menuDim") * 2.55), 0x000000));
        // gradasi gelap di kiri biar teks dan kartu kebaca
        for (int i = 0; i < 6; i++) ctx.fill(0, 0, 60 + i * 30, h, Gfx.argb(0x10, 0x000000));
    }

    private MainMenu() {}
}
