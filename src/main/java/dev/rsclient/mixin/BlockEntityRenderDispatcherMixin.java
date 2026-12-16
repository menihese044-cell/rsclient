package dev.rsclient.mixin;

import dev.rsclient.BlockEntityCulling;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.render.block.entity.BlockEntityRenderDispatcher;
import net.minecraft.client.render.block.entity.BlockEntityRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Renderer = null berarti block entity itu dilewati (vanilla sudah menangani null). require = 0 -> aman kalau beda versi. */
@Mixin(BlockEntityRenderDispatcher.class)
public class BlockEntityRenderDispatcherMixin {
    @Inject(
            method = "get(Lnet/minecraft/block/entity/BlockEntity;)Lnet/minecraft/client/render/block/entity/BlockEntityRenderer;",
            at = @At("HEAD"),
            cancellable = true,
            require = 0)
    private void rsclient$cull(BlockEntity be, CallbackInfoReturnable<BlockEntityRenderer<?>> cir) {
        if (BlockEntityCulling.cull(be)) cir.setReturnValue(null);
    }
}
