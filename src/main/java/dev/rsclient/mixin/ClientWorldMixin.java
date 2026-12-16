package dev.rsclient.mixin;

import dev.rsclient.EntityCulling;
import net.minecraft.client.world.ClientWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** No Stars: kecerahan bintang dipaksa 0. require = 0 -> kalau method-nya beda di versi ini, fitur mati tanpa crash. */
@Mixin(ClientWorld.class)
public class ClientWorldMixin {
    @Inject(method = "getStarBrightness(F)F", at = @At("HEAD"), cancellable = true, require = 0)
    private void rsclient$noStars(float tickProgress, CallbackInfoReturnable<Float> cir) {
        if (EntityCulling.noStars) cir.setReturnValue(0.0f);
    }
}
