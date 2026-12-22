package com.ion.redux.client.gui;

import com.ion.redux.client.clickgui.GuiTheme;
import com.ion.redux.client.gui.account.AccountSwitcherScreen;
import com.ion.redux.client.modules.visuals.Ambience;
import com.ion.redux.client.render.color.Color;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

public final class MenuBackgroundRenderer {
    private static final Identifier MENU_BG_ID = Identifier.fromNamespaceAndPath("redux", "core/menu_bg");

    private static final RenderPipeline PIPELINE = RenderPipelines.register(
            RenderPipeline.builder()
                    .withLocation(Identifier.fromNamespaceAndPath("redux", "pipeline/menu_bg"))
                    .withVertexShader(MENU_BG_ID)
                    .withFragmentShader(MENU_BG_ID)
                    .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                    .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
                    .withColorTargetState(ColorTargetState.DEFAULT)
                    .withCull(false)
                    .build()
    );

    private static final long START_NANOS = System.nanoTime();
    private static final Matrix4f IDENTITY_MV = new Matrix4f();
    private static final Matrix4f EXTRA_DATA = new Matrix4f();
    private static final Vector4f COLOR_MODULATOR = new Vector4f();
    private static final Vector3f MODEL_OFFSET = new Vector3f();

    private static float smoothMouseX;
    private static float smoothMouseY;
    private static float smoothDim;
    private static long lastFrameNanos = System.nanoTime();

    private MenuBackgroundRenderer() {
    }

    public static void init() {
    }

    public static boolean isInGamePause() {
        Minecraft mc = Minecraft.getInstance();
        return mc != null && mc.level != null && mc.gui != null
                && mc.gui.overlay() == null
                && mc.gui.screen() instanceof ReduxPauseScreen;
    }

    public static boolean shouldRender(Minecraft mc) {
        if (mc == null || mc.gui == null) {
            return false;
        }
        Screen screen = mc.gui.screen();
        if (screen == null || mc.gui.overlay() != null) {
            return false;
        }
        if (mc.level != null) {
            return screen instanceof ReduxPauseScreen
                    || screen instanceof ReduxSettingsScreen
                    || screen instanceof ReduxWorldOptionsScreen;
        }
        return true;
    }

    public static void renderBeforeBlur() {
        Minecraft mc = Minecraft.getInstance();
        if (!shouldRender(mc)) {
            return;
        }
        RenderTarget main = mc.gameRenderer.mainRenderTarget();
        if (main == null || main.width <= 0 || main.height <= 0) {
            return;
        }

        long now = System.nanoTime();
        float dt = Math.clamp((now - lastFrameNanos) / 1.0E9F, 0.001F, 0.05F);
        lastFrameNanos = now;

        GuiTheme.update(dt);

        double winW = Math.max(1.0, mc.getWindow().getWidth());
        double winH = Math.max(1.0, mc.getWindow().getHeight());
        float targetMx = (float) Math.clamp(mc.mouseHandler.xpos() / winW - 0.5, -0.5, 0.5);
        float targetMy = (float) Math.clamp(0.5 - mc.mouseHandler.ypos() / winH, -0.5, 0.5);
        float lerpT = 1.0F - (float) Math.exp(-5.0F * dt);
        smoothMouseX += (targetMx - smoothMouseX) * lerpT;
        smoothMouseY += (targetMy - smoothMouseY) * lerpT;

        Screen screen = mc.gui.screen();
        float targetDim = (screen instanceof MainMenuScreen
                || screen instanceof ReduxPauseScreen
                || screen instanceof ReduxSingleplayerScreen
                || screen instanceof ReduxSettingsScreen
                || screen instanceof ReduxWorldOptionsScreen
                || screen instanceof ReduxResourcePacksScreen
                || screen instanceof AccountSwitcherScreen
                || screen instanceof ReduxMultiplayerScreen) ? 0.0F : 0.85F;
        smoothDim += (targetDim - smoothDim) * (1.0F - (float) Math.exp(-7.0F * dt));

        Color accent = Ambience.getSyncColor();
        Color secondary = GuiTheme.secondaryColor();
        float aspect = (float) main.width / (float) Math.max(1, main.height);
        float timeSec = (float) ((now - START_NANOS) / 1.0E9);

        COLOR_MODULATOR.set(
                accent.red() / 255.0F,
                accent.green() / 255.0F,
                accent.blue() / 255.0F,
                smoothDim
        );
        MODEL_OFFSET.set(timeSec, smoothMouseX, smoothMouseY);
        EXTRA_DATA.identity();
        EXTRA_DATA.m00(secondary.red() / 255.0F);
        EXTRA_DATA.m01(secondary.green() / 255.0F);
        EXTRA_DATA.m02(secondary.blue() / 255.0F);
        EXTRA_DATA.m03(aspect);

        GpuBufferSlice dynamicTransforms = RenderSystem.getDynamicUniforms()
                .writeTransform(IDENTITY_MV, COLOR_MODULATOR, MODEL_OFFSET, EXTRA_DATA);

        int scissorW = main.width;
        if (mc.level != null && screen instanceof ReduxPauseScreen pause) {
            scissorW = Math.clamp(Math.round(main.width * pause.panelWidthFraction()), 0, main.width);
            if (scissorW <= 0) {
                return;
            }
        }

        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                () -> "Redux Menu Background",
                main.getColorTextureView(),
                Optional.empty()
        )) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(PIPELINE));
            pass.setUniform("DynamicTransforms", dynamicTransforms);
            if (scissorW < main.width) {
                pass.enableScissor(0, 0, scissorW, main.height);
                pass.draw(3, 1, 0, 0);
                pass.disableScissor();
            } else {
                pass.draw(3, 1, 0, 0);
            }
        }
    }
}
