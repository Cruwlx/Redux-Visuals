package com.ion.redux.client.render.blur;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

public final class SharedPostTargets {
    private static final Supplier<String> PASS_LABEL = () -> "Redux PostPass";

    public static final RenderPipeline BLOOM_SEED_PIPELINE = buildFullscreen(
            "shared_bloom_seed",
            Identifier.fromNamespaceAndPath("redux", "core/hand_chams_bloom_seed")
    );

    private static int baseWidth;
    private static int baseHeight;

    private static @Nullable TextureTarget down1;
    private static @Nullable TextureTarget down2;
    private static @Nullable TextureTarget down3;
    private static @Nullable TextureTarget down4;
    private static @Nullable TextureTarget temp3;
    private static @Nullable TextureTarget temp2;
    private static @Nullable TextureTarget temp1;
    private static @Nullable TextureTarget kawaseOut;
    private static @Nullable TextureTarget gaussOut;

    private static @Nullable TextureTarget bloomSeed;
    private static @Nullable TextureTarget bloomDown2;
    private static @Nullable TextureTarget bloomDown3;
    private static @Nullable TextureTarget bloomDown4;
    private static @Nullable TextureTarget bloomTemp3;
    private static @Nullable TextureTarget bloomTemp2;
    private static @Nullable TextureTarget bloomTemp1;
    private static @Nullable TextureTarget bloomOut;

    private static int cachedWorldBlurLevel;
    private static boolean cachedWorldBlurGauss;

    private SharedPostTargets() {
    }

    public static void beginFrame() {
        cachedWorldBlurLevel = 0;
        cachedWorldBlurGauss = false;
    }

    public static void invalidateWorldBlur() {
        cachedWorldBlurLevel = 0;
        cachedWorldBlurGauss = false;
    }

    public static @Nullable TextureTarget captureWorldBlur(
            RenderTarget mainTarget,
            boolean fourLevels,
            boolean needGaussian
    ) {
        ensureTargets(mainTarget);
        if (down1 == null || down2 == null || down3 == null || down4 == null
                || temp3 == null || temp2 == null || temp1 == null
                || kawaseOut == null || gaussOut == null) {
            return null;
        }

        int desiredLevel = fourLevels ? 4 : 3;
        GpuSampler linear = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);

        if (cachedWorldBlurLevel < desiredLevel) {
            if (cachedWorldBlurLevel == 0) {
                fullscreenPass(BlurPipelines.DOWNSAMPLE, mainTarget.getColorTextureView(), down1, linear);
                fullscreenPass(BlurPipelines.DOWNSAMPLE, down1.getColorTextureView(), down2, linear);
                fullscreenPass(BlurPipelines.DOWNSAMPLE, down2.getColorTextureView(), down3, linear);
            }
            if (fourLevels) {
                fullscreenPass(BlurPipelines.DOWNSAMPLE, down3.getColorTextureView(), down4, linear);
                fullscreenPass(BlurPipelines.UPSAMPLE, down4.getColorTextureView(), temp3, linear);
                fullscreenPass(BlurPipelines.UPSAMPLE, temp3.getColorTextureView(), temp2, linear);
            } else {
                fullscreenPass(BlurPipelines.UPSAMPLE, down3.getColorTextureView(), temp2, linear);
            }
            fullscreenPass(BlurPipelines.UPSAMPLE, temp2.getColorTextureView(), kawaseOut, linear);
            cachedWorldBlurLevel = desiredLevel;
            cachedWorldBlurGauss = false;
        }

