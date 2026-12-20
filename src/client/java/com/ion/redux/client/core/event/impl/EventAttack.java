package com.ion.redux.client.core.event.impl;

import com.ion.redux.client.core.event.Event;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

public final class EventAttack extends Event {
    private final Entity target;
    private final Vec3 hitPos;

    public EventAttack(Entity target, Vec3 hitPos) {
        this.target = target;
        this.hitPos = hitPos;
    }

    public Entity target() {
        return target;
    }

    public Vec3 hitPos() {
        return hitPos;
    }
}
