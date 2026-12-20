package com.ion.redux.client.render.killeffect;

public record BlackHoleSuctionData(
        int entityId,
        float progress,
        float offsetX,
        float offsetY,
        float offsetZ,
        float centerHeight,
        float dirX,
        float dirY,
        float dirZ,
        float spinAngle,
        float tiltAngle,
        float stretch,
        float squash,
        float overallScale
) {
    public boolean isSwallowed() {
        return progress >= 0.992F || overallScale <= 0.015F;
    }
}
