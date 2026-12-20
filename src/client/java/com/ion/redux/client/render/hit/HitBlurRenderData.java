package com.ion.redux.client.render.hit;

import org.jspecify.annotations.Nullable;

public record HitBlurRenderData(Wave wave0, @Nullable Wave wave1) {
    public record Wave(
            float localX,
            float localY,
            float localZ,
            float radius,
            float softness,
            float alpha,
            float waveWidth,
            float seed,
            float aspectX,
            float aspectY,
            float rotRad
    ) {
    }
}
