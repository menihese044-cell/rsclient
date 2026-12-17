package dev.rsclient;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ExperienceOrbEntity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.decoration.ItemFrameEntity;
import net.minecraft.entity.decoration.painting.PaintingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;

import java.util.HashMap;

/**
 * Smart Entity Detection (cuma visual, entity tetap ada & tetap di-tick):
 *  - Drop/Decor Culling: item, XP, item frame, armor stand, lukisan yang jauh nggak digambar.
 *  - Occlusion Culling: entity yang KEHALANG TEMBOK (semua jalur pandang tertutup blok opaque).
 *  - Entity Limiter: kalau satu jenis mob jumlahnya kebanyakan di sekitar, yang JAUH cuma sebagian digambar
 *    (pilihan deterministik berdasar id, jadi nggak kedip). Yang dekat selalu digambar.
 * Pemain nggak pernah disentuh (kecuali opsi occlusion-pemain dinyalakan).
 */
public final class EntityCulling {
    private static boolean dropOn, decorOn, occOn, occPlayers, limiterOn;
    private static double dropSq = 1024, decorSq = 2304, occMinSq = 196, safeSq = 144, itemSafeSq = 64;
    public static volatile boolean noStars;

    private static int now;
    private static final HashMap<Integer, int[]> OCC = new HashMap<>(); // id -> {tickCekTerakhir, streakTerhalang}
    private static final BlockPos.Mutable MP = new BlockPos.Mutable();
    private static HashMap<EntityType<?>, Integer> kMap = new HashMap<>();

    /** Dipanggil tiap tick. */
    public static void tick() {
        now++;
        if (now % 400 == 0 && OCC.size() > 1500) OCC.clear();
    }

    /** Dipanggil dari tick tiap ~10 tick. Level Adaptive Performance ikut memperketat angkanya. */
    public static void refresh() {
        RsConfig c = RsConfig.get();
        int lv = Adaptive.level;
        dropOn = c.on("dropCull");
        decorOn = c.on("decorCull");
        occOn = c.on("occCull");
        occPlayers = c.on("occPlayers");
        limiterOn = c.on("entLimiter");
        noStars = c.on("noStars");

        double d = c.val("dropDist");
        if (lv > 0) d = Math.min(d, lv == 1 ? 24 : (lv == 2 ? 16 : 12));
        dropSq = d * d;
        d = c.val("decorDist");
        if (lv > 0) d = Math.min(d, lv == 1 ? 36 : (lv == 2 ? 28 : 20));
        decorSq = d * d;
        d = c.val("occDist");
        if (lv >= 2) d = Math.min(d, 10);
        occMinSq = d * d;
        double safe = c.val("limitSafe");
        safeSq = safe * safe;
        itemSafeSq = Math.min(safe, 8) * Math.min(safe, 8);

        if (limiterOn) {
            double scale = lv == 0 ? 1.0 : (lv == 1 ? 0.75 : (lv == 2 ? 0.5 : 0.3));
            scan(Math.max(8, (int) (c.val("entLimit") * scale)));
        } else if (!kMap.isEmpty()) {
            kMap = new HashMap<>();
        }
    }

    /** Hitung jumlah tiap jenis entity di radius 64 blok; kalau lewat batas, tentukan "1 dari k" yang digambar. */
    private static void scan(int lim) {
        MinecraftClient mc = MinecraftClient.getInstance();
        ClientWorld w = mc.world;
        Entity cam = mc.getCameraEntity();
        if (w == null || cam == null) { kMap = new HashMap<>(); return; }
        HashMap<EntityType<?>, int[]> cnt = new HashMap<>();
        double cx = cam.getX(), cy = cam.getY(), cz = cam.getZ();
        for (Entity e : w.getEntities()) {
            if (e instanceof PlayerEntity) continue;
            if (e.squaredDistanceTo(cx, cy, cz) > 4096) continue;
            cnt.computeIfAbsent(e.getType(), k -> new int[1])[0]++;
        }
        HashMap<EntityType<?>, Integer> km = new HashMap<>();
        for (var en : cnt.entrySet()) {
            int n = en.getValue()[0];
            if (n > lim) km.put(en.getKey(), (n + lim - 1) / lim);
        }
        kMap = km;
    }

