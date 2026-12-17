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

/** Chat Mode Companion (offline). Ketik, lalu Enter. Riwayatnya disimpan dan dimuat lagi pas dibuka. */
public class CompanionChatScreen extends Screen {
    private final Screen parent;
    private TextFieldWidget input;
    private int px, py, pw, ph;
    private boolean wasEnter;

    public CompanionChatScreen(Screen parent) {
        super(Text.literal("Companion"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        pw = Math.min(360, width - 16);
        ph = 220;
        px = (width - pw) / 2;
        py = Math.max(4, (height - ph) / 2);
        input = new TextFieldWidget(textRenderer, px + 12, py + ph - 30, pw - 24, 18, Text.literal("Ketik..."));
        input.setMaxLength(120);
        input.setPlaceholder(Text.literal("Tanya sesuatu..."));
        addSelectableChild(input);
        setInitialFocus(input);
        if (Companion.chatLog().isEmpty()) {
            Companion.addChat("AI: Halo, gua Companion. Ketik help buat lihat apa yang bisa gua jawab.");
        }
    }

    // tanpa @Override: kalau signature beda di versi lain, tetap aman
    public void renderBackground(DrawContext ctx, int mx, int my, float delta) {
        ctx.fill(0, 0, width, height, 0x55000000);
    }

    public boolean shouldPause() { return false; }

    public void close() { MinecraftClient.getInstance().setScreen(parent); }

    private void send() {
        String t = input.getText().trim();
        if (t.isEmpty()) return;
        Companion.addChat("Lu: " + t);
        String ans = Companion.answer(t);
        String[] parts = ans.split("\n");
        for (int i = 0; i < parts.length; i++) {
            Companion.addChat(i == 0 ? "AI: " + parts[i] : "    " + parts[i]);
        }
        Companion.say(ans);
        input.setText("");
    }

    @Override
    public void render(DrawContext ctx, int mx, int my, float delta) {
        super.render(ctx, mx, my, delta);
        HudStyle.refresh();
        long win = MinecraftClient.getInstance().getWindow().getHandle();
        boolean enter = GLFW.glfwGetKey(win, GLFW.GLFW_KEY_ENTER) == GLFW.GLFW_PRESS
                || GLFW.glfwGetKey(win, GLFW.GLFW_KEY_KP_ENTER) == GLFW.GLFW_PRESS;
        if (enter && !wasEnter) send();
        wasEnter = enter;

        TextRenderer tr = textRenderer;
        int accent = HudStyle.accent;
        Gfx.rrect(ctx, px, py, pw, ph, 7, Gfx.argb(0xD0, 0x0C0C14));
        ctx.fill(px + 14, py, px + pw - 14, py + 1, accent);
        ctx.drawText(tr, "COMPANION", px + 12, py + 10, 0xFFFFFFFF, true);

        // avatar robot di pojok kanan atas panel
        int av = 40;
        Companion.drawAvatarAt(ctx, px + pw - av - 10, py + 6, av, true, Voice.isSpeaking());
        String status = "Listening";
        ctx.drawText(tr, status, px + pw - av - 16 - tr.getWidth(status), py + 14, accent, false);

        // riwayat chat tersimpan
        int top = py + 28, bottom = py + ph - 38, maxW = pw - 28;
        List<String> lines = new ArrayList<>();
        for (String l : Companion.chatLog()) lines.addAll(Gfx.wrap(tr, l, maxW));
        int shown = Math.max(1, (bottom - top) / 11);
        int from = Math.max(0, lines.size() - shown);
        for (int i = from; i < lines.size(); i++) {
            String l = lines.get(i);
            int col = l.startsWith("AI") ? 0xFFE0C8FF : 0xFFCCCCCC;
            ctx.drawText(tr, l, px + 14, top + (i - from) * 11, col, false);
        }
        input.render(ctx, mx, my, delta);
        ctx.drawText(tr, "Enter = kirim  |  Esc = tutup", px + 14, py + ph - 14, 0xFF777777, false);
    }
}
