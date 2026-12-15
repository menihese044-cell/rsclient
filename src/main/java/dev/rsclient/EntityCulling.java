package dev.rsclient;

import net.minecraft.entity.Entity;
import net.minecraft.entity.ExperienceOrbEntity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.decoration.ItemFrameEntity;
import net.minecraft.entity.decoration.painting.PaintingEntity;

/**
 * Smart Entity Detection: entity "dekorasi/drop" yang jauh nggak digambar (cuma visual, entity tetap ada).
 * Mob dan pemain TIDAK PERNAH disentuh. Cuma ngecek jarak (murah), tanpa scan dunia.
 */
public final class EntityCulling {
    private static boolean dropOn, decorOn;
    private static double dropSq = 1024, decorSq = 2304;

    /** Dipanggil dari tick tiap ~10 tick. */
    public static void refresh() {
        RsConfig c = RsConfig.get();
        dropOn = c.on("dropCull");
        decorOn = c.on("decorCull");
        double d = c.val("dropDist");
        dropSq = d * d;
        d = c.val("decorDist");
        decorSq = d * d;
    }

    /** true = jangan digambar frame ini. x,y,z = posisi kamera. */
    public static boolean cull(Entity e, double x, double y, double z) {
        if (!dropOn && !decorOn) return false;
        if (dropOn && (e instanceof ItemEntity || e instanceof ExperienceOrbEntity)) {
            return e.squaredDistanceTo(x, y, z) > dropSq;
        }
        if (decorOn && (e instanceof ItemFrameEntity || e instanceof ArmorStandEntity || e instanceof PaintingEntity)) {
            return e.squaredDistanceTo(x, y, z) > decorSq;
        }
        return false;
    }

    private EntityCulling() {}
}
