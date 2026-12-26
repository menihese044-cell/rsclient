package dev.rsclient;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Pratinjau karakter 2D (kepala + badan) buat main menu. Skin custom diambil dari config/rsclient/skins/*.png
 * (64x64 atau 64x32, maksimal 256 KB). Kepala dan mata ikut arah mouse. Cuma pratinjau, bukan skin di dalam game.
 */
public final class SkinPreview {
    private static final Identifier TEX_ID = Identifier.of(RsClientMod.ID, "skin_preview");
    private static final int MAX_FILES = 20;
    private static final long MAX_BYTES = 256L * 1024L;
    private static NativeImageBackedTexture tex;
    private static int tw, th, loadedIdx = -99;
    private static String name = "Default", lastError = "";
    private static boolean usingDefault = true;

    /** Daftar skin custom (maks 20). Foldernya dibuat otomatis kalau belum ada. */
    public static List<File> customFiles() {
        List<File> out = new ArrayList<>();
        File dir = FabricLoader.getInstance().getConfigDir().resolve("rsclient").resolve("skins").toFile();
        dir.mkdirs();
        File[] fs = dir.listFiles((d, n) -> n.toLowerCase(Locale.ROOT).endsWith(".png"));
        if (fs == null) return out;
        Arrays.sort(fs);
        for (int i = 0; i < fs.length && i < MAX_FILES; i++) out.add(fs[i]);
        return out;
    }

    /** Pindah ke skin berikutnya (dir = -1 atau 1). Pilihan 0 = skin default. */
    public static void cycle(int dir) {
        int count = customFiles().size() + 1;
        int cur = (int) RsConfig.get().val("menuSkin");
        RsConfig.get().setVal("menuSkin", Math.floorMod(cur + dir, count));
        RsConfig.save();
    }

    public static String label() {
        ensure();
        return name;
    }

    /** Gambar kepala + badan. cx = tengah horizontal, topY = atas kepala, k = skala. */
    public static void draw(DrawContext ctx, int cx, int topY, int k, float lx, float ly) {
        ensure();
        int headX = cx - 4 * k + Math.round(lx * 2f);
        int headY = topY + Math.round(ly * 2f);
        int bodyX = cx - 4 * k;
        int bodyY = topY + 8 * k;
        if (tex == null) {
            ctx.fill(headX, headY, headX + 8 * k, headY + 8 * k, 0xFFB0B0C0);
            ctx.fill(bodyX, bodyY, bodyX + 8 * k, bodyY + 12 * k, 0xFF7A60C0);
            return;
        }
        drawPart(ctx, headX, headY, 8, 8, 8, 8, k);                 // kepala
        if (th >= 64) drawPart(ctx, headX, headY, 40, 8, 8, 8, k);  // lapisan topi
        drawPart(ctx, bodyX, bodyY, 20, 20, 8, 12, k);              // badan depan
        if (usingDefault) {
            // pupil: satu piksel gelap di tiap area mata putih 2x2, geraknya ikut mouse
            int lc = lx < 0 ? 1 : 2, rc = lx < 0 ? 5 : 6;
            int row = ly < 0 ? 4 : 5;
            fillPx(ctx, headX, headY, lc, row, k);
            fillPx(ctx, headX, headY, rc, row, k);
        }
    }

    private static void fillPx(DrawContext ctx, int hx, int hy, int col, int row, int k) {
        ctx.fill(hx + col * k, hy + row * k, hx + (col + 1) * k, hy + (row + 1) * k, 0xFF1A1A24);
    }

    /** Kepala saja (buat kartu profil). x,y = pojok kiri atas, k = skala. */
    public static void drawHead(DrawContext ctx, int x, int y, int k) {
        ensure();
        if (tex == null) {
            ctx.fill(x, y, x + 8 * k, y + 8 * k, 0xFFB0B0C0);
            return;
        }
        drawPart(ctx, x, y, 8, 8, 8, 8, k);
        if (th >= 64) drawPart(ctx, x, y, 40, 8, 8, 8, k);
    }

    private static void drawPart(DrawContext ctx, int x, int y, int u, int v, int rw, int rh, int k) {
        ctx.drawTexture(RenderPipelines.GUI_TEXTURED, TEX_ID, x, y, (float) u, (float) v,
                rw * k, rh * k, rw, rh, tw, th);
    }

    /** Muat ulang texture cuma kalau pilihan skin berubah. */
    private static void ensure() {
        int idx = (int) RsConfig.get().val("menuSkin");
        if (idx == loadedIdx) return;
        loadedIdx = idx;
        name = "Default";
        BufferedImage img = null;
        if (idx > 0) {
            List<File> fs = customFiles();
            if (idx - 1 < fs.size()) {
                File f = fs.get(idx - 1);
                img = readValid(f);
                name = img != null ? trimName(f.getName()) : "Error: " + lastError;
            } else {
                name = "Default";
            }
        }
        boolean custom = img != null;
        if (img == null) img = readDefault();
        usingDefault = !custom;
        upload(img);
    }

    private static BufferedImage readValid(File f) {
        try {
            if (f.length() > MAX_BYTES) { lastError = "file kebesaran"; return null; }
            BufferedImage img = ImageIO.read(f);
            if (img == null) { lastError = "bukan PNG"; return null; }
            int w = img.getWidth(), h = img.getHeight();
            if (w != 64 || (h != 64 && h != 32)) { lastError = "harus 64x64"; return null; }
            return img;
        } catch (IOException e) {
            lastError = "gagal dibaca";
            return null;
        }
    }

    private static BufferedImage readDefault() {
        try (InputStream in = SkinPreview.class.getResourceAsStream("/assets/rsclient/skin/default.png")) {
            if (in == null) return null;
            return ImageIO.read(in);
        } catch (IOException e) {
            return null;
        }
    }

    private static void upload(BufferedImage img) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (tex != null) {
            mc.getTextureManager().destroyTexture(TEX_ID);
            tex = null;
        }
        if (img == null) return;
        int w = img.getWidth(), h = img.getHeight();
        NativeImage ni = new NativeImage(w, h, false);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) ni.setColorArgb(x, y, img.getRGB(x, y));
        }
        tex = new NativeImageBackedTexture(() -> "rsclient_skin", ni);
        mc.getTextureManager().registerTexture(TEX_ID, tex);
        tex.upload();
        tw = w;
        th = h;
    }

    private static String trimName(String s) {
        String n = s.toLowerCase(Locale.ROOT).endsWith(".png") ? s.substring(0, s.length() - 4) : s;
        return n.length() > 14 ? n.substring(0, 14) : n;
    }

    private SkinPreview() {}
}