        if (needGaussian) {
            if (!cachedWorldBlurGauss) {
                fullscreenPass(BlurPipelines.GAUSSIAN_HORIZONTAL, kawaseOut.getColorTextureView(), temp1, linear);
                fullscreenPass(BlurPipelines.GAUSSIAN_VERTICAL, temp1.getColorTextureView(), gaussOut, linear);
                cachedWorldBlurGauss = true;
            }
            return gaussOut;
        }
        return kawaseOut;
    }

    public static @Nullable TextureTarget captureLiquidGlassBlur(
            RenderTarget mainTarget,
            int levels
    ) {
        ensureTargets(mainTarget);
        if (down1 == null || down2 == null || down3 == null || temp2 == null || kawaseOut == null) {
            return null;
        }
        GpuSampler linear = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
        cachedWorldBlurLevel = 0;
        cachedWorldBlurGauss = false;

        fullscreenPass(BlurPipelines.DOWNSAMPLE, mainTarget.getColorTextureView(), down1, linear);
        if (levels <= 1) {
            return down1;
        }
        fullscreenPass(BlurPipelines.DOWNSAMPLE, down1.getColorTextureView(), down2, linear);
        if (levels == 2) {
            fullscreenPass(BlurPipelines.UPSAMPLE, down2.getColorTextureView(), kawaseOut, linear);
            return kawaseOut;
        }
        fullscreenPass(BlurPipelines.DOWNSAMPLE, down2.getColorTextureView(), down3, linear);
        fullscreenPass(BlurPipelines.UPSAMPLE, down3.getColorTextureView(), temp2, linear);
        fullscreenPass(BlurPipelines.UPSAMPLE, temp2.getColorTextureView(), kawaseOut, linear);
        return kawaseOut;
    }

    public static @Nullable TextureTarget captureSilhouetteBloom(
            RenderTarget mainTarget,
            TextureTarget maskTarget,
            float bloomStrength
    ) {
        ensureTargets(mainTarget);
        if (bloomSeed == null || bloomDown2 == null || bloomDown3 == null || bloomDown4 == null
                || bloomTemp3 == null || bloomTemp2 == null || bloomTemp1 == null || bloomOut == null) {
            return null;
        }
        GpuSampler linear = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
        fullscreenPass(BLOOM_SEED_PIPELINE, maskTarget.getColorTextureView(), bloomSeed, linear);
        fullscreenPass(BlurPipelines.DOWNSAMPLE, bloomSeed.getColorTextureView(), bloomDown2, linear);
        fullscreenPass(BlurPipelines.DOWNSAMPLE, bloomDown2.getColorTextureView(), bloomDown3, linear);
        fullscreenPass(BlurPipelines.DOWNSAMPLE, bloomDown3.getColorTextureView(), bloomDown4, linear);
        fullscreenPass(BlurPipelines.UPSAMPLE, bloomDown4.getColorTextureView(), bloomTemp3, linear);
        fullscreenPass(BlurPipelines.UPSAMPLE, bloomTemp3.getColorTextureView(), bloomTemp2, linear);
        fullscreenPass(BlurPipelines.UPSAMPLE, bloomTemp2.getColorTextureView(), bloomOut, linear);
        fullscreenPass(BlurPipelines.GAUSSIAN_HORIZONTAL, bloomOut.getColorTextureView(), bloomTemp1, linear);
        fullscreenPass(BlurPipelines.GAUSSIAN_VERTICAL, bloomTemp1.getColorTextureView(), bloomOut, linear);
        if (bloomStrength > 0.75F) {
            fullscreenPass(BlurPipelines.GAUSSIAN_HORIZONTAL, bloomOut.getColorTextureView(), bloomTemp1, linear);
            fullscreenPass(BlurPipelines.GAUSSIAN_VERTICAL, bloomTemp1.getColorTextureView(), bloomOut, linear);
        }
        return bloomOut;
    }

    private static void fullscreenPass(
            RenderPipeline pipeline,
            GpuTextureView source,
            TextureTarget target,
            GpuSampler sampler
    ) {
        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                PASS_LABEL,
                target.getColorTextureView(),
                Optional.empty()
        )) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(pipeline));
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("InSampler", source, sampler);
            pass.draw(3, 1, 0, 0);
        }
    }

    private static RenderPipeline buildFullscreen(String name, Identifier fragId) {
        RenderPipeline.Builder builder = RenderPipeline.builder()
                .withLocation(Identifier.fromNamespaceAndPath("redux", "pipeline/" + name))
                .withVertexShader(Identifier.withDefaultNamespace("core/screenquad"))
                .withFragmentShader(fragId)
                .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
                .withColorTargetState(ColorTargetState.DEFAULT);
        RenderPipelines.TRACY_BLIT.getBindGroupLayouts().forEach(builder::withBindGroupLayout);
        return RenderPipelines.register(builder.build());
    }

    private static void ensureTargets(RenderTarget mainTarget) {
        if (mainTarget.width == baseWidth && mainTarget.height == baseHeight && kawaseOut != null) {
            return;
        }
        close();
        baseWidth = mainTarget.width;
        baseHeight = mainTarget.height;
        down1 = createDownTarget("redux_post_d1", 1);
        down2 = createDownTarget("redux_post_d2", 2);
        down3 = createDownTarget("redux_post_d3", 3);
        down4 = createDownTarget("redux_post_d4", 4);
        temp3 = createDownTarget("redux_post_t3", 3);
        temp2 = createDownTarget("redux_post_t2", 2);
        temp1 = createDownTarget("redux_post_t1", 1);
        kawaseOut = createDownTarget("redux_post_kawase", 1);
        gaussOut = createDownTarget("redux_post_gauss", 1);

        bloomSeed = createDownTarget("redux_post_bseed", 1);
        bloomDown2 = createDownTarget("redux_post_bd2", 2);
        bloomDown3 = createDownTarget("redux_post_bd3", 3);
        bloomDown4 = createDownTarget("redux_post_bd4", 4);
        bloomTemp3 = createDownTarget("redux_post_bt3", 3);
        bloomTemp2 = createDownTarget("redux_post_bt2", 2);
        bloomTemp1 = createDownTarget("redux_post_bt1", 1);
        bloomOut = createDownTarget("redux_post_bloom", 1);
    }

    private static TextureTarget createDownTarget(String name, int level) {
        int w = baseWidth;
        int h = baseHeight;
        for (int i = 0; i < level; i++) {
            w = Math.max(1, (w + 1) >> 1);
            h = Math.max(1, (h + 1) >> 1);
        }
        return new TextureTarget(name, w, h, GpuFormat.RGBA8_UNORM, null);
    }

    private static @Nullable TextureTarget closeTarget(@Nullable TextureTarget target) {
        if (target != null) {
            target.destroyBuffers();
        }
        return null;
    }

    public static void close() {
        cachedWorldBlurLevel = 0;
        cachedWorldBlurGauss = false;
        down1 = closeTarget(down1);
        down2 = closeTarget(down2);
        down3 = closeTarget(down3);
        down4 = closeTarget(down4);
        temp3 = closeTarget(temp3);
        temp2 = closeTarget(temp2);
        temp1 = closeTarget(temp1);
        kawaseOut = closeTarget(kawaseOut);
        gaussOut = closeTarget(gaussOut);
        bloomSeed = closeTarget(bloomSeed);
        bloomDown2 = closeTarget(bloomDown2);
        bloomDown3 = closeTarget(bloomDown3);
        bloomDown4 = closeTarget(bloomDown4);
        bloomTemp3 = closeTarget(bloomTemp3);
        bloomTemp2 = closeTarget(bloomTemp2);
        bloomTemp1 = closeTarget(bloomTemp1);
        bloomOut = closeTarget(bloomOut);
        baseWidth = 0;
        baseHeight = 0;
    }
}
