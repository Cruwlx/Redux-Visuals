package com.ion.redux.client.core.event.impl;

import com.ion.redux.client.core.event.Event;
import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.phys.Vec3;

public final class EventRender3D extends Event {
    private final LevelRenderContext context;
    private final PoseStack poseStack;
    private final SubmitNodeCollector collector;
    private final CameraRenderState camera;

    public EventRender3D(LevelRenderContext context) {
        this.context = context;
        this.poseStack = context.poseStack();
        this.collector = context.submitNodeCollector();
        this.camera = context.levelState().cameraRenderState;
    }

    public LevelRenderContext context() {
        return context;
    }

    public PoseStack poseStack() {
        return poseStack;
    }

    public SubmitNodeCollector collector() {
        return collector;
    }

    public CameraRenderState camera() {
        return camera;
    }

    public Vec3 cameraPos() {
        return camera.pos;
    }

    public float partialTicks() {
        return camera.cameraEntityPartialTicks;
    }
}
