package dev.rsclient;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.opengl.GL11;

import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** System Doctor: cek GPU, RAM, CPU, mod optimasi, lalu kasih saran yang spesifik. */
public final class SystemInfo {
    /** level: 0 info, 1 oke, 2 peringatan */
    public record Line(int level, String text) {}

    private static String gpu, vendor, glVersion;
    private static boolean tried;

    /** Wajib dipanggil dari render thread (thread utama Minecraft). */
    public static void probeGpu() {
        if (tried) return;
        tried = true;
        try {
            gpu = GL11.glGetString(GL11.GL_RENDERER);
            vendor = GL11.glGetString(GL11.GL_VENDOR);
            glVersion = GL11.glGetString(GL11.GL_VERSION);
        } catch (Throwable ignored) { }
    }

    private static boolean integrated(String g) {
        String l = g.toLowerCase();
        if (l.contains("intel")) return true;
        if (l.contains("radeon") && !l.contains(" rx ") && !l.contains("rx ") && (l.contains("graphics") || l.contains("vega"))) return true;
        return false;
    }

    private static long physicalMb() {
        try {
            Object os = ManagementFactory.getOperatingSystemMXBean();
            Class<?> c = Class.forName("com.sun.management.OperatingSystemMXBean");
            if (c.isInstance(os)) return ((Number) c.getMethod("getTotalMemorySize").invoke(os)).longValue() / 1048576L;
        } catch (Throwable ignored) { }
        return -1;
    }

    /** Nama GPU pendek buat HUD (sudah terdeteksi lewat probeGpu, dipanggil dari thread render). */
    public static String gpuName() {
        probeGpu();
        return gpu == null ? "?" : gpu;
    }

    public static String summary() {
        probeGpu();
        long max = Runtime.getRuntime().maxMemory() / 1048576L;
        return "GPU: " + (gpu == null ? "?" : gpu) + " | RAM Java maks: " + max + " MB | CPU thread: "
                + Runtime.getRuntime().availableProcessors() + " | Sodium: "
                + (FabricLoader.getInstance().isModLoaded("sodium") ? "ya" : "tidak");
    }

    public static List<Line> report(MinecraftClient mc) {
        probeGpu();
        List<Line> o = new ArrayList<>();
        FabricLoader fl = FabricLoader.getInstance();

        // --- GPU ---
        String g = gpu == null ? "tidak terdeteksi" : gpu;
        boolean soft = g.toLowerCase().contains("llvmpipe") || g.toLowerCase().contains("software");
        boolean igpu = gpu != null && integrated(g);
        o.add(new Line(soft || igpu ? 2 : 1, "GPU: " + g));
        if (glVersion != null) o.add(new Line(0, "OpenGL: " + glVersion));
        if (soft) {
            o.add(new Line(2, "  Game jalan dengan rendering SOFTWARE (sangat lambat). Update driver GPU."));
        } else if (igpu) {
            o.add(new Line(2, "  Game lagi pakai GPU bawaan (iGPU). Kalau laptop lu punya NVIDIA / AMD RX, ini penyebab FPS rendah nomor satu."));
            o.add(new Line(2, "  Benerin: Windows Settings > System > Display > Graphics > Add Desktop app > pilih javaw.exe (folder Java launcher lu) > Options > High performance."));
            o.add(new Line(0, "  Tips: jalankan game lagi, lalu cek halaman ini. Kalau GPU-nya sudah NVIDIA / RX, berhasil."));
        } else if (gpu != null) {
            o.add(new Line(1, "  GPU dedicated terdeteksi."));
        }

        // --- RAM / CPU / Java ---
        long max = Runtime.getRuntime().maxMemory() / 1048576L;
        long phys = physicalMb();
        o.add(new Line(max < 2048 ? 2 : 1, "RAM untuk Java (maks): " + max + " MB"));
        if (max < 2048) o.add(new Line(2, "  Terlalu kecil. Di launcher naikin ke sekitar 4096 MB (JVM argumen -Xmx4G)."));
        if (phys > 0) {
            o.add(new Line(phys < 7500 ? 2 : 0, "RAM fisik PC: " + phys + " MB"));
            if (phys < 7500) o.add(new Line(2, "  RAM total kecil. Tutup aplikasi lain (browser, dll) pas main."));
            if (max > phys * 0.6) o.add(new Line(2, "  Alokasi Java lebih dari 60% RAM fisik. Turunin biar Windows nggak swap ke disk."));
        }
        int cpu = Runtime.getRuntime().availableProcessors();
        o.add(new Line(cpu < 4 ? 2 : 0, "CPU thread: " + cpu));
        o.add(new Line(0, "Java: " + System.getProperty("java.version") + " (" + System.getProperty("java.vm.name") + ")"));

        // --- mod optimasi ---
        boolean sodium = fl.isModLoaded("sodium");
        o.add(new Line(sodium ? 1 : 2, "Sodium: " + (sodium ? "terpasang" : "BELUM terpasang")));
        if (!sodium) o.add(new Line(2, "  Sodium itu optimasi chunk terbesar buat Minecraft. Pasang dari Modrinth (aman bareng RS Client)."));
        if (fl.isModLoaded("iris")) o.add(new Line(0, "Iris (shader) terpasang: efek shader memang makan FPS besar."));
        if (fl.isModLoaded("entityculling") || fl.isModLoaded("moreculling")) {
            o.add(new Line(0, "Mod culling lain terdeteksi. Occlusion Culling RS bisa dimatiin biar nggak dobel kerja."));
        }

        // --- setelan game ---
        int vd = mc.options.getViewDistance().getValue();
        o.add(new Line(vd > 16 && igpu ? 2 : 0, "Render distance: " + vd + " chunk | Simulation: " + mc.options.getSimulationDistance().getValue()));
        if (vd > 16 && igpu) o.add(new Line(2, "  Render distance tinggi + GPU bawaan = berat. Coba profil Ultra Performance."));
        int mf = mc.options.getMaxFps().getValue();
        o.add(new Line(0, "Max FPS: " + (mf >= 260 ? "tanpa batas" : String.valueOf(mf)) + " | Profil RS: "
                + PerfStats.PROFILES[(int) Math.max(0, Math.min(3, RsConfig.get().val("perfProfile")))]));
        boolean vsync = mc.options.getEnableVsync().getValue();
        o.add(new Line(vsync ? 2 : 1, "VSync: " + (vsync ? "NYALA" : "mati")));
        if (vsync) o.add(new Line(2, "  VSync nyala = FPS dikunci ke refresh rate layar (misal 60 atau 144). Matikan di Options > Video Settings kalau mau FPS bebas."));
        o.add(new Line(0, "Laptop: colok charger dan set Power mode ke Best performance."));
        return o;
    }

    public static String toText(List<Line> lines) {
        StringBuilder sb = new StringBuilder("RS Client - System Doctor\n");
        for (Line l : lines) sb.append(l.level() == 2 ? "[!] " : (l.level() == 1 ? "[OK] " : "[i] ")).append(l.text().trim()).append('\n');
        return sb.toString();
    }

    public static String save(List<Line> lines) {
        try {
            Path f = FabricLoader.getInstance().getConfigDir().resolve("rsclient").resolve("system_report.txt");
            Files.createDirectories(f.getParent());
            Files.writeString(f, toText(lines));
            return f.toString();
        } catch (Exception e) {
            return null;
        }
    }

    private SystemInfo() {}
}
