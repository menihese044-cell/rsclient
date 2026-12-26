package dev.rsclient;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;

/**
 * Pengukur performa JUJUR: rata-rata FPS, 1% low, min, plus benchmark 30 detik yang disimpan ke
 * config/rsclient/benchmarks.txt. Dipakai buat ngebandingin profil / laptop tanpa nebak-nebak.
 */
public final class PerfStats {
    private static final float[] FT = new float[480];
    private static int pos, filled, tickN;
    private static long last;
    private static String[] lines = {"AVG  -", "1%   -", "MIN  -"};

    private static boolean benching;
    private static long benchEndNs;
    private static final float[] BENCH = new float[60000];
    private static int benchN;

    private static float avgFpsVal, low1Val, low01Val, minVal, maxVal;

    public static final String[] PROFILES = {"Ultra Performance", "Balanced", "Visual Quality", "Custom"};

    /** Dipanggil sekali per frame yang dirender (dari HUD). */
    public static void frame() {
        long now = System.nanoTime();
        if (last != 0) {
            float ms = (now - last) / 1_000_000f;
            if (ms > 0 && ms < 1000) {
                FT[pos] = ms;
                pos = (pos + 1) % FT.length;
                if (filled < FT.length) filled++;
                if (benching && benchN < BENCH.length) BENCH[benchN++] = ms;
            }
        }
        last = now;
    }

    public static String[] lines() { return lines; }
    public static boolean ready() { return filled >= 120; }
    public static double avgFps() { return avgFpsVal; }
    public static double low1Fps() { return low1Val; }
    public static double low01Fps() { return low01Val; }
    public static double minFps() { return minVal; }
    public static double maxFps() { return maxVal; }
    public static boolean benching() { return benching; }

    public static void tick(MinecraftClient mc) {
        if (benching && System.nanoTime() >= benchEndNs) finish(mc);
        if (++tickN % 10 != 0) return;
        if (!RsConfig.get().on("perfStats") && !benching && !RsConfig.get().on("adaptive") && !RsConfig.get().on("statsFull")) return;
        int n = filled;
        if (n < 20) return;
        float[] a = Arrays.copyOf(FT, n);
        double sum = 0;
        for (float v : a) sum += v;
        Arrays.sort(a);
        float avg = (float) (sum / n);
        float p99 = a[Math.min(n - 1, (int) (n * 0.99))];
        float worst = a[n - 1];
        avgFpsVal = 1000f / avg;
        low1Val = 1000f / p99;
        low01Val = 1000f / a[Math.min(n - 1, (int) (n * 0.999))];
        minVal = 1000f / a[n - 1];
        maxVal = 1000f / a[0];
        String extra = benching ? "BENCH " + Math.max(0, (benchEndNs - System.nanoTime()) / 1_000_000_000L) + "s" : "frame " + Math.round(avg * 10) / 10.0 + " ms";
        String l0 = "AVG  " + Math.round(1000f / avg) + " fps";
        String l1 = "1%   " + Math.round(1000f / p99) + " fps";
        String l2 = "MIN  " + Math.round(1000f / worst) + " fps";
        lines = Adaptive.level > 0
                ? new String[]{l0, l1, l2, extra, "ADAPT L" + Adaptive.level}
                : new String[]{l0, l1, l2, extra};
    }

    public static void startBenchmark(MinecraftClient mc, int seconds) {
        if (mc.player == null) return;
        benchN = 0;
        benching = true;
        benchEndNs = System.nanoTime() + seconds * 1_000_000_000L;
        mc.player.sendMessage(Text.literal("[RS] Benchmark " + seconds
                + " detik dimulai. Diam di tempat tes (atau jalan rute yang sama tiap tes)."), false);
    }

    private static void finish(MinecraftClient mc) {
        benching = false;
        int n = benchN;
        if (n < 30) {
            if (mc.player != null) mc.player.sendMessage(Text.literal("[RS] Benchmark gagal: frame terlalu sedikit."), false);
            return;
        }
        float[] a = Arrays.copyOf(BENCH, n);
        double sum = 0;
        for (float v : a) sum += v;
        Arrays.sort(a);
        double avg = sum / n;
        double fpsAvg = 1000.0 / avg;
        double low1 = 1000.0 / a[Math.min(n - 1, (int) (n * 0.99))];
        double low01 = 1000.0 / a[Math.min(n - 1, (int) (n * 0.999))];
        double fpsMin = 1000.0 / a[n - 1];
        double fpsMax = 1000.0 / a[0];

        RsConfig c = RsConfig.get();
        int prof = (int) Math.max(0, Math.min(3, c.val("perfProfile")));
        String head = String.format("=== %s | Profil: %s ===",
                LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")), PROFILES[prof]);
        String res = String.format("Frame: %d | Rata-rata: %.1f fps | 1%% low: %.1f | 0.1%% low: %.1f | Min: %.1f | Max: %.1f",
                n, fpsAvg, low1, low01, fpsMin, fpsMax);
        String cfgLine = String.format("View: %d | Sim: %d | Clean Visual: %d | Particle budget: %d | DropCull: %s(%d) | DecorCull: %s(%d)",
                mc.options.getViewDistance().getValue(), mc.options.getSimulationDistance().getValue(),
                (int) c.val("cleanVisual"), (int) c.val("particleBudget"),
                c.on("dropCull") ? "on" : "off", (int) c.val("dropDist"),
                c.on("decorCull") ? "on" : "off", (int) c.val("decorDist"));
        cfgLine += "\n" + SystemInfo.summary();
        try {
            Path f = FabricLoader.getInstance().getConfigDir().resolve("rsclient").resolve("benchmarks.txt");
            Files.createDirectories(f.getParent());
            Files.writeString(f, head + "\n" + res + "\n" + cfgLine + "\n\n",
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (Exception e) {
            RsClientMod.LOG.warn("Gagal nulis benchmark", e);
        }
        if (mc.player != null) {
            mc.player.sendMessage(Text.literal(String.format(
                    "[RS] Benchmark selesai: avg %.0f fps | 1%% low %.0f | min %.0f. Detail ada di config/rsclient/benchmarks.txt",
                    fpsAvg, low1, fpsMin)), false);
        }
    }

    private PerfStats() {}
}