    /** true = jangan digambar frame ini. x,y,z = posisi kamera. */
    public static boolean cull(Entity e, double x, double y, double z) {
        if (!dropOn && !decorOn && !occOn && !limiterOn) return false;
        double dsq = e.squaredDistanceTo(x, y, z);
        if (dropOn && (e instanceof ItemEntity || e instanceof ExperienceOrbEntity) && dsq > dropSq) return true;
        if (decorOn && (e instanceof ItemFrameEntity || e instanceof ArmorStandEntity || e instanceof PaintingEntity)
                && dsq > decorSq) return true;
        if (limiterOn && !(e instanceof PlayerEntity) && !e.isGlowing()
                && dsq > (e instanceof ItemEntity ? itemSafeSq : safeSq)) {
            Integer k = kMap.get(e.getType());
            if (k != null && Math.floorMod(e.getId(), k) != 0) return true;
        }
        return occOn && occluded(e, x, y, z, dsq);
    }

    private static boolean occluded(Entity e, double cx, double cy, double cz, double dsq) {
        if (dsq < occMinSq || CullBudget.fast()) return false;                              // dekat: selalu digambar
        if (e instanceof PlayerEntity && !occPlayers) return false;    // pemain: selalu digambar (aman buat PvP)
        if (e.isGlowing() || e.getWidth() > 3.0f || e.getHeight() > 4.0f) return false; // glowing / bos besar
        int[] st = OCC.get(e.getId());
        if (st == null) { st = new int[]{-100, 0}; OCC.put(e.getId(), st); }
        if (now - st[0] >= 2) {
            if (!CullBudget.take(7)) return now - st[0] <= 6 && st[1] >= 2; // anggaran habis: pakai hasil lama yang masih baru
            st[0] = now;
            ClientWorld w = MinecraftClient.getInstance().world;
            if (w == null) return false;
            double x = e.getX(), y = e.getY(), z = e.getZ();
            double h = e.getHeight(), hw = e.getWidth() * 0.5;
            // SEMUA titik sampel harus terhalang (konservatif -> nggak ada pop-in di pojok tembok)
            boolean blocked =
                    blocked(w, cx, cy, cz, x, y + h * 0.5, z)
                    && blocked(w, cx, cy, cz, x, y + h * 0.9, z)
                    && blocked(w, cx, cy, cz, x, y + 0.1, z)
                    && blocked(w, cx, cy, cz, x + hw, y + h * 0.5, z)
                    && blocked(w, cx, cy, cz, x - hw, y + h * 0.5, z)
                    && blocked(w, cx, cy, cz, x, y + h * 0.5, z + hw)
                    && blocked(w, cx, cy, cz, x, y + h * 0.5, z - hw);
            st[1] = blocked ? Math.min(st[1] + 1, 5) : 0;
        }
        return st[1] >= 2; // harus terhalang 2 cek berturut-turut
    }

    /** Penelusuran voxel (DDA) dari kamera ke target; true kalau ada blok opaque di antaranya. */
    static boolean blocked(ClientWorld w, double ax, double ay, double az, double bx, double by, double bz) {
        double dx = bx - ax, dy = by - ay, dz = bz - az;
        int x = (int) Math.floor(ax), y = (int) Math.floor(ay), z = (int) Math.floor(az);
        int ex = (int) Math.floor(bx), ey = (int) Math.floor(by), ez = (int) Math.floor(bz);
        int sx = dx > 0 ? 1 : -1, sy = dy > 0 ? 1 : -1, sz = dz > 0 ? 1 : -1;
        double tdx = dx != 0 ? Math.abs(1.0 / dx) : 1e30, tdy = dy != 0 ? Math.abs(1.0 / dy) : 1e30,
                tdz = dz != 0 ? Math.abs(1.0 / dz) : 1e30;
        double tmx = dx != 0 ? (dx > 0 ? x + 1 - ax : ax - x) * tdx : 1e30;
        double tmy = dy != 0 ? (dy > 0 ? y + 1 - ay : ay - y) * tdy : 1e30;
        double tmz = dz != 0 ? (dz > 0 ? z + 1 - az : az - z) * tdz : 1e30;
        int guard = 0;
        while ((x != ex || y != ey || z != ez) && guard++ < 64) {
            if (tmx < tmy) {
                if (tmx < tmz) { x += sx; tmx += tdx; } else { z += sz; tmz += tdz; }
            } else {
                if (tmy < tmz) { y += sy; tmy += tdy; } else { z += sz; tmz += tdz; }
            }
            if (x == ex && y == ey && z == ez) break; // voxel tujuan nggak dihitung
            MP.set(x, y, z);
            if (w.getBlockState(MP).isOpaque()) return true;
        }
        return false;
    }

    private EntityCulling() {}
}
