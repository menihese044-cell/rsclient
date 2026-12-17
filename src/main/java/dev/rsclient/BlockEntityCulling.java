package dev.rsclient;

import net.minecraft.block.entity.BannerBlockEntity;
import net.minecraft.block.entity.BedBlockEntity;
import net.minecraft.block.entity.BellBlockEntity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.block.entity.EnchantingTableBlockEntity;
import net.minecraft.block.entity.EnderChestBlockEntity;
import net.minecraft.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.block.entity.SignBlockEntity;
import net.minecraft.block.entity.SkullBlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;

import java.util.HashMap;

/**
 * Block Entity Culling: chest, ender chest, sign, banner, bed, shulker, kepala, bell, enchanting table
 * yang terlalu jauh ATAU kehalang tembok nggak digambar (cuma visual; fungsinya tetap normal).
 * Cocok buat storage room penuh chest. Block lain (beacon, portal, spawner, dll) nggak disentuh.
 */
public final class BlockEntityCulling {
    private static boolean on, occ;
    private static double distSq = 2304, occMinSq = 196;
    private static int now;
    private static final HashMap<Long, int[]> CACHE = new HashMap<>(); // pos -> {tickCek, streakTerhalang}

    public static void tick() {
        now++;
        if (now % 400 == 0 && CACHE.size() > 4000) CACHE.clear();
    }

    public static void refresh() {
        RsConfig c = RsConfig.get();
        int lv = Adaptive.level;
        on = c.on("beCull");
        occ = c.on("beOcc");
        double d = c.val("beDist");
        if (lv > 0) d = Math.min(d, lv == 1 ? 40 : (lv == 2 ? 28 : 20));
        distSq = d * d;
        d = c.val("occDist");
        if (lv >= 2) d = Math.min(d, 10);
        occMinSq = d * d;
    }

    private static boolean target(BlockEntity be) {
        return be instanceof ChestBlockEntity || be instanceof EnderChestBlockEntity
                || be instanceof SignBlockEntity || be instanceof BannerBlockEntity
                || be instanceof BedBlockEntity || be instanceof ShulkerBoxBlockEntity
                || be instanceof SkullBlockEntity || be instanceof BellBlockEntity
                || be instanceof EnchantingTableBlockEntity;
    }

    /** true = jangan digambar. Dipanggil dari mixin tiap block entity mau dirender. */
    public static boolean cull(BlockEntity be) {
        if (!on || !target(be)) return false;
        MinecraftClient mc = MinecraftClient.getInstance();
        Entity cam = mc.getCameraEntity();
        ClientWorld w = mc.world;
        if (cam == null || w == null) return false;
        BlockPos p = be.getPos();
        double cx = cam.getX(), cy = cam.getEyeY(), cz = cam.getZ();
        double dx = p.getX() + 0.5 - cx, dy = p.getY() + 0.5 - cy, dz = p.getZ() + 0.5 - cz;
        double dsq = dx * dx + dy * dy + dz * dz;
        if (dsq > distSq) return true;
        if (!occ || dsq < occMinSq || CullBudget.fast()) return false;

        long key = p.asLong();
        int[] st = CACHE.get(key);
        if (st == null) { st = new int[]{-100, 0}; CACHE.put(key, st); }
        if (now - st[0] >= 3) {
            if (!CullBudget.take(6)) return now - st[0] <= 9 && st[1] >= 2;
            st[0] = now;
            double x = p.getX(), y = p.getY(), z = p.getZ();
            boolean b = EntityCulling.blocked(w, cx, cy, cz, x + 0.5, y + 0.5, z + 0.5)
                    && EntityCulling.blocked(w, cx, cy, cz, x + 0.5, y + 0.95, z + 0.5)
                    && EntityCulling.blocked(w, cx, cy, cz, x + 0.1, y + 0.5, z + 0.5)
                    && EntityCulling.blocked(w, cx, cy, cz, x + 0.9, y + 0.5, z + 0.5)
                    && EntityCulling.blocked(w, cx, cy, cz, x + 0.5, y + 0.5, z + 0.1)
                    && EntityCulling.blocked(w, cx, cy, cz, x + 0.5, y + 0.5, z + 0.9);
            st[1] = b ? Math.min(st[1] + 1, 5) : 0;
        }
        return st[1] >= 2;
    }

    private BlockEntityCulling() {}
}
