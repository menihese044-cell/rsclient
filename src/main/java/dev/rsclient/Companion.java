package dev.rsclient;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.ScreenHandlerProvider;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * RS Companion (offline): avatar di pojok kanan atas, danger alert, loot log untuk chest yang beneran
 * dibuka, dan chat lokal berbasis aturan. Cuma pakai data yang udah dimuat client. Nggak ada internet.
 */
public final class Companion {
    private static final Set<EntityType<?>> DANGER = Set.of(
            EntityType.CREEPER, EntityType.SKELETON, EntityType.STRAY, EntityType.WITHER_SKELETON,
            EntityType.WARDEN, EntityType.BLAZE, EntityType.GHAST, EntityType.RAVAGER,
            EntityType.EVOKER, EntityType.PIGLIN_BRUTE);

    private static final Map<String, String> LOOT = new LinkedHashMap<>();
    private static final Map<String, Integer> pending = new LinkedHashMap<>();
    private static Screen trackScreen;
    private static String trackPos;

    private static int tickN;
    private static String dangerName;
    private static double dangerDist = 999;
    private static EntityType<?> dangerType, lastDangerType;
    private static String bubble = "";
    private static long speakUntil;
    private static boolean openRequest, wasDown;

    /** Companion ngomong (bubble di samping avatar, status Speaking). */
    public static void say(String text) {
        bubble = text == null ? "" : text.replace("\n", " | ");
        speakUntil = System.currentTimeMillis() + 6000;
    }

    // ------------------------------------------------------------ tick (20x/detik)
    public static void tick(MinecraftClient mc) {
        if (mc.player == null || mc.world == null) {
            dangerName = null;
            dangerType = null;
            lastDangerType = null;
            if (trackScreen != null) { trackScreen = null; pending.clear(); }
            return;
        }
        RsConfig cfg = RsConfig.get();
        if (openRequest) {
            openRequest = false;
            if (mc.currentScreen == null) mc.setScreen(new CompanionChatScreen(null));
        }
        if (++tickN % 10 == 0) scanDanger(mc, cfg);
        trackLoot(mc, cfg);
    }

    /** Cuma entity yang udah ada di client. Mob jauh di luar chunk yang dimuat nggak kebaca. */
    private static void scanDanger(MinecraftClient mc, RsConfig cfg) {
        dangerName = null;
        dangerType = null;
        dangerDist = 999;
        if (cfg.on("companionDanger")) {
            for (Entity e : mc.world.getEntities()) {
                if (!DANGER.contains(e.getType())) continue;
                double d = mc.player.distanceTo(e);
                if (d <= 24 && d < dangerDist) {
                    dangerDist = d;
                    dangerName = e.getName().getString();
                    dangerType = e.getType();
                }
            }
        }
        if (dangerType != null && dangerDist <= 16) {
            if (dangerType != lastDangerType) {
                lastDangerType = dangerType;
                say(tipFor(dangerType));
            }
        } else {
            lastDangerType = null;
        }
    }

    /** Loot log: cuma chest/barrel/shulker yang lagi lu buka. Isinya dicatat selama layar kebuka, disimpan pas ditutup. */
    private static void trackLoot(MinecraftClient mc, RsConfig cfg) {
        Screen cur = mc.currentScreen;
        if (cur instanceof ScreenHandlerProvider<?> p && p.getScreenHandler() instanceof GenericContainerScreenHandler g) {
            if (cur != trackScreen) {
                commitLoot(cfg);
                trackScreen = cur;
                trackPos = posOf(mc);
            }
            pending.clear();
            int n = Math.min(g.getRows() * 9, g.slots.size()); // slot pemain di belakang kotak ini nggak dihitung
            for (int i = 0; i < n; i++) {
                ItemStack st = g.slots.get(i).getStack();
                if (!st.isEmpty()) pending.merge(st.getName().getString(), st.getCount(), Integer::sum);
            }
        } else if (trackScreen != null) {
            commitLoot(cfg);
            trackScreen = null;
        }
    }

    private static void commitLoot(RsConfig cfg) {
        if (pending.isEmpty()) return;
        if (cfg.on("companionLoot")) {
            StringBuilder sb = new StringBuilder();
            int k = 0;
            for (Map.Entry<String, Integer> en : pending.entrySet()) {
                if (k++ >= 6) break;
                if (sb.length() > 0) sb.append(", ");
                sb.append(en.getKey()).append(" x").append(en.getValue());
            }
            String key = trackPos != null ? trackPos : "chest#" + (LOOT.size() + 1);
            LOOT.remove(key);
            LOOT.put(key, sb.toString());
            while (LOOT.size() > 100) LOOT.remove(LOOT.keySet().iterator().next());
            appendFile(key + " | " + sb);
        }
        pending.clear();
    }

    private static String posOf(MinecraftClient mc) {
        if (mc.crosshairTarget instanceof BlockHitResult hit) {
            BlockPos p = hit.getBlockPos();
            return p.getX() + "," + p.getY() + "," + p.getZ();
        }
        return null;
    }

