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
import java.util.Random;
import java.util.Set;

/**
 * RS Companion (offline): avatar robot animasi, danger alert, memori desa, waypoint, cari item di chest yang
 * pernah dibuka, loot log, chat lokal yang disimpan, dan suara opsional. Cuma pakai data yang pernah dimuat client.
 */
public final class Companion {
    private static final Random RND = new Random();
    private static final Set<EntityType<?>> DANGER = Set.of(
            EntityType.CREEPER, EntityType.SKELETON, EntityType.STRAY, EntityType.WITHER_SKELETON,
            EntityType.WARDEN, EntityType.BLAZE, EntityType.GHAST, EntityType.RAVAGER,
            EntityType.EVOKER, EntityType.PIGLIN_BRUTE);

    private static final int MAX_VILLAGES = 200;
    private static final double MERGE_DIST = 48;
    private static final int CHAT_MAX = 80;

    /** Desa yang pernah kelihatan (villager pernah kemuat). Disimpan ke config biar nggak hilang. */
    private static final class Village {
        double x, z;
        long seen;
    }
    private static final List<Village> VILLAGES = new ArrayList<>();
    private static boolean dataLoaded, villagesDirty;

    private static final List<String> CHAT = new ArrayList<>();
    private static boolean chatLoaded;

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

    private static boolean wpOn;
    private static double wpX, wpZ;
    private static String wpName = "Desa";

    // ---- animasi avatar ----
    private static int animType = -1;          // -1 = nggak ada animasi
    private static long animStart;
    private static final long ANIM_MS = 900;
    private static long nextIdle, nextBlink, blinkUntil;

    /** Companion ngomong: bubble di samping avatar + animasi + (kalau dinyalain) suara. */
    public static void say(String text) {
        String t = text == null ? "" : text;
        bubble = t.replace("\n", " | ");
        speakUntil = System.currentTimeMillis() + 6000;
        playAnim();
        if (RsConfig.get().on("companionVoice")) Voice.speak(t);
    }

    // ------------------------------------------------------------ tick (20x/detik)
    public static void tick(MinecraftClient mc) {
        if (mc.player == null || mc.world == null) {
            dangerName = null;
            dangerType = null;
            lastDangerType = null;
            if (trackScreen != null) { trackScreen = null; pending.clear(); }
            if (villagesDirty) saveVillages();
            return;
        }
        RsConfig cfg = RsConfig.get();
        if (!dataLoaded) loadData();
        boolean keyPressed = RsClientMod.companionKey != null && RsClientMod.companionKey.wasPressed();
        if (openRequest || (keyPressed && mc.currentScreen == null)) {
            openRequest = false;
            if (mc.currentScreen == null) mc.setScreen(new CompanionChatScreen(null));
        }
        tickN++;
        // pas ngebut, scan dijarangin biar nggak nambah beban
        if (tickN % (CullBudget.fast() ? 40 : 10) == 0) scanDanger(mc, cfg);
        if (tickN % 40 == 0) scanVillages(mc, cfg);
        if (tickN % 10 == 0) checkArrival(mc, cfg);
        if (villagesDirty && tickN % 200 == 0) saveVillages();
        maybeChatty(mc, cfg);
        trackLoot(mc, cfg);
    }

    /** Cuma entity yang udah ada di client. Mob di luar chunk yang kemuat nggak kebaca. */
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

    // ------------------------------------------------------------ memori desa
    /** Villager yang kemuat dicatet sebagai desa. Villager di dekat desa yang udah ada digabung ke situ. */
    private static void scanVillages(MinecraftClient mc, RsConfig cfg) {
        long now = System.currentTimeMillis();
        for (Entity e : mc.world.getEntities()) {
            if (e.getType() != EntityType.VILLAGER) continue;
            double x = e.getX(), z = e.getZ();
            Village hit = nearestVillage(x, z, MERGE_DIST * MERGE_DIST);
            if (hit != null) {
                hit.seen = now;
                villagesDirty = true;
            } else if (VILLAGES.size() < MAX_VILLAGES) {
                Village v = new Village();
                v.x = x;
                v.z = z;
                v.seen = now;
                VILLAGES.add(v);
                villagesDirty = true;
            }
        }
    }

    private static Village nearestVillage(double x, double z, double limitSq) {
        Village best = null;
        double bd = limitSq;
        for (Village v : VILLAGES) {
            double dx = v.x - x, dz = v.z - z;
            double d = dx * dx + dz * dz;
            if (d < bd) { bd = d; best = v; }
        }
        return best;
    }

