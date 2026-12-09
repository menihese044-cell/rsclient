package dev.rsclient;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

import java.util.ArrayList;
import java.util.List;

/**
 * Combat + HUD tambahan (Beta 0.2.0). Semua data cuma dari entity yang SUDAH diketahui client
 * (crosshair target). Nggak ada scan dunia, nggak ada info tersembunyi.
 */
public final class Combat {
    private static final int ACCENT = 0xFFB388FF;
    private static final int[] CROSS_COLORS = {0xFFFFFFFF, 0xFFB388FF, 0xFF4DD0E1, 0xFFFF5252, 0xFF69F0AE};
    private static final EquipmentSlot[] ARMOR = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private static final List<String> WARN = new ArrayList<>();

    private static int tickCount, lastAttackTick = -100, hitFlash, targetTicks, lastHurt;
    private static LivingEntity target;

    // ------------------------------------------------------------ tick (20x/detik)
    public static void tick(MinecraftClient mc) {
        tickCount++;
        ClientPlayerEntity p = mc.player;
        if (p == null || mc.world == null) {
            target = null; targetTicks = 0; hitFlash = 0; WARN.clear();
            return;
        }
        RsConfig cfg = RsConfig.get();

        if (mc.options.attackKey.isPressed()) lastAttackTick = tickCount;
        if (hitFlash > 0) hitFlash--;
        if (targetTicks > 0) targetTicks--; else target = null;

        if (cfg.on("targetHud") || cfg.on("hitIndicator")) {
            Entity e = mc.targetedEntity;
            if (e instanceof LivingEntity le && le != p) {
                if (le != target) lastHurt = le.hurtTime;
                target = le;
                targetTicks = 60; // target HUD tampil 3 detik setelah crosshair lepas
                int hurt = le.hurtTime;
                // Hit = target baru kena damage + kita baru ngeklik serang (<= 4 tick lalu)
                if (hurt > lastHurt && tickCount - lastAttackTick <= 4) hitFlash = 8;
                lastHurt = hurt;
            }
        }

        if (tickCount % 10 == 0) updateWarnings(p, cfg);
    }

    private static void updateWarnings(ClientPlayerEntity p, RsConfig cfg) {
        WARN.clear();
        if (!cfg.on("durability")) return;
        double th = cfg.val("durabilityPct") / 100.0;
        check(p.getMainHandStack(), th);
        check(p.getOffHandStack(), th);
        for (EquipmentSlot s : ARMOR) check(p.getEquippedStack(s), th);
    }

    private static void check(ItemStack st, double th) {
        if (st.isEmpty() || !st.isDamageable() || WARN.size() >= 3) return;
        int max = st.getMaxDamage();
        if (max <= 0) return;
        int left = max - st.getDamage();
        if (left <= max * th) WARN.add(st.getName().getString() + " " + (left * 100 / max) + "%");
    }

    // ------------------------------------------------------------ render
    public static void render(DrawContext ctx, RenderTickCounter tc) {
        MinecraftClient mc = MinecraftClient.getInstance();
        ClientPlayerEntity p = mc.player;
        if (p == null || mc.options.hudHidden) return;

        RsConfig cfg = RsConfig.get();
        TextRenderer tr = mc.textRenderer;
        int w = ctx.getScaledWindowWidth(), h = ctx.getScaledWindowHeight();
        int bg = ((int) (cfg.val("hudOpacity") * 2.55) & 0xFF) << 24;

        if (cfg.on("targetHud")) targetHud(ctx, tr, p, w, h, bg);
        if (cfg.on("hitIndicator") && hitFlash > 0) hitMarker(ctx, w, h);
        if (cfg.on("armor")) armor(ctx, tr, p, w, h, bg);
        if (cfg.on("sideShield")) shield(ctx, tr, p, h);
        if (cfg.on("effects")) effects(ctx, tr, p, cfg, bg);
        if (!WARN.isEmpty()) warnings(ctx, tr, w);
    }

    private static void targetHud(DrawContext ctx, TextRenderer tr, ClientPlayerEntity p,
                                  int w, int h, int bg) {
        LivingEntity t = target;
        if (t == null || !t.isAlive()) return;
        String name = t.getName().getString();
        if (name.length() > 18) name = name.substring(0, 18);
        float hp = t.getHealth();
        float max = Math.max(1f, t.getMaxHealth());
        float frac = Math.max(0f, Math.min(1f, hp / max));
        int x = w / 2 + 18, y = h / 2 + 12, bw = 124;
        ctx.fill(x, y, x + bw, y + 32, bg);
        ctx.fill(x, y, x + 2, y + 32, ACCENT);
        ctx.drawText(tr, name, x + 6, y + 4, 0xFFFFFFFF, true);
        ctx.fill(x + 6, y + 15, x + bw - 6, y + 20, 0x80000000);
        int col = frac > 0.5f ? 0xFF69F0AE : (frac > 0.25f ? 0xFFFFD54F : 0xFFFF5252);
        ctx.fill(x + 6, y + 15, x + 6 + (int) ((bw - 12) * frac), y + 20, col);
        double dist = Math.round(p.distanceTo(t) * 10) / 10.0;
        double hpShow = Math.round(hp * 10) / 10.0;
        ctx.drawText(tr, "HP " + hpShow + "/" + Math.round(max) + "  " + dist + "m",
                x + 6, y + 22, 0xFFCCCCCC, false);
    }

