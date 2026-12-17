package dev.rsclient;

import java.util.Locale;

/**
 * Suara AI (TTS) pakai sistem bawaan: SAPI lewat PowerShell di Windows, `say` di macOS.
 * Jalan di thread sendiri biar game nggak nge-lag. Cuma aktif kalau pemain nyalain sendiri (opt-in).
 */
public final class Voice {
    private static volatile Process proc;
    private static volatile long busyUntil;

    public static boolean isSpeaking() {
        Process p = proc;
        return (p != null && p.isAlive()) || System.currentTimeMillis() < busyUntil;
    }

    public static void speak(String text) {
        if (text == null || text.isBlank()) return;
        String clean = text.replace("\n", ". ").replace("|", ". ");
        if (clean.length() > 400) clean = clean.substring(0, 400);
        final String t = clean;
        busyUntil = System.currentTimeMillis() + Math.min(12000, t.length() * 70L);
        Thread th = new Thread(() -> run(t), "RS-Voice");
        th.setDaemon(true);
        th.start();
    }

    private static void run(String text) {
        try {
            Process old = proc;
            if (old != null && old.isAlive()) old.destroy(); // jangan numpuk suara
            String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
            ProcessBuilder pb;
            if (os.contains("win")) {
                pb = new ProcessBuilder("powershell", "-NoProfile", "-NonInteractive", "-Command",
                        "Add-Type -AssemblyName System.Speech; "
                        + "$s = New-Object System.Speech.Synthesis.SpeechSynthesizer; "
                        + "try { $s.SelectVoiceByHints('NotSet', 0, 0, [System.Globalization.CultureInfo]'id-ID') } catch { try { $s.SelectVoiceByHints('NotSet', 0, 0, [System.Globalization.CultureInfo]'ms-MY') } catch { } }; "
                        + "$s.Rate = 0; $s.Speak($env:RS_SAY)");
                pb.environment().put("RS_SAY", text); // teks lewat env var, bukan lewat command line
            } else if (os.contains("mac")) {
                pb = new ProcessBuilder("say", text);
            } else {
                return; // platform lain belum didukung, diam aja
            }
            pb.redirectErrorStream(true);
            pb.redirectOutput(ProcessBuilder.Redirect.DISCARD);
            Process p = pb.start();
            proc = p;
            p.waitFor();
        } catch (Exception ignored) {
            // TTS gagal = diam aja, game tetap jalan
        }
    }

    private Voice() {}
}