    private static void saveVillages() {
        try {
            Path f = dataDir().resolve("villages.txt");
            Files.createDirectories(f.getParent());
            StringBuilder sb = new StringBuilder();
            for (Village v : VILLAGES) sb.append(v.x).append(';').append(v.z).append(';').append(v.seen).append('\n');
            Files.writeString(f, sb.toString());
            villagesDirty = false;
        } catch (IOException ignored) { }
    }

    private static void loadData() {
        dataLoaded = true;
        try {
            Path vf = dataDir().resolve("villages.txt");
            if (Files.exists(vf)) {
                for (String line : Files.readAllLines(vf)) {
                    String[] p = line.split(";");
                    if (p.length < 3 || VILLAGES.size() >= MAX_VILLAGES) continue;
                    Village v = new Village();
                    v.x = Double.parseDouble(p[0]);
                    v.z = Double.parseDouble(p[1]);
                    v.seen = Long.parseLong(p[2]);
                    VILLAGES.add(v);
                }
            }
        } catch (Exception ignored) { }
        try {
            Path lf = dataDir().resolve("loot.txt");
            if (Files.exists(lf)) {
                for (String line : Files.readAllLines(lf)) {
                    int sep = line.indexOf(" | ");
                    if (sep <= 0) continue;
                    LOOT.put(line.substring(0, sep), line.substring(sep + 3));
                }
            }
        } catch (Exception ignored) { }
    }

    // ------------------------------------------------------------ riwayat chat (disimpan)
    /** Riwayat chat. Pertama kali dipanggil, dimuat dari config/rsclient/chat.txt. */
    public static List<String> chatLog() {
        if (!chatLoaded) {
            chatLoaded = true;
            try {
                Path f = dataDir().resolve("chat.txt");
                if (Files.exists(f)) {
                    for (String l : Files.readAllLines(f)) {
                        if (!l.isBlank()) CHAT.add(l);
                    }
                }
            } catch (Exception ignored) { }
        }
        return CHAT;
    }

    /** Nambah satu baris chat dan langsung disimpan ke file. */
    public static void addChat(String line) {
        chatLog();
        CHAT.add(line);
        while (CHAT.size() > CHAT_MAX) CHAT.remove(0);
        try {
            Path f = dataDir().resolve("chat.txt");
            Files.createDirectories(f.getParent());
            Files.writeString(f, String.join("\n", CHAT) + "\n");
        } catch (IOException ignored) { }
    }

    // ------------------------------------------------------------ waypoint
    private static void setWaypoint(double x, double z, String name) {
        wpX = x;
        wpZ = z;
        wpName = name;
        wpOn = true;
    }

    private static void checkArrival(MinecraftClient mc, RsConfig cfg) {
        if (!wpOn) return;
        if (!cfg.on("companionWaypoint")) { wpOn = false; return; }
        double dx = wpX - mc.player.getX(), dz = wpZ - mc.player.getZ();
        if (Math.sqrt(dx * dx + dz * dz) < 12) {
            wpOn = false;
            say(pick("Udah nyampe, bro! Cek sekitar lu.", "Nah, sampe! Lokasinya di deket lu sekarang."));
        }
    }