    /** Tanda X merah memudar di sekitar crosshair pas serangan kena. */
    private static void hitMarker(DrawContext ctx, int w, int h) {
        int a = Math.min(255, hitFlash * 32);
        int col = (a << 24) | 0xFF5252;
        int cx = w / 2, cy = h / 2;
        for (int i = 4; i <= 9; i++) {
            ctx.fill(cx + i, cy + i, cx + i + 1, cy + i + 1, col);
            ctx.fill(cx - i - 1, cy + i, cx - i, cy + i + 1, col);
            ctx.fill(cx + i, cy - i - 1, cx + i + 1, cy - i, col);
            ctx.fill(cx - i - 1, cy - i - 1, cx - i, cy - i, col);
        }
    }

    /** Dipanggil dari RsClientMod menggantikan crosshair vanilla (kalau Custom Crosshair ON). */
    public static void renderCrosshair(DrawContext ctx) {
        RsConfig cfg = RsConfig.get();
        int cx = ctx.getScaledWindowWidth() / 2, cy = ctx.getScaledWindowHeight() / 2;
        int s = (int) cfg.val("crosshairSize"), g = (int) cfg.val("crosshairGap");
        int ci = Math.max(0, Math.min(CROSS_COLORS.length - 1, (int) cfg.val("crosshairColor")));
        int c = CROSS_COLORS[ci];
        switch ((int) cfg.val("crosshairStyle")) {
            case 1 -> ctx.fill(cx - 1, cy - 1, cx + 2, cy + 2, c);
            case 2 -> {
                for (int i = 0; i < 32; i++) {
                    double a = i * Math.PI / 16.0;
                    int px = cx + (int) Math.round(Math.cos(a) * s);
                    int py = cy + (int) Math.round(Math.sin(a) * s);
                    ctx.fill(px, py, px + 1, py + 1, c);
                }
            }
            default -> {
                ctx.fill(cx - g - s, cy, cx - g, cy + 1, c);
                ctx.fill(cx + g + 1, cy, cx + g + 1 + s, cy + 1, c);
                ctx.fill(cx, cy - g - s, cx + 1, cy - g, c);
                ctx.fill(cx, cy + g + 1, cx + 1, cy + g + 1 + s, c);
            }
        }
    }

    private static void armor(DrawContext ctx, TextRenderer tr, ClientPlayerEntity p,
                              int w, int h, int bg) {
        int x = w - 24, y = h - 94;
        ctx.fill(x - 3, y - 3, x + 19, y + 4 * 18 + 1, bg);
        ctx.fill(x - 3, y - 3, x + 19, y - 1, ACCENT);
        for (int i = 0; i < 4; i++) {
            ItemStack st = p.getEquippedStack(ARMOR[i]);
            if (st.isEmpty()) continue;
            ctx.drawItem(st, x, y + i * 18);
            ctx.drawStackOverlay(tr, st, x, y + i * 18);
        }
    }

    /** Side Shield = indikator perisai di sisi kiri layar; menyala ungu pas lagi nge-block. */
    private static void shield(DrawContext ctx, TextRenderer tr, ClientPlayerEntity p, int h) {
        ItemStack st = ItemStack.EMPTY;
        if (p.getOffHandStack().isOf(Items.SHIELD)) st = p.getOffHandStack();
        else if (p.getMainHandStack().isOf(Items.SHIELD)) st = p.getMainHandStack();
        if (st.isEmpty()) return;
        boolean blocking = p.isBlocking();
        int x = 6, y = h / 2 + 10;
        ctx.fill(x - 3, y - 3, x + 21, y + 21, blocking ? 0xCCB388FF : 0x99000000);
        ctx.fill(x - 3, y - 3, x - 1, y + 21, ACCENT);
        ctx.drawItem(st, x, y);
        ctx.drawStackOverlay(tr, st, x, y);
    }

    private static void effects(DrawContext ctx, TextRenderer tr, ClientPlayerEntity p,
                                RsConfig cfg, int bg) {
        int x = 6, y = 72, n = 0;
        for (StatusEffectInstance ef : p.getStatusEffects()) {
            if (n >= 8) break;
            // Night vision palsu dari Fullbright jangan ikut ditampilin
            if (Features.fakeNightVision() && ef.getEffectType().equals(StatusEffects.NIGHT_VISION)) continue;
            String name = ef.getEffectType().value().getName().getString();
            int sec = ef.getDuration() / 20;
            String time = ef.isInfinite() ? "inf" : (sec / 60) + ":" + (sec % 60 < 10 ? "0" : "") + (sec % 60);
            String line = name + " " + (ef.getAmplifier() + 1) + "  " + time;
            int ly = y + n * 11;
            ctx.fill(x, ly, x + tr.getWidth(line) + 10, ly + 11, bg);
            ctx.fill(x, ly, x + 2, ly + 11, ACCENT);
            ctx.drawText(tr, line, x + 6, ly + 2, 0xFFFFFFFF, true);
            n++;
        }
    }

    private static void warnings(DrawContext ctx, TextRenderer tr, int w) {
        for (int i = 0; i < WARN.size(); i++) {
            String s = "! Durability rendah: " + WARN.get(i);
            ctx.drawText(tr, s, (w - tr.getWidth(s)) / 2, 40 + i * 11, 0xFFFF5252, true);
        }
    }

    private Combat() {}
}
