package dev.rsclient;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;

/**
 * Block Outline (2D): garis kotak di blok yang lagi lu bidik, dihitung dari posisi dan arah pandang kamera.
 * Nggak pakai hook render, jadi nggak ngubah render vanilla. Garis hitam vanilla tetap ada di bawahnya.
 * Breaking animation vanilla nggak disentuh sama sekali.
 */
public final class BlockOutline {
    private static final int[] PRESET = {0xB388FF, 0x4DD0E1, 0xFF5252, 0x69F0AE, 0xFFFFFF};
    private static final int[] BITS = {1, 2, 4};
    /** 12 rusuk kubus: {titik awal, titik akhir, sumbu (0=X, 1=Y, 2=Z)}. */
    private static final int[][] EDGES = new int[12][3];
    static {
        int n = 0;
        for (int i = 0; i < 8; i++) {
            for (int a = 0; a < 3; a++) {
                if ((i & BITS[a]) == 0) {
                    EDGES[n][0] = i;
                    EDGES[n][1] = i | BITS[a];
                    EDGES[n][2] = a;
                    n++;
                }
            }
        }
    }

    public static void render(DrawContext ctx, RenderTickCounter tc) {
        MinecraftClient mc = MinecraftClient.getInstance();
        RsConfig cfg = RsConfig.get();
        if (!cfg.on("blockOutline") || mc.player == null || mc.world == null || mc.options.hudHidden) return;
        if (!(mc.crosshairTarget instanceof BlockHitResult hit)) return;
        BlockPos pos = hit.getBlockPos();
        if (mc.world.getBlockState(pos).isAir()) return;

        int sw = ctx.getScaledWindowWidth(), sh = ctx.getScaledWindowHeight();
        double ex = mc.player.getX(), ey = mc.player.getEyeY(), ez = mc.player.getZ();
        double yaw = Math.toRadians(mc.player.getYaw());
        double pitch = Math.toRadians(mc.player.getPitch());
        // arah pandang kamera (f), kanan (r), dan atas (u)
        double[] f = {-Math.sin(yaw) * Math.cos(pitch), -Math.sin(pitch), Math.cos(yaw) * Math.cos(pitch)};
        double[] r = {-Math.cos(yaw), 0, -Math.sin(yaw)};
        double[] u = {r[1] * f[2] - r[2] * f[1], r[2] * f[0] - r[0] * f[2], r[0] * f[1] - r[1] * f[0]};
        double fov = mc.options.getFov().getValue();
        double focal = (sh / 2.0) / Math.tan(Math.toRadians(fov) / 2.0);

        // posisi mata relatif ke pojok blok (blok = kubus 0..1)
        double[] rel = {ex - pos.getX(), ey - pos.getY(), ez - pos.getZ()};

        double[] sx = new double[8], sy = new double[8];
        for (int i = 0; i < 8; i++) {
            double px = pos.getX() + (i & 1) - ex;
            double py = pos.getY() + ((i >> 1) & 1) - ey;
            double pz = pos.getZ() + ((i >> 2) & 1) - ez;
            double depth = px * f[0] + py * f[1] + pz * f[2];
            if (depth < 0.15) return; // ada sudut di belakang kamera, lewatin frame ini
            double cx = px * r[0] + pz * r[2];
            double cy = px * u[0] + py * u[1] + pz * u[2];
            sx[i] = sw / 2.0 + cx / depth * focal;
            sy[i] = sh / 2.0 - cy / depth * focal;
        }

        // sisi kubus yang menghadap kamera
        boolean[] front = new boolean[6];
        for (int a = 0; a < 3; a++) {
            front[a * 2 + 1] = rel[a] > 1;
            front[a * 2] = rel[a] < 0;
        }
        // rusuk yang keliatan = nempel ke minimal satu sisi yang menghadap kamera
        boolean[] visible = new boolean[12];
        for (int e = 0; e < 12; e++) {
            int i = EDGES[e][0], a = EDGES[e][2];
            for (int c = 0; c < 3; c++) {
                if (c == a) continue;
                int side = (i & BITS[c]) != 0 ? 1 : 0;
                if (front[c * 2 + side]) visible[e] = true;
            }
        }

        int lw = Math.max(1, (int) cfg.val("blockOutlineThickness"));
        int outlineRgb = colorOf((int) cfg.val("blockOutlinePreset"), cfg);
        int outlineA = clampA((int) (cfg.val("blockOutlineAlpha") * 2.55));
        int fillPreset = (int) cfg.val("blockOutlineFillPreset");
        int fillRgb = fillPreset >= 5 ? outlineRgb : colorOf(fillPreset, cfg);
        int fillA = clampA((int) (cfg.val("blockOutlineFillAlpha") * 2.55));

        if (cfg.on("blockOutlineFill") && fillA > 0) {
            fillSilhouette(ctx, sx, sy, Gfx.argb(fillA, fillRgb));
        }
        if (cfg.on("blockOutlineGlow")) {
            drawEdges(ctx, sx, sy, visible, lw + 2, Gfx.argb(outlineA / 3, outlineRgb));
        }
        drawEdges(ctx, sx, sy, visible, lw, Gfx.argb(outlineA, outlineRgb));
    }