    private static void appendFile(String line) {
        try {
            Path f = FabricLoader.getInstance().getConfigDir().resolve("rsclient").resolve("loot.txt");
            Files.createDirectories(f.getParent());
            Files.writeString(f, line + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException ignored) { }
    }

    // ------------------------------------------------------------ render (HUD)
    public static void render(DrawContext ctx, RenderTickCounter tc) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.options.hudHidden) return;
        RsConfig cfg = RsConfig.get();
        HudStyle.refresh();
        TextRenderer tr = mc.textRenderer;
        int sw = ctx.getScaledWindowWidth();

        if (cfg.on("companionDanger") && dangerName != null && dangerDist <= 16) {
            String msg = "! " + dangerName + " " + (int) dangerDist + " blok";
            int w = tr.getWidth(msg) + 16;
            int x = (sw - w) / 2;
            Gfx.rrect(ctx, x, 6, w, 16, 5, 0xB82A0A0A);
            ctx.fill(x, 6, x + w, 7, 0xFFFF5252);
            ctx.drawText(tr, msg, x + 8, 10, 0xFFFF8A80, true);
        }

        if (!cfg.on("companion")) return;
        float sc = (float) (cfg.val("companionScale") / 100.0);
        int s = Math.round(44 * sc);
        int x = sw - s - 8, y = 8;
        boolean listening = mc.currentScreen instanceof CompanionChatScreen;
        boolean speaking = System.currentTimeMillis() < speakUntil;
        drawAvatar(ctx, x, y, s, listening, speaking);
        String status = listening ? "Listening" : (speaking ? "Speaking" : "Idle");
        ctx.drawText(tr, status, x + s - tr.getWidth(status), y + s + 3, HudStyle.accent, true);
        if (speaking && !bubble.isEmpty()) drawBubble(ctx, tr, x, y);
        pollClick(mc, x, y, s);
    }

    private static void drawAvatar(DrawContext ctx, int x, int y, int s, boolean listening, boolean speaking) {
        int accent = HudStyle.accent;
        int r = Math.max(3, s / 6);
        Gfx.rrect(ctx, x, y, s, s, r, accent);
        Gfx.rrect(ctx, x + 2, y + 2, s - 4, s - 4, Math.max(2, r - 2), 0xF0080810);
        int e = Math.max(2, s / 7);
        int ey = y + s * 2 / 5;
        int eyeCol = listening ? accent : 0xFFFFFFFF;
        int ex1 = x + s / 4 - e / 2, ex2 = x + s - s / 4 - e / 2;
        ctx.fill(ex1, ey, ex1 + e, ey + e, eyeCol);
        ctx.fill(ex2, ey, ex2 + e, ey + e, eyeCol);
        int mw = s / 2, mx0 = x + (s - mw) / 2, my0 = y + s * 2 / 3;
        int mh = 2;
        if (speaking) mh = 2 + (int) (Math.abs(Math.sin(System.currentTimeMillis() / 120.0)) * (s / 5.0));
        ctx.fill(mx0, my0, mx0 + mw, my0 + mh, 0xFFFFFFFF);
    }

    private static void drawBubble(DrawContext ctx, TextRenderer tr, int x, int y) {
        List<String> lines = Gfx.wrap(tr, bubble, 170);
        int bw = 0;
        for (String l : lines) bw = Math.max(bw, tr.getWidth(l));
        bw += 12;
        int bh = lines.size() * 11 + 8;
        int bx = x - bw - 6;
        Gfx.rrect(ctx, bx, y, bw, bh, 6, 0xC8080810);
        ctx.fill(bx + bw - 2, y + 6, bx + bw, y + bh - 6, HudStyle.accent);
        for (int i = 0; i < lines.size(); i++) {
            ctx.drawText(tr, lines.get(i), bx + 6, y + 4 + i * 11, 0xFFFFFFFF, false);
        }
    }

    /** Klik kiri di avatar = buka chat. Dibaca per frame lewat GLFW. */
    private static void pollClick(MinecraftClient mc, int x, int y, int s) {
        boolean down = GLFW.glfwGetMouseButton(mc.getWindow().getHandle(), GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        boolean edge = down && !wasDown;
        wasDown = down;
        if (!edge || mc.currentScreen != null) return;
        double gx = mc.mouse.getX() * mc.getWindow().getScaledWidth() / (double) mc.getWindow().getWidth();
        double gy = mc.mouse.getY() * mc.getWindow().getScaledHeight() / (double) mc.getWindow().getHeight();
        if (gx >= x && gx < x + s && gy >= y && gy < y + s) openRequest = true;
    }

    // ------------------------------------------------------------ jawaban offline
    public static String answer(String raw) {
        String q = raw == null ? "" : raw.toLowerCase(Locale.ROOT).trim();
        if (q.isEmpty()) return "";
        MinecraftClient mc = MinecraftClient.getInstance();
        if (has(q, "help", "bantuan", "bisa apa"))
            return "Gua bisa jawab: biome, village, ancient city, stronghold, trial, loot, bahaya, creeper, skeleton, warden. Gua juga bisa ngasih tahu mob berbahaya yang lagi deket lu.";
        if (has(q, "biome", "biom", "tempat ini")) return biomeTip(mc);
        if (has(q, "village", "desa"))
            return "Village (desa) biasanya ada di plains, desert, savanna, taiga, dan snowy plains. Cari jalan tanah dan lampu obor.";
        if (has(q, "ancient", "kota kuno"))
            return "Ancient City ada di Deep Dark, jauh di bawah tanah. Di sekitarnya ada sculk sensor dan Warden. Jalan pelan dan jangan berisik.";
        if (has(q, "stronghold", "benteng", "end portal"))
            return "Stronghold ada di bawah tanah. Biasanya dicari pakai Eye of Ender, dan di dalamnya ada ruang End Portal.";
        if (has(q, "trial", "chamber"))
            return "Trial Chamber itu ruang bata di bawah tanah, dengan trial spawner dan vault. Mob dari spawner-nya bisa banyak, jadi siapin jalur mundur.";
        if (has(q, "loot", "chest", "isi")) return lootText();
        if (has(q, "bahaya", "danger", "alert")) return dangerText();
        if (has(q, "creeper")) return tipFor(EntityType.CREEPER);
        if (has(q, "skeleton", "skelet")) return tipFor(EntityType.SKELETON);
        if (has(q, "warden")) return tipFor(EntityType.WARDEN);
        return "Gua belum ngerti. Coba ketik: help, biome, village, ancient city, stronghold, trial, loot, atau bahaya.";
    }

    private static boolean has(String q, String... keys) {
        for (String k : keys) if (q.contains(k)) return true;
        return false;
    }

    private static String biomeTip(MinecraftClient mc) {
        if (mc.world == null || mc.player == null) return "Belum ada dunia yang kebuka.";
        String path = mc.world.getBiome(mc.player.getBlockPos()).getKey()
                .map(k -> k.getValue().getPath()).orElse("unknown");
        return switch (path) {
            case "plains" -> "Plains: dataran luas, cocok buat nyari village.";
            case "desert" -> "Desert: cari desa gurun dan kuil. Panas, jadi bawa air.";
            case "deep_dark" -> "Deep Dark: ada Ancient City dan Warden. Bahaya tinggi, jalan pelan.";
            case "cherry_grove" -> "Cherry Grove: pohon sakura, relatif aman buat ngumpulin bahan.";
            case "jungle" -> "Jungle: hutan lebat, ada kuil jungle dan ocelot.";
            case "mushroom_fields" -> "Mushroom Fields: mob hostile nggak spawn di sini, jadi aman.";
            default -> "Biome ini (" + path + ") belum punya catatan khusus.";
        };
    }

    private static String tipFor(EntityType<?> t) {
        if (t == null) return "";
        if (t == EntityType.CREEPER) return "Creeper meledak. Jaga jarak dan jangan dekat-dekat pas dia mulai mendesis.";
        if (t == EntityType.SKELETON || t == EntityType.STRAY) return "Skeleton nembak dari jauh. Pakai tembok buat ngumpet, lalu serang dari dekat.";
        if (t == EntityType.WITHER_SKELETON) return "Wither Skeleton ngasih efek wither. Hindari pukulannya dan jangan sampai dikepung.";
        if (t == EntityType.WARDEN) return "Warden buta, tapi sensitif sama suara dan getaran. Jangan lari atau loncat di dekatnya.";
        if (t == EntityType.GHAST) return "Ghast nembak fireball. Pakai blok buat nutup pandangan.";
        if (t == EntityType.BLAZE) return "Blaze nembak api dari jauh. Lawan di tempat yang sempit.";
        if (t == EntityType.RAVAGER) return "Ravager kuat banget. Jaga jarak dan cari celah buat mundur.";
        if (t == EntityType.EVOKER) return "Evoker manggil vex dan pakai sihir. Fokus ke dia dulu.";
        if (t == EntityType.PIGLIN_BRUTE) return "Piglin Brute kuat banget. Jangan lawan tanpa armor yang bagus.";
        return "Ada mob berbahaya di sekitar lu.";
    }

    private static String dangerText() {
        if (dangerName == null) return "Aman, nggak ada mob berbahaya di sekitar lu.";
        return "Ada " + dangerName + " sekitar " + (int) dangerDist + " blok. " + tipFor(dangerType);
    }

    private static String lootText() {
        if (LOOT.isEmpty()) return "Belum ada chest yang lu buka.";
        List<String> keys = new ArrayList<>(LOOT.keySet());
        StringBuilder sb = new StringBuilder();
        for (int i = keys.size() - 1, n = 0; i >= 0 && n < 4; i--, n++) {
            String k = keys.get(i);
            if (sb.length() > 0) sb.append("\n");
            sb.append(k).append(": ").append(LOOT.get(k));
        }
        return sb.toString();
    }

    private Companion() {}
}
