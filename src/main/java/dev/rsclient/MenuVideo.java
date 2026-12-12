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
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Locale;

/**
 * Video background Main Menu = urutan gambar (frame_0001.jpg, frame_0002.jpg, ...) di
 * .minecraft/config/rsclient/menu_video/ (+ opsional fps.txt). Tanpa library tambahan:
 *  - thread terpisah (daemon) decode JPEG -> int[]; cuma jalan SELAMA main menu tampil
 *  - render thread nyalin 1 frame ke 1 texture saja (memori konstan, nggak numpuk)
 *  - kalau folder kosong / ada error -> otomatis balik ke panorama vanilla
 */
public final class MenuVideo {
    private static final Identifier TEX_ID = Identifier.of(RsClientMod.ID, "menu_video");

    private static File[] frames = new File[0];
    private static int fps = 20;
    private static volatile boolean running;
    private static volatile int[] ready;
    private static volatile int readyW, readyH, readyIdx = -1;
    private static volatile int tintRgb = -1; // warna rata-rata area kiri-bawah (-1 = belum ada)

    private static NativeImageBackedTexture tex;
    private static int texW, texH, shownIdx = -1;

    public static Path dir() {
        return FabricLoader.getInstance().getConfigDir().resolve("rsclient").resolve("menu_video");
    }

    /** Aman dipanggil berulang. Bikin foldernya otomatis biar gampang dicari. */
    public static void start() {
        if (running) return;
        try {
            Files.createDirectories(dir());
            File[] fs = dir().toFile().listFiles((d, n) -> {
                String l = n.toLowerCase(Locale.ROOT);
                return l.endsWith(".jpg") || l.endsWith(".jpeg") || l.endsWith(".png");
            });
            if (fs == null || fs.length < 2) return;
            Arrays.sort(fs);
            frames = fs;
            fps = readFps();
            running = true;
            Thread t = new Thread(MenuVideo::loop, "RS-MenuVideo");
            t.setDaemon(true);
            t.start();
        } catch (Exception e) {
            RsClientMod.LOG.warn("Menu video nggak bisa dimulai", e);
            running = false;
        }
    }

    /** Warna rata-rata area tombol (0xRRGGBB), atau -1 kalau video nggak aktif. */
    public static int tint() { return running ? tintRgb : -1; }

    public static void stop() {
        running = false;
        tintRgb = -1;
        release();
    }

    private static int readFps() {
        try {
            Path f = dir().resolve("fps.txt");
            if (Files.exists(f)) {
                int v = Integer.parseInt(Files.readString(f).trim());
                return Math.max(5, Math.min(60, v));
            }
        } catch (Exception ignored) { }
        return 20;
    }

    private static void loop() {
        long t0 = System.nanoTime();
        int last = -1;
        while (running) {
            double secs = (System.nanoTime() - t0) / 1_000_000_000.0;
            int target = (int) ((long) (secs * fps) % frames.length);
            if (target != last) {
                try {
                    BufferedImage img = ImageIO.read(frames[target]);
                    if (img != null) {
                        int w = img.getWidth(), h = img.getHeight();
                        int[] px = img.getRGB(0, 0, w, h, null, 0, w);
                        long sr = 0, sg = 0, sb = 0; int cnt = 0;
                        int xMax = (int) (w * 0.32), yMin = (int) (h * 0.55);
                        for (int yy = yMin; yy < h; yy += 8) {
                            for (int xx = 0; xx < xMax; xx += 8) {
                                int c = px[yy * w + xx];
                                sr += (c >> 16) & 255; sg += (c >> 8) & 255; sb += c & 255; cnt++;
                            }
                        }
                        if (cnt > 0) tintRgb = ((int) (sr / cnt) << 16) | ((int) (sg / cnt) << 8) | (int) (sb / cnt);
                        readyW = w;
                        readyH = h;
                        ready = px;
                        readyIdx = target;
                    }
                } catch (Exception e) {
                    RsClientMod.LOG.warn("Frame menu video rusak: {}", frames[target].getName());
                }
                last = target;
            }
            try {
                Thread.sleep(Math.max(2, 1000 / fps / 3));
            } catch (InterruptedException e) {
                return;
            }
        }
    }

    private static void release() {
        ready = null;
        readyIdx = -1;
        shownIdx = -1;
        if (tex != null) {
            MinecraftClient.getInstance().getTextureManager().destroyTexture(TEX_ID);
            tex = null;
        }
    }

    /** Gambar frame terbaru memenuhi layar (mode "cover"). Return false kalau belum ada frame. */
    public static boolean draw(DrawContext ctx, int sw, int sh) {
        int[] px = ready;
        int w = readyW, h = readyH, idx = readyIdx;
        if (!running || px == null || w <= 0 || h <= 0 || px.length < w * h) return false;

        MinecraftClient mc = MinecraftClient.getInstance();
        if (tex == null || w != texW || h != texH) {
            if (tex != null) mc.getTextureManager().destroyTexture(TEX_ID);
            tex = new NativeImageBackedTexture(() -> "rsclient_menu_video", new NativeImage(w, h, false));
            mc.getTextureManager().registerTexture(TEX_ID, tex);
            texW = w;
            texH = h;
            shownIdx = -1;
        }
        if (idx != shownIdx) {
            NativeImage img = tex.getImage();
            if (img == null) return false;
            for (int y = 0; y < h; y++) {
                int row = y * w;
                for (int x = 0; x < w; x++) img.setColorArgb(x, y, px[row + x] | 0xFF000000);
            }
            tex.upload();
            shownIdx = idx;
        }

        double sa = sw / (double) sh, ta = w / (double) h;
        int rw = w, rh = h, u = 0, v = 0;
        if (ta > sa) { rw = (int) Math.round(h * sa); u = (w - rw) / 2; }
        else { rh = (int) Math.round(w / sa); v = (h - rh) / 2; }
        ctx.drawTexture(RenderPipelines.GUI_TEXTURED, TEX_ID, 0, 0, (float) u, (float) v, sw, sh, rw, rh, w, h);
        return true;
    }

    private MenuVideo() {}
}