    /** Preset 0 sampai 4 pakai warna siap pakai. Preset 5 = Custom RGB dari slider. */
    private static int colorOf(int preset, RsConfig cfg) {
        if (preset >= 0 && preset < PRESET.length) return PRESET[preset];
        return (((int) cfg.val("blockOutlineR") & 255) << 16)
                | (((int) cfg.val("blockOutlineG") & 255) << 8)
                | ((int) cfg.val("blockOutlineB") & 255);
    }

    private static int clampA(int a) {
        return Math.max(0, Math.min(255, a));
    }

    private static void drawEdges(DrawContext ctx, double[] sx, double[] sy, boolean[] visible, int w, int argb) {
        for (int e = 0; e < 12; e++) {
            if (!visible[e]) continue;
            int i = EDGES[e][0], j = EDGES[e][1];
            line(ctx, sx[i], sy[i], sx[j], sy[j], w, argb);
        }
    }

    /** Garis tebal dari potongan kotak kecil, satu titik tiap 2 piksel. */
    private static void line(DrawContext ctx, double x1, double y1, double x2, double y2, int w, int argb) {
        double len = Math.max(Math.abs(x2 - x1), Math.abs(y2 - y1));
        int steps = Math.max(1, (int) (len / 2));
        int half = w / 2;
        for (int s = 0; s <= steps; s++) {
            double t = s / (double) steps;
            int x = (int) Math.round(x1 + (x2 - x1) * t);
            int y = (int) Math.round(y1 + (y2 - y1) * t);
            ctx.fill(x - half, y - half, x - half + w, y - half + w, argb);
        }
    }

    /** Isi siluet kubus: tiap baris layar dipotong sama rusuk-rusuknya, lalu diisi dari kiri ke kanan. */
    private static void fillSilhouette(DrawContext ctx, double[] sx, double[] sy, int argb) {
        double minY = Double.MAX_VALUE, maxY = -Double.MAX_VALUE;
        for (double y : sy) { minY = Math.min(minY, y); maxY = Math.max(maxY, y); }
        int y0 = (int) Math.floor(minY), y1 = (int) Math.ceil(maxY);
        for (int y = y0; y <= y1; y++) {
            double yc = y + 0.5;
            double lo = Double.MAX_VALUE, hi = -Double.MAX_VALUE;
            for (int[] e : EDGES) {
                int i = e[0], j = e[1];
                double ay = sy[i], by = sy[j];
                if (yc < Math.min(ay, by) || yc > Math.max(ay, by)) continue;
                double ax = sx[i], bx = sx[j];
                if (Math.abs(by - ay) < 1e-9) {
                    lo = Math.min(lo, Math.min(ax, bx));
                    hi = Math.max(hi, Math.max(ax, bx));
                    continue;
                }
                double xi = ax + (yc - ay) * (bx - ax) / (by - ay);
                lo = Math.min(lo, xi);
                hi = Math.max(hi, xi);
            }
            if (lo <= hi) ctx.fill((int) Math.floor(lo), y, (int) Math.ceil(hi), y + 1, argb);
        }
    }

    private BlockOutline() {}
}
