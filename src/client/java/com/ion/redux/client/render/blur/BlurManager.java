package com.ion.redux.client.render.blur;

import com.ion.redux.client.mixin.render.RenderTargetAccessor;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;
import net.minecraft.client.Minecraft;

public final class BlurManager {
    private static final BlurTargets TARGETS = new BlurTargets();
    private static final Set<BlurKey> REQUESTED = new LinkedHashSet<>();
    private static boolean liveBlurRequested;
    private static boolean sceneRequested;

    private BlurManager() {
    }

    public static void request(BlurKey key) {
        REQUESTED.add(key);
    }

    public static void requestLiveBlur() {
        liveBlurRequested = true;
    }

    public static boolean hasLiveBlurRequest() {
        return liveBlurRequested;
    }

    public static void clearLiveBlurRequest() {
        liveBlurRequested = false;
    }

    public static GpuTextureView sceneView() {
        sceneRequested = true;
        TARGETS.ensure(mainTarget());
        return TARGETS.scene().getColorTextureView();
    }

    public static GpuTextureView outputView(BlurKey key) {
        TARGETS.ensure(mainTarget());
        return TARGETS.output(key).getColorTextureView();
    }

    public static GpuTextureView liveSnapshotView() {
        TARGETS.ensure(mainTarget());
        return TARGETS.liveOut().getColorTextureView();
    }

    public static void captureLiveSnapshot(RenderTarget source) {
        GpuTextureView sourceView = rawColorView(source);
        if (sourceView == null) {
            return;
        }
        TARGETS.ensure(source);
        TextureTarget d1 = TARGETS.liveDown(1);
        TextureTarget d2 = TARGETS.liveDown(2);
        TextureTarget d3 = TARGETS.liveDown(3);
        TextureTarget t2 = TARGETS.liveTemp2();
        TextureTarget out = TARGETS.liveOut();
        pass(BlurPipelines.DOWNSAMPLE, sourceView, d1);
        pass(BlurPipelines.DOWNSAMPLE, d1.getColorTextureView(), d2);
        pass(BlurPipelines.DOWNSAMPLE, d2.getColorTextureView(), d3);
        pass(BlurPipelines.UPSAMPLE, d3.getColorTextureView(), t2);
        pass(BlurPipelines.UPSAMPLE, t2.getColorTextureView(), out);
    }

    public static void process() {
        if (REQUESTED.isEmpty() && !sceneRequested) {
            return;
        }
        RenderTarget main = mainTarget();
        // Bypass RenderTarget.getColorTextureView() so mods redirecting it during cached HUD passes
        // (e.g. ZakoOpt HudCache) cannot feed an empty transparent-black HUD target into screen blur.
        GpuTextureView source = rawColorView(main);
        if (source == null) {
            REQUESTED.clear();
            sceneRequested = false;
            return;
        }
        TARGETS.ensure(main);
        int depth = 0;
        for (BlurKey key : REQUESTED) {
            depth = Math.max(depth, key.type().downDepth(key.strength()));
        }
        if (sceneRequested) {
            pass(BlurPipelines.SCENE_COPY, source, TARGETS.scene());
            sceneRequested = false;
        }
        for (int level = 1; level <= depth; level++) {
            TextureTarget target = TARGETS.down(level);
            pass(BlurPipelines.DOWNSAMPLE, source, target);
            source = target.getColorTextureView();
        }
        for (BlurKey key : REQUESTED) {
            if (key.type() == BlurType.KAWASE || (key.strength() & 1) != 0) {
                process(key);
            }
        }
        for (BlurKey key : REQUESTED) {
            if (key.type() != BlurType.KAWASE && (key.strength() & 1) == 0) {
                process(key);
            }
        }
        REQUESTED.clear();
    }

    public static void close() {
        REQUESTED.clear();
        liveBlurRequested = false;
        sceneRequested = false;
        TARGETS.close();
    }

    private static void process(BlurKey key) {
        switch (key.type()) {
            case KAWASE -> kawase(key);
            case GAUSSIAN -> separable(key, BlurPipelines.GAUSSIAN_HORIZONTAL, BlurPipelines.GAUSSIAN_VERTICAL);
            case BOX -> separable(key, BlurPipelines.BOX_HORIZONTAL, BlurPipelines.BOX_VERTICAL);
        }
    }

    private static void kawase(BlurKey key) {
        GpuTextureView source = TARGETS.down(key.strength()).getColorTextureView();
        for (int level = key.strength() - 1; level >= 1; level--) {
            TextureTarget target = level == 1 ? TARGETS.output(key) : TARGETS.temp(level);
            pass(BlurPipelines.UPSAMPLE, source, target);
            source = target.getColorTextureView();
        }
    }

    private static void separable(BlurKey key, RenderPipeline horizontal, RenderPipeline vertical) {
        int level = key.type().outputLevel(key.strength());
        int repeats = key.strength() % 2 == 0 ? 2 : 1;
        TextureTarget temp = TARGETS.temp(level);
        TextureTarget output = TARGETS.output(key);
        GpuTextureView source = TARGETS.down(level).getColorTextureView();
        if (repeats == 2) {
            BlurKey single = new BlurKey(key.type(), key.strength() - 1);
            if (REQUESTED.contains(single)) {
                // Both strengths use the same downsample level and first blur iteration.
                source = TARGETS.output(single).getColorTextureView();
                repeats = 1;
            }
        }
        for (int i = 0; i < repeats; i++) {
            pass(horizontal, source, temp);
            pass(vertical, temp.getColorTextureView(), output);
            source = output.getColorTextureView();
        }
    }

    private static void pass(RenderPipeline pipeline, GpuTextureView source, TextureTarget target) {
        GpuSampler sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
        try (RenderPass renderPass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Blur " + pipeline.getLocation().getPath(), target.getColorTextureView(), Optional.empty())) {
            renderPass.setPipeline(RenderSystem.getCompiledPipeline(pipeline));
            RenderSystem.bindDefaultUniforms(renderPass);
            renderPass.setUniform("InSampler", source, sampler);
            renderPass.draw(3, 1, 0, 0);
        }
    }

    private static GpuTextureView rawColorView(RenderTarget target) {
        if (target instanceof RenderTargetAccessor accessor) {
            GpuTextureView raw = accessor.redux$rawColorTextureView();
            if (raw != null) {
                return raw;
            }
        }
        return target.getColorTextureView();
    }

    private static RenderTarget mainTarget() {
        return Minecraft.getInstance().gameRenderer.mainRenderTarget();
    }
}
