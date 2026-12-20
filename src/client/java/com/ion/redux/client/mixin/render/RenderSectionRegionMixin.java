package com.ion.redux.client.mixin.render;

import com.ion.redux.client.modules.visuals.PlacementFX;
import net.minecraft.client.renderer.chunk.RenderSectionRegion;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(RenderSectionRegion.class)
public abstract class RenderSectionRegionMixin {
    @Inject(method = "getBlockState", at = @At("HEAD"), cancellable = true)
    private void redux$hideAnimatingBlock(BlockPos pos, CallbackInfoReturnable<BlockState> cir) {
        if (PlacementFX.shouldHideBlock(pos.asLong())) {
            cir.setReturnValue(Blocks.AIR.defaultBlockState());
        }
    }
}