    // ------------------------------------------------------------ loot log
    /** Loot log: cuma chest, barrel, atau shulker yang lagi lu buka. Dicatat selama layar kebuka, disimpan pas ditutup. */
    private static void trackLoot(MinecraftClient mc, RsConfig cfg) {
        Screen cur = mc.currentScreen;
        if (cur instanceof ScreenHandlerProvider<?> p && p.getScreenHandler() instanceof GenericContainerScreenHandler g) {
            if (cur != trackScreen) {
                commitLoot(cfg);
                trackScreen = cur;
                trackPos = posOf(mc);
            }
            pending.clear();
            int n = Math.min(g.getRows() * 9, g.slots.size()); // slot inventory pemain nggak dihitung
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

    private static BlockPos parsePos(String key) {
        String[] p = key.split(",");
        if (p.length != 3) return null;
        try {
            return new BlockPos(Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2]));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Path dataDir() {
        return FabricLoader.getInstance().getConfigDir().resolve("rsclient");
    }

    private static void appendFile(String line) {
        try {
            Path f = dataDir().resolve("loot.txt");
            Files.createDirectories(f.getParent());
            Files.writeString(f, line + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException ignored) { }
    }

    // ------------------------------------------------------------ animasi avatar
    /** Animasi acak: bounce, wiggle, nod, atau hop. */
    public static void playAnim() {
        animType = RND.nextInt(4);
        animStart = System.currentTimeMillis();
    }

    /** Animasi idle acak tiap 8 sampai 20 detik, plus kedip acak tiap 2.5 sampai 5 detik. */
    private static void updateAnimState(long now) {
        if (nextIdle == 0) nextIdle = now + 8000 + RND.nextInt(12000);
        if (now >= nextIdle) {
            playAnim();
            nextIdle = now + 8000 + RND.nextInt(12000);
        }
        if (nextBlink == 0) nextBlink = now + 2500 + RND.nextInt(2500);
        if (now >= nextBlink) {
            blinkUntil = now + 140;
            nextBlink = now + 2500 + RND.nextInt(2500);
        }
    }

    /** Offset {dx, dy} avatar: bob idle + animasi yang lagi jalan. */
    private static float[] animOffset(int s, long now) {
        float dx = 0;
        float dy = (float) (Math.sin(now / 600.0) * 1.5);
        if (animType >= 0 && now - animStart < ANIM_MS) {
            double t = (now - animStart) / (double) ANIM_MS;
            double env = Math.sin(t * Math.PI);
            switch (animType) {
                case 0 -> dy += -Math.abs(Math.sin(t * Math.PI * 3)) * s * 0.18 * env;
                case 1 -> dx += Math.sin(t * Math.PI * 6) * s * 0.10 * env;
                case 2 -> dy += Math.sin(t * Math.PI * 4) * s * 0.07;
                default -> dy += -Math.sin(t * Math.PI) * s * 0.30;
            }
        }
        return new float[]{dx, dy};
    }

    /** Gambar avatar robot di posisi x,y ukuran s. Dipakai di HUD dan di layar chat. */
    public static void drawAvatarAt(DrawContext ctx, int x, int y, int s, boolean listening, boolean speaking) {
        long now = System.currentTimeMillis();
        updateAnimState(now);
        float[] off = animOffset(s, now);
        int ax = x + Math.round(off[0]), ay = y + Math.round(off[1]);
        int accent = HudStyle.accent;
        int cx = ax + s / 2;

        // antena + ujungnya yang berkedip
        int aw = Math.max(2, s / 14), ah = Math.max(3, s / 5);
        ctx.fill(cx - aw / 2, ay - ah, cx - aw / 2 + aw, ay + 1, 0xFFB8B8C8);
        int tip = Math.max(3, s / 9);
        int tipCol = listening ? accent : (speaking ? 0xFFFF80C0 : 0xFFFFFFFF);
        ctx.fill(cx - tip / 2, ay - ah - tip + 1, cx - tip / 2 + tip, ay - ah + 1, tipCol);

        // kepala
        int r = Math.max(4, s / 4);
        Gfx.rrect(ctx, ax, ay, s, s, r, accent);
        Gfx.rrect(ctx, ax + 2, ay + 2, s - 4, s - 4, Math.max(3, r - 2), 0xF0080810);

        // mata (kedip = tipis)
        int e = Math.max(3, s / 6);
        int ey = ay + s * 2 / 5;
        int eyeCol = listening ? accent : 0xFFFFFFFF;
        boolean blink = now < blinkUntil;
        int eh = blink ? 1 : e;
        int eyTop = ey + (e - eh) / 2;
        int ex1 = ax + s / 4 - e / 2, ex2 = ax + s - s / 4 - e / 2;
        ctx.fill(ex1, eyTop, ex1 + e, eyTop + eh, eyeCol);
        ctx.fill(ex2, eyTop, ex2 + e, eyTop + eh, eyeCol);

        // pipi
        int ck = Math.max(2, s / 9), cy = ey + e + 2;
        ctx.fill(ax + s / 7, cy, ax + s / 7 + ck, cy + ck, 0x80FF80C0);
        ctx.fill(ax + s - s / 7 - ck, cy, ax + s - s / 7, cy + ck, 0x80FF80C0);

        // mulut (kebuka-tutup pas ngomong)
        int mw = s / 3, mx0 = ax + (s - mw) / 2, my0 = ay + s * 3 / 4 - 2;
        int mh = 2;
        if (speaking) mh = 2 + (int) (Math.abs(Math.sin(now / 110.0)) * (s / 6.0));
        ctx.fill(mx0, my0, mx0 + mw, my0 + mh, 0xFFFFFFFF);
    }

    // ------------------------------------------------------------ render (HUD)
    public static void render(DrawContext ctx, RenderTickCounter tc) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.options.hudHidden) return;
        RsConfig cfg = RsConfig.get();
        HudStyle.refresh();
        TextRenderer tr = mc.textRenderer;
        int sw = ctx.getScaledWindowWidth();
        int sh = ctx.getScaledWindowHeight();

        if (cfg.on("companionDanger") && dangerName != null && dangerDist <= 16) {
            String msg = "! " + dangerName + " " + (int) dangerDist + " blok";
            int w = tr.getWidth(msg) + 16;
            int x = (sw - w) / 2;
            Gfx.rrect(ctx, x, 6, w, 16, 5, 0xB82A0A0A);
            ctx.fill(x, 6, x + w, 7, 0xFFFF5252);
            ctx.drawText(tr, msg, x + 8, 10, 0xFFFF8A80, true);
        }

        if (cfg.on("companionWaypoint") && wpOn) {
            double dx = wpX - mc.player.getX(), dz = wpZ - mc.player.getZ();
            String msg = wpName + ": " + (int) Math.sqrt(dx * dx + dz * dz) + " blok " + dirName(dx, dz);
            int w = tr.getWidth(msg) + 16;
            int x = (sw - w) / 2;
            Gfx.rrect(ctx, x, sh - 62, w, 16, 5, 0xB0080810);
            ctx.fill(x, sh - 62, x + 2, sh - 46, HudStyle.accent);
            ctx.drawText(tr, msg, x + 8, sh - 58, HudStyle.accent, true);
        }

        if (!cfg.on("companion")) return;
        float sc = (float) (cfg.val("companionScale") / 100.0);
        int s = Math.round(44 * sc);
        int x = sw - s - 8, y = 8;
        boolean listening = mc.currentScreen instanceof CompanionChatScreen;
        boolean speaking = Voice.isSpeaking() || System.currentTimeMillis() < speakUntil;
        drawAvatarAt(ctx, x, y, s, listening, speaking);
        String status = listening ? "Listening" : (speaking ? "Speaking" : "Idle");
        ctx.drawText(tr, status, x + s - tr.getWidth(status), y + s + 3, HudStyle.accent, true);
        if (speaking && !bubble.isEmpty()) drawBubble(ctx, tr, x, y);
        pollClick(mc, x, y, s);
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
    /** Semua jawaban dapet satu joke di bawahnya, kecuali jawaban serius (peringatan HP, bahaya, larangan). */
    public static String answer(String raw) {
        String core = answerCore(raw);
        if (core.isEmpty() || isSerious(core) || isJoke(core)) return core;
        core = RND.nextInt(100) < 35 ? pick(INTERJ) + " " + core : core;
        return core + "\n" + situationJoke();
    }

    private static boolean isSerious(String s) {
        return s.startsWith("Nggak bisa") || s.contains("tipis bro")
                || (s.startsWith("Ada ") && s.contains(" blok. "));
    }

    private static boolean isJoke(String s) {
        for (String j : JOKES) if (j.equals(s)) return true;
        return false;
    }

    private static String answerCore(String raw) {
        String q = raw == null ? "" : raw.toLowerCase(Locale.ROOT).trim();
        if (q.isEmpty()) return "";
        MinecraftClient mc = MinecraftClient.getInstance();

        if (has(q, "semua", "seluruh") && has(q, "desa", "village", "struktur", "structure", "stronghold", "benteng", "kota kuno", "ancient", "mob"))
            return "Nggak bisa, bro. Data dunia yang belum pernah ke-load nggak dikirim ke client, dan lu juga nggak mau gua bongkar area yang belum keliatan. Jadi gua cuma nunjukin yang pernah lu liat.";
        if (has(q, "halo", "hai", "hei", "hello", "pagi", "siang", "sore", "malam"))
            return pick("Halo bro! Mau nanya apa?", "Hei, lagi nyari apa?", "Yoi, mau ngapain nih?");
        if (has(q, "makasih", "terima kasih", "thanks", "thank you", "thx"))
            return pick("Sama-sama, bro!", "Santai aja, kapan pun.", "Hehe, sama-sama.");
        if (has(q, "siapa lu", "lu siapa", "kamu siapa", "nama lu", "nama kamu"))
            return "Gua RS Companion, temen jalan lu di dunia Minecraft. Gua ngobrol lewat chat, dan bisa ngomong pakai suara kalau lu nyalain.";
        if (has(q, "apa kabar", "gimana kabar", "lagi ngapain", "ngapain"))
            return pick("Santai sih, lu sendiri lagi ngapain?", "Lagi mikirin tips building. Lu mau nanya apa?");
        if (has(q, "lucu", "bercanda", "joke", "becanda"))
            return pickJoke();
        if (has(q, "bosen", "gabut"))
            return "Mau gua cariin desa? Atau cek bahaya di sekitar lu? Kalau mau ketawa, ketik joke.";
        if (has(q, "suara", "voice", "bicara"))
            return voiceCmd(q);
        if (has(q, "hapus waypoint", "stop waypoint", "lepas waypoint", "batal")) {
            wpOn = false;
            return pick("Oke, waypoint gua lepas.", "Siap, arahnya gua hapus.");
        }
        if (has(q, "hp", "darah", "nyawa", "health"))
            return hpText(mc);
        if (has(q, "desa", "village"))
            return villageText(mc);
        if (q.startsWith("cari ")) {
            return cariItem(mc, q.substring(5).trim());
        }
        if (has(q, "biome", "biom", "tempat ini", "lagi di mana", "di mana"))
            return biomeTip(mc);
        if (has(q, "stronghold", "benteng", "end portal", "eye of ender"))
            return "Stronghold ada di bawah tanah. Biasanya dicari pakai Eye of Ender: lempar, ikutin arahnya, lalu gali ke bawah. Lokasinya nggak gua tunjukin, lu harus nyari sendiri.";
        if (has(q, "ancient", "kota kuno", "deep dark"))
            return "Ancient City ada di Deep Dark, jauh di bawah tanah. Di sana ada sculk dan Warden, jadi jalan pelan dan jangan berisik. Lokasinya nggak gua tunjukin, kecuali udah pernah lu liat.";
        if (has(q, "trial", "chamber", "ruang trial"))
            return "Trial Chamber itu ruang bata di bawah tanah, ada trial spawner dan vault. Mob dari spawner-nya bisa banyak, jadi siapin jalur mundur.";
        if (has(q, "creeper")) return tipFor(EntityType.CREEPER);
        if (has(q, "skeleton", "skelet")) return tipFor(EntityType.SKELETON);
        if (has(q, "warden")) return tipFor(EntityType.WARDEN);
        if (has(q, "blaze")) return tipFor(EntityType.BLAZE);
        if (has(q, "ghast")) return tipFor(EntityType.GHAST);
        if (has(q, "bahaya", "danger", "alert", "aman")) return dangerText();
        if (has(q, "loot", "chest", "isi", "barang")) return lootText();
        if (has(q, "help", "bantuan", "bisa apa", "menu")) return helpText();
        if (has(q, "build", "bangun", "rumah", "tips")) return pick(BUILD_TIPS);
        if (has(q, "dekor", "hias")) return pick(DECOR_TIPS);
        if (has(q, "tantangan", "challenge", "misi")) return pick(CHALLENGES);
        if (has(q, "fakta", "fact")) return pick(FACTS);
        if (has(q, "capek", "cape", "lelah")) return pick(TIRED);
        if (has(q, "laper", "lapar", "makan")) return pick(FOOD);
        if (has(q, "ngobrol", "curhat", "temen")) return pick(CHECKINS);
        return "waduh gua gatau maksud lu apa. Tapi " + nearbyThing(mc) + " di sebelah lu kayaknya lebih ngerti.";
    }

    private static String voiceCmd(String q) {
        boolean turnOn = has(q, " on", "nyalain", "nyala", "aktif", "hidupin");
        boolean turnOff = has(q, " off", "matiin", "mati", "diem", "nonaktif");
        if (turnOn) {
            RsConfig.get().set("companionVoice", true);
            RsConfig.save();
            return "Suara AI nyala. Gua bakal ngomong lewat suara bawaan sistem lu.";
        }
        if (turnOff) {
            RsConfig.get().set("companionVoice", false);
            RsConfig.save();
            return "Suara AI mati.";
        }
        return "Suara AI lagi " + (RsConfig.get().on("companionVoice") ? "nyala" : "mati")
                + ". Ketik 'suara on' atau 'suara off' buat ngubah.";
    }

    /** Desa terdekat dari memori (termasuk yang udah jauh dan nggak kemuat lagi). */
    private static String villageText(MinecraftClient mc) {
        if (mc.player == null) return "Belum ada pemain.";
        if (!RsConfig.get().on("companionWaypoint")) return "Waypoint lagi dimatiin di F9 → HUD.";
        double px = mc.player.getX(), pz = mc.player.getZ();
        Village v = nearestVillage(px, pz, Double.POSITIVE_INFINITY);
        if (v == null) {
            return "waduh gua gatau desanya di mana, belum ada yang pernah lu liat. Tapi " + nearbyThing(mc) + " di sebelah lu kayaknya tau.";
        }
        setWaypoint(v.x, v.z, "Desa");
        long mins = (System.currentTimeMillis() - v.seen) / 60000L;
        String ago = mins < 1 ? "baru aja keliatan" : "terakhir keliatan " + mins + " menit lalu";
        double dx = v.x - px, dz = v.z - pz;
        return "Desa terdekat yang pernah lu liat ada sekitar " + (int) Math.sqrt(dx * dx + dz * dz)
                + " blok ke arah " + dirName(dx, dz) + " (" + ago + "). Waypoint-nya gua pasang.";
    }

    /** Cari item di chest yang pernah lu buka. Hasilnya dari isi terakhir pas chest itu ditutup. */
    private static String cariItem(MinecraftClient mc, String term) {
        if (term.isEmpty()) return "Mau cari item apa? Contoh: cari diamond.";
        if (has(term, "stronghold", "benteng", "ancient", "kota kuno", "trial", "struktur"))
            return "Struktur gua cuma bisa ngasih tips, bukan lokasi. Yang bisa gua tunjukin itu desa yang pernah lu liat, sama chest yang lu buka.";
        if (mc.player == null) return "Belum ada pemain.";
        String t = term.toLowerCase(Locale.ROOT);
        int hits = 0;
        String bestKey = null;
        double best = Double.POSITIVE_INFINITY;
        double px = mc.player.getX(), pz = mc.player.getZ();
        for (Map.Entry<String, String> en : LOOT.entrySet()) {
            if (!en.getValue().toLowerCase(Locale.ROOT).contains(t)) continue;
            hits++;
            BlockPos cp = parsePos(en.getKey());
            if (cp == null) continue;
            double dx = cp.getX() + 0.5 - px, dz = cp.getZ() + 0.5 - pz;
            double d = dx * dx + dz * dz;
            if (d < best) { best = d; bestKey = en.getKey(); }
        }
        if (hits == 0) return "waduh gua gatau " + term + " ada di chest mana. Gua cuma nyatet chest yang lu buka sendiri. Tapi " + nearbyThing(mc) + " di sebelah lu kayaknya lebih tau.";
        if (bestKey == null) return "Ada " + hits + " catatan " + term + ", tapi lokasinya nggak kebaca.";
        BlockPos target = parsePos(bestKey);
        setWaypoint(target.getX() + 0.5, target.getZ() + 0.5, "Chest");
        return "Ada " + hits + " chest yang lu buka berisi " + term + ". Yang terdekat udah gua pasang waypoint-nya, sekitar "
                + (int) Math.sqrt(best) + " blok ke arah " + dirName(target.getX() + 0.5 - px, target.getZ() + 0.5 - pz) + ".";
    }

    private static String hpText(MinecraftClient mc) {
        if (mc.player == null) return "Belum ada pemain.";
        float h = mc.player.getHealth(), m = mc.player.getMaxHealth();
        String hp = Math.round(h) + "/" + Math.round(m);
        return h < m * 0.3f
                ? "HP lu " + hp + ", tipis bro. Mundur dulu, makan, dan jangan ngelawan dua mob sekaligus."
                : "HP lu " + hp + ". Masih aman kok.";
    }

    private static String biomeTip(MinecraftClient mc) {
        if (mc.world == null || mc.player == null) return "Belum ada dunia yang kebuka.";
        String path = mc.world.getBiome(mc.player.getBlockPos()).getKey()
                .map(k -> k.getValue().getPath()).orElse("unknown");
        return switch (path) {
            case "plains" -> "Lu lagi di plains, dataran luas. Desa sering ada di biome kayak gini.";
            case "desert" -> "Lu lagi di desert. Cari desa gurun dan kuil. Panas, jadi bawa air.";
            case "savanna" -> "Lu lagi di savanna. Desa savanna sering ada di sini, dan ada jerapah serta zebra.";
            case "deep_dark" -> "Lu lagi di Deep Dark. Ada Ancient City dan Warden. Bahaya tinggi, jalan pelan.";
            case "cherry_grove" -> "Lu lagi di Cherry Grove. Pohon sakura, relatif aman buat ngumpulin bahan.";
            case "jungle" -> "Lu lagi di jungle. Hutan lebat, ada kuil jungle dan ocelot.";
            case "mushroom_fields" -> "Lu lagi di Mushroom Fields. Mob hostile nggak spawn di sini, jadi aman.";
            default -> "Lu lagi di biome " + path + ". Belum ada catatan khusus buat biome ini.";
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
        if (dangerName == null) return "Aman kok, nggak ada mob berbahaya di sekitar lu.";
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

    private static String helpText() {
        return "Gua ngerti: desa (desa terdekat yang pernah lu liat), cari <item> (chest yang lu buka), biome, stronghold, ancient city, trial, creeper, skeleton, warden, blaze, ghast, bahaya, loot, hp, suara on/off, hapus waypoint, sama joke. Gua cuma nunjukin yang pernah lu liat atau buka.";
    }

    private static String dirName(double dx, double dz) {
        double ang = Math.toDegrees(Math.atan2(dx, -dz)); // 0 = utara, 90 = timur
        if (ang < 0) ang += 360;
        String[] names = {"utara", "timur laut", "timur", "tenggara", "selatan", "barat daya", "barat", "barat laut"};
        return names[(int) Math.round(ang / 45.0) % 8];
    }

    private static String pick(String... opts) {
        return opts[RND.nextInt(opts.length)];
    }

    private static boolean has(String q, String... keys) {
        for (String k : keys) if (q.contains(k)) return true;
        return false;
    }

    // ------------------------------------------------------------ AI ngajak ngobrol duluan + joke
    private static long nextChatty;
    private static String lastJoke = "";

    private static final String[] BUILD_TIPS = {
            "Tips building: pakai dua atau tiga jenis blok di dinding, misalnya stone bricks sama mossy stone bricks, biar nggak datar.",
            "Tips building: atap yang dibikin bertangga keluar satu blok keliatan jauh lebih rapi dari atap kotak.",
            "Tips building: bikin jendela di tiap sisi rumah, dan tambah detail pakai trapdoor atau iron bars.",
            "Tips building: mulai dari fondasi dulu. Pondasi yang rapi bikin hasil akhirnya keliatan profesional.",
            "Tips building: ukur simetrinya dulu pakai blok pembantu, biar bangunannya nggak miring."
    };

    private static final String[] DECOR_TIPS = {
            "Tips dekor: taruh lantern gantung di langit-langit, jadi ada cahaya tanpa kelihatan berantakan.",
            "Tips dekor: tanam bunga dan semak di sudut halaman, biar tempatnya terasa hidup.",
            "Tips dekor: pakai flower pot buat nyimpen tanaman kecil di dalam rumah.",
            "Tips dekor: pasang rak buku atau item frame biar dindingnya nggak kosong.",
            "Tips dekor: karpet di lantai kayu bikin ruangan langsung kerasa lebih hangat."
    };

    private static final String[] CHALLENGES = {
            "Tantangan hari ini: bangun rumah kecil 5x5 yang cuma pakai tiga jenis blok.",
            "Tantangan hari ini: cari satu biome baru dan catet satu hal menarik di sana.",
            "Tantangan hari ini: bikin tempat penyimpanan yang rapi, lalu kasih label pakai sign.",
            "Tantangan hari ini: jalan kaki ke desa terdekat tanpa pakai kendaraan.",
            "Tantangan hari ini: bikin kebun kecil dari bibit yang lu dapetin sendiri."
    };

    private static final String[] FACTS = {
            "Fakta: kucing dan ocelot bisa bikin Creeper kabur.",
            "Fakta: Enderman bakal marah kalau lu natap matanya lama-lama.",
            "Fakta: Ghast nembak fireball, jadi blok yang keras bisa nahan serangannya.",
            "Fakta: Iron Golem bakal nyerang mob hostile yang deket desa."
    };

    private static final String[] CHECKINS = {
            "Gimana harian lu, bro? Udah makan belum?",
            "Lagi main santai atau lagi ngebut nyari sesuatu?",
            "Jangan lupa istirahat ya. Mata lu juga perlu libur."
    };

    private static final String[] TIRED = {
            "Capek ya? Istirahat bentar, minum air, terus lanjut lagi.",
            "Santai aja, bro. Nggak harus cepet, yang penting seru."
    };

    private static final String[] FOOD = {
            "Kalau laper, makan roti atau steak dulu. Lapar bikin lu gampang panik pas ada mob.",
            "Simpen makanan di hotbar biar gampang dimakan pas lagi di tengah fight."
    };

    private static final String[] JOKES = {
            "Kenapa Creeper nggak pernah ngajak nongkrong? Soalnya dia selalu meledak di tengah obrolan.",
            "Enderman suka sendirian. Mungkin dia cuma nggak suka diliatin terus.",
            "Skeleton nggak pernah takut. Ya iyalah, dia udah nggak punya apa-apa buat ditakutin.",
            "Gua nggak punya perut, jadi gua nggak pernah laper. Tapi kayaknya gua ngiler liat roti.",
            "Diamond itu kayak mantan: dicari-cari terus, tapi susah ditemuin.",
            "Pickaxe lu itu kayak motivasi: kepake terus, lama-lama abis juga.",
            "Villager dagang terus, soalnya mereka udah kapok nggak dapet emerald.",
            "Creeper kalau dipeluk ya meledak. Hubungan toksik, terdeteksi.",
            "Warden itu tetangga yang nggak suka berisik. Jangan teriak di deket dia.",
            "Lava itu panas, tapi lebih panas lagi kalau lu lupa bawa water bucket.",
            "Ada yang bilang dia nggak pernah mati di Minecraft. Itu bukan pemain, itu legenda.",
            "Gua udah berusaha nggak lucu, tapi kayaknya gagal lagi.",
            "Kubus itu hidupnya lurus-lurus aja, makanya dia nggak pernah stres.",
            "Kalau Ghast nangis, itu wajar. Dia ditembakin fireball mulu.",
            "Cari sesuatu? Coba cek chest, siapa tau isinya jodoh lu.",
            "Kenapa pohon suka berdiri? Soalnya nggak ada yang bisa ngajak dia duduk."
    };

    private static final String[] INTERJ = {"Hmm,", "Eh,", "Wkwk,", "Oke,", "Nah,", "Sip,"};

    private static String pickJoke() {
        String j = pick(JOKES);
        while (j.equals(lastJoke) && JOKES.length > 1) j = pick(JOKES);
        lastJoke = j;
        return j;
    }

    /** AI nyapa duluan tiap 3 sampai 8 menit, tapi nggak pas lagi di chat, ada mob bahaya, atau lagi ngebut. */
    private static void maybeChatty(MinecraftClient mc, RsConfig cfg) {
        if (!cfg.on("companionChatty")) return;
        long now = System.currentTimeMillis();
        if (nextChatty == 0) { nextChatty = now + 120000; return; }
        if (now < nextChatty) return;
        nextChatty = now + 180000 + RND.nextInt(300000);
        if (mc.currentScreen != null || mc.player == null || dangerName != null || CullBudget.fast()) return;
        String msg = proactive(mc);
        String[] parts = msg.split("\n");
        for (int i = 0; i < parts.length; i++) addChat(i == 0 ? "AI: " + parts[i] : "    " + parts[i]);
        say(msg);
    }

    private static String proactive(MinecraftClient mc) {
        String core;
        switch (RND.nextInt(6)) {
            case 0 -> core = pick(BUILD_TIPS);
            case 1 -> core = pick(DECOR_TIPS);
            case 2 -> core = pick(CHALLENGES);
            case 3 -> core = pick(FACTS);
            case 4 -> core = biomeTip(mc);
            default -> core = pick(CHECKINS);
        }
        return core + "\n" + situationJoke();
    }

    /** Benda terdekat di sekitar pemain (mob, hewan, atau entity lain). Dipakai buat jawaban "gua gatau, tapi ... di sebelah lu". */
    private static String nearbyThing(MinecraftClient mc) {
        if (mc.player == null || mc.world == null) return "angin";
        double px = mc.player.getX(), py = mc.player.getY(), pz = mc.player.getZ();
        String best = null;
        double bd = 144; // 12 blok
        for (Entity e : mc.world.getEntities()) {
            if (e == mc.player) continue;
            double d = e.squaredDistanceTo(px, py, pz);
            if (d < bd) { bd = d; best = e.getName().getString(); }
        }
        return best != null ? best : pick("angin", "tanah", "batu");
    }

    /** Joke yang nyambung sama kondisi game sekarang: ketinggian, item di tangan, mob di sebelah, HP, biome. */
    private static String situationJoke() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.world == null) return pickJoke();
        List<String> opts = new ArrayList<>();
        String thing = nearbyThing(mc);
        ItemStack hand = mc.player.getMainHandStack();
        if (mc.player.getY() < 50) opts.add("Di bawah tanah gini, jangan teriak ya. Nanti semua mob denger, terus mereka dateng bawa temennya.");
        if (!hand.isEmpty()) opts.add(hand.getName().getString() + " di tangan lu. Semoga bukan cuma buat pajangan.");
        opts.add("Waduh, " + thing + " di sebelah lu kayaknya lagi nungguin lu ngomong duluan.");
        if (mc.player.getHealth() >= mc.player.getMaxHealth()) opts.add("HP lu penuh. Yang rusak cuma rencana lu, kan?");
        String path = mc.world.getBiome(mc.player.getBlockPos()).getKey().map(k -> k.getValue().getPath()).orElse("");
        if (path.equals("plains")) opts.add("Plains setenang ini biasanya diikutin sesuatu. Hati-hati.");
        if (path.equals("deep_dark")) opts.add("Deep Dark? Lu nyari masalah ya. Jangan bilang gua nggak ngingetin.");
        String j = opts.get(RND.nextInt(opts.size()));
        if (j.equals(lastJoke) && opts.size() > 1) j = opts.get(RND.nextInt(opts.size()));
        lastJoke = j;
        return j;
    }

    private Companion() {}
}
