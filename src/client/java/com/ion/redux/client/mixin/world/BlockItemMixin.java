package com.ion.redux.client.mixin.world;

import com.ion.redux.client.modules.visuals.PlacementFX;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockItem.class)
public abstract class BlockItemMixin {
    @Inject(method = "placeBlock", at = @At("RETURN"))
    private void redux$onBlockPlaced(
            BlockPlaceContext context,
            BlockState state,
            CallbackInfoReturnable<Boolean> cir
    ) {
        if (!cir.getReturnValueZ()) {
            return;
        }
        Level level = context.getLevel();
        if (!level.isClientSide()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || context.getPlayer() != mc.player) {
            return;
        }
        BlockPos pos = context.getClickedPos().immutable();
        BlockState placed = level.getBlockState(pos);
        PlacementFX.onBlockPlaced(pos, placed, context.getClickedFace());
    }
}
