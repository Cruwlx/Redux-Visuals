package com.ion.redux.client.render.hit;

import org.jspecify.annotations.Nullable;

public interface HitBlurStateAccessor {
    @Nullable HitBlurRenderData redux$hitBlurData();

    void redux$setHitBlurData(@Nullable HitBlurRenderData data);

    boolean redux$isTargetNeon();

    void redux$setTargetNeon(boolean active);
}
