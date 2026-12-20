package com.ion.redux.client.mixin.render;

import com.ion.redux.client.render.hit.HitBlurRenderData;
import com.ion.redux.client.render.hit.HitBlurStateAccessor;
import com.ion.redux.client.render.hit.HitRenderStateAccessor;
import com.ion.redux.client.render.killeffect.BlackHoleSuctionAccessor;
import com.ion.redux.client.render.killeffect.BlackHoleSuctionData;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(LivingEntityRenderState.class)
public abstract class LivingEntityRenderStateMixin implements HitRenderStateAccessor, HitBlurStateAccessor, BlackHoleSuctionAccessor {
    @Unique
    private float redux$hitProgress;

    @Unique
    private @Nullable HitBlurRenderData redux$hitBlurData;

    @Unique
    private boolean redux$targetNeon;

    @Unique
    private @Nullable BlackHoleSuctionData redux$blackHoleSuction;

    @Override
    public float redux$hitProgress() {
        return redux$hitProgress;
    }

    @Override
    public void redux$setHitProgress(float progress) {
        this.redux$hitProgress = progress;
    }

    @Override
    public @Nullable HitBlurRenderData redux$hitBlurData() {
        return redux$hitBlurData;
    }

    @Override
    public void redux$setHitBlurData(@Nullable HitBlurRenderData data) {
        this.redux$hitBlurData = data;
    }

    @Override
    public boolean redux$isTargetNeon() {
        return redux$targetNeon;
    }

    @Override
    public void redux$setTargetNeon(boolean active) {
        this.redux$targetNeon = active;
    }

    @Override
    public @Nullable BlackHoleSuctionData redux$blackHoleSuction() {
        return redux$blackHoleSuction;
    }

    @Override
    public void redux$setBlackHoleSuction(@Nullable BlackHoleSuctionData data) {
        this.redux$blackHoleSuction = data;
    }
}
