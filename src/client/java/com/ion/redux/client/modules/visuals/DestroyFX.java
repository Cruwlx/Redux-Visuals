package com.ion.redux.client.modules.visuals;

import com.ion.redux.client.clickgui.GuiTheme;
import com.ion.redux.client.core.event.EventTarget;
import com.ion.redux.client.core.event.impl.EventRender3D;
import com.ion.redux.client.mixin.network.MultiPlayerGameModeAccessor;
import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.settings.BooleanSetting;
import com.ion.redux.client.modules.settings.ColorSetting;
import com.ion.redux.client.modules.settings.GroupSetting;
import com.ion.redux.client.modules.settings.ModeSetting;
import com.ion.redux.client.modules.settings.SliderSetting;
import com.ion.redux.client.render.Render3DUtils;
import com.ion.redux.client.render.box.BoxNeonRenderer;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.color.ColorMath;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.client.renderer.state.level.BlockBreakingRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Util;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

public class DestroyFX extends Module {
    private static final String ANIM_SHRINK = "Shrink";
    private static final String ANIM_TUMBLE = "Tumble";
    private static final String ANIM_FALL = "Fall";
    private static final String ANIM_SPIN = "Spin";
    private static final String ANIM_PULSE = "Pulse";

    private static final String CRACK_SCANNER = "Сканер";
    private static final String CRACK_NEON = "Неон";

    private static final int MAX_ACTIVE_BLOCKS = 128;

    private static volatile @Nullable DestroyFX instance;

    private final GroupSetting breakAnimGroup = addSetting(new GroupSetting("Анимация ломания"));
    private final ModeSetting animation = addSetting(new ModeSetting(
            "Анимация",
            ANIM_TUMBLE,
            List.of(ANIM_SHRINK, ANIM_TUMBLE, ANIM_FALL, ANIM_SPIN, ANIM_PULSE)
    ));
    private final SliderSetting duration = addSetting(new SliderSetting(
            "Длительность",
            0.35F,
            0.10F,
            1.00F,
            0.05F,
            "с"
    ));
    private final SliderSetting strength = addSetting(new SliderSetting(
            "Сила",
            1.00F,
            0.30F,
            2.00F,
            0.05F,
            "x"
    ));

    private final GroupSetting crackGroup = addSetting(new GroupSetting("Индикатор ломания"));
    private final BooleanSetting replaceCracks = addSetting(new BooleanSetting("Заменять трещины", true));
    private final ModeSetting crackStyle = addSetting(new ModeSetting(
            "Стиль",
            CRACK_SCANNER,
            List.of(CRACK_SCANNER, CRACK_NEON)
    ).visible(replaceCracks::isEnabled));
    private final ColorSetting crackColor = addSetting(new ColorSetting(
            "Цвет",
            Color.rgba(127, 147, 255, 220)
    ).visible(replaceCracks::isEnabled));

    private final Map<Long, DestroyEntry> activeEntries = new LinkedHashMap<>();
    private final List<ExternalBreak> externalBreaks = new ArrayList<>();

    private @Nullable ClientLevel lastLevel;
    private @Nullable BlockPos trackedBreakPos;
    private float smoothBreakProgress;
    private long lastFrameNs;

    public DestroyFX() {
        super("DestroyFX", "Плавная анимация и современный эффект ломания блоков", Category.EFFECTS);
        instance = this;
    }

    public static boolean shouldReplaceCracks() {
        DestroyFX mod = instance;
        return mod != null && mod.isEnabled() && mod.replaceCracks.isEnabled();
    }

    public static void recordExternalBreaks(List<BlockBreakingRenderState> states) {
        DestroyFX mod = instance;
        if (mod == null || !mod.isEnabled() || !mod.replaceCracks.isEnabled()) {
            return;
        }
        mod.externalBreaks.clear();
        for (int i = 0; i < states.size(); i++) {
            BlockBreakingRenderState state = states.get(i);
            if (state.blockState().getRenderShape() != RenderShape.MODEL) {
                continue;
            }
            mod.externalBreaks.add(new ExternalBreak(
                    state.blockPos().immutable(),
                    state.blockState(),
                    Math.clamp(state.progress() / 9.0F, 0.0F, 1.0F)
            ));
        }
    }

    public static void onBlockDestroyed(BlockPos pos, BlockState state, @Nullable Direction hitFace) {
        DestroyFX mod = instance;
        if (mod == null || !mod.isEnabled()) {
            return;
        }
        if (state.isAir() || state.getRenderShape() != RenderShape.MODEL) {
            return;
        }
        if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
                || state.hasProperty(BlockStateProperties.BED_PART)) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return;
        }
        mod.spawnDestroyAnim(level, pos.immutable(), state, hitFace != null ? hitFace : Direction.UP);
    }

    public static void clearAll() {
        DestroyFX mod = instance;
        if (mod != null) {
            mod.resetState();
        }
    }

    @Override
    protected void onEnable() {
        resetState();
        lastLevel = Minecraft.getInstance().level;
    }

    @Override
    protected void onDisable() {
        resetState();
        lastLevel = null;
    }

    private void resetState() {
        activeEntries.clear();
        externalBreaks.clear();
        trackedBreakPos = null;
        smoothBreakProgress = 0.0F;
        lastFrameNs = 0L;
    }

    private void spawnDestroyAnim(ClientLevel level, BlockPos pos, BlockState state, Direction hitFace) {
        if (level != lastLevel) {
            resetState();
            lastLevel = level;
        }

        long posKey = pos.asLong();
        if (activeEntries.size() >= MAX_ACTIVE_BLOCKS && !activeEntries.containsKey(posKey)) {
            Iterator<DestroyEntry> it = activeEntries.values().iterator();
            if (it.hasNext()) {
                it.next();
                it.remove();
            }
        }

        MovingBlockRenderState moving = new MovingBlockRenderState();
        moving.randomSeedPos = pos;
        moving.blockPos = pos;
        moving.blockState = state;
        moving.biome = level.getBiome(pos);
        moving.cardinalLighting = level.cardinalLighting();
        moving.lightEngine = level.getLightEngine();

        long h = posKey * 0x9E3779B97F4A7C15L;
        h = (h ^ (h >>> 30)) * 0xBF58476D1CE4E5B9L;
        float mag = 0.65F + 0.35F * ((h & 0xFFFF) / 65535.0F);
        float seedAngle = ((h & 0x10000L) == 0L ? 1.0F : -1.0F) * mag;

        activeEntries.put(posKey, new DestroyEntry(
                pos,
                hitFace,
                moving,
                Util.getNanos(),
                animation.get(),
                Math.max(0.05F, duration.floatValue()),
                strength.floatValue(),
                seedAngle
        ));
    }

    @EventTarget
    public void onRender3D(EventRender3D event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            resetState();
            lastLevel = null;
            return;
        }
        if (level != lastLevel) {
            resetState();
            lastLevel = level;
        }

        long nowNs = Util.getNanos();
        float dtSec = lastFrameNs == 0L ? 0.016F : Math.clamp((nowNs - lastFrameNs) / 1.0E9F, 0.001F, 0.1F);
        lastFrameNs = nowNs;

        Vec3 camPos = event.cameraPos();
        double camX = camPos.x;
        double camY = camPos.y;
        double camZ = camPos.z;

        renderBreakingBlocks(mc, level, event, nowNs, dtSec, camX, camY, camZ);

        if (activeEntries.isEmpty()) {
            return;
        }

        PoseStack poseStack = event.poseStack();
        Iterator<DestroyEntry> it = activeEntries.values().iterator();
        while (it.hasNext()) {
            DestroyEntry entry = it.next();
            long durationNs = (long) (entry.durationSec * 1.0E9F);
            float t = Math.clamp((float) (nowNs - entry.startNs) / Math.max(1L, durationNs), 0.0F, 1.0F);
            if (t >= 1.0F) {
                it.remove();
                continue;
            }
            entry.moving.lightEngine = level.getLightEngine();

            poseStack.pushPose();
            applyDestroyAnimation(poseStack, entry, t, camX, camY, camZ);
            event.collector().submitMovingBlock(poseStack, entry.moving, 0);
            poseStack.popPose();
        }
    }

    private void renderBreakingBlocks(
            Minecraft mc,
            ClientLevel level,
            EventRender3D event,
            long nowNs,
            float dtSec,
            double camX,
            double camY,
            double camZ
    ) {
        if (!replaceCracks.isEnabled()) {
            trackedBreakPos = null;
            smoothBreakProgress = 0.0F;
            externalBreaks.clear();
            return;
        }

        int baseArgb = crackColor.get().argb();
        if ((baseArgb >>> 24) == 0) {
            return;
        }

        String style = crackStyle.get();
        double timeSec = (nowNs % 1_000_000_000_000L) / 1.0E9;
        long localKey = Long.MIN_VALUE;

        if (mc.gameMode instanceof MultiPlayerGameModeAccessor accessor
                && accessor.redux$isDestroying()) {
            BlockPos pos = accessor.redux$getDestroyBlockPos();
            float rawProgress = Math.clamp(accessor.redux$getDestroyProgress(), 0.0F, 1.0F);
            if (pos != null && rawProgress > 0.0F) {
                BlockState state = level.getBlockState(pos);
                if (!state.isAir() && state.getRenderShape() == RenderShape.MODEL) {
                    if (!pos.equals(trackedBreakPos)) {
                        trackedBreakPos = pos.immutable();
                        smoothBreakProgress = rawProgress;
                    } else if (rawProgress < smoothBreakProgress) {
                        smoothBreakProgress = rawProgress;
                    } else {
                        float alpha = 1.0F - (float) Math.exp(-dtSec * 22.0F);
                        smoothBreakProgress += (rawProgress - smoothBreakProgress) * alpha;
                    }
                    localKey = pos.asLong();
                    renderCrackOverlay(event, level, pos, state, Math.clamp(smoothBreakProgress, 0.01F, 1.0F),
                            style, baseArgb, timeSec, camX, camY, camZ);
                } else {
                    trackedBreakPos = null;
                    smoothBreakProgress = 0.0F;
                }
            } else {
                trackedBreakPos = null;
                smoothBreakProgress = 0.0F;
            }
        } else {
            trackedBreakPos = null;
            smoothBreakProgress = 0.0F;
        }

        if (!externalBreaks.isEmpty()) {
            for (int i = 0; i < externalBreaks.size(); i++) {
                ExternalBreak ext = externalBreaks.get(i);
                if (ext.pos.asLong() == localKey || ext.progress <= 0.01F) {
                    continue;
                }
                renderCrackOverlay(event, level, ext.pos, ext.state, ext.progress,
                        style, baseArgb, timeSec, camX, camY, camZ);
            }
        }
    }

    private void renderCrackOverlay(
            EventRender3D event,
            ClientLevel level,
            BlockPos pos,
            BlockState state,
            float progress,
            String style,
            int baseArgb,
            double timeSec,
            double camX,
            double camY,
            double camZ
    ) {
        AABB bounds = resolveBlockBounds(level, pos, state);
        double pad = 0.004;
        double x0 = pos.getX() + bounds.minX - pad;
        double y0 = pos.getY() + bounds.minY - pad;
        double z0 = pos.getZ() + bounds.minZ - pad;
        double x1 = pos.getX() + bounds.maxX + pad;
        double y1 = pos.getY() + bounds.maxY + pad;
        double z1 = pos.getZ() + bounds.maxZ + pad;

        float hot = Math.clamp((progress - 0.65F) / 0.35F, 0.0F, 1.0F);
        int tintedArgb = ColorMath.lerp(baseArgb, ColorMath.brighter(baseArgb, 0.55F), hot * 0.7F);
        float pulse = 0.90F + 0.10F * (float) Math.sin(timeSec * (8.0 + progress * 14.0));

        if (CRACK_SCANNER.equals(style)) {
            drawScannerOverlay(x0, y0, z0, x1, y1, z1, progress, tintedArgb, pulse);
        } else {
            int primary = 0xFF000000 | (tintedArgb & 0xFFFFFF);
            int secondary = GuiTheme.isTwoColorMode()
                    ? (0xFF000000 | (GuiTheme.resolveSecondaryArgb(crackColor, 1.0F) & 0xFFFFFF))
                    : (0xFF000000 | (ColorMath.brighter(primary, 0.28F) & 0xFFFFFF));
            int headGlow = 0xFF000000 | (ColorMath.brighter(secondary, 0.22F) & 0xFFFFFF);
            float baseAlpha = Math.clamp((baseArgb >>> 24) / 255.0F, 0.0F, 1.0F);
            float fadeMult = Math.clamp(0.32F + 0.68F * progress, 0.0F, 1.0F);
            BoxNeonRenderer.configureGroup(
                    BoxNeonRenderer.GROUP_DESTROY,
                    primary,
                    secondary,
                    headGlow,
                    baseAlpha,
                    0.75F + 0.55F * progress,
                    1.35F + 1.85F * progress,
                    0.65F + 0.90F * progress,
                    fadeMult
            );
            BoxNeonRenderer.addBoxRel(
                    BoxNeonRenderer.GROUP_DESTROY,
                    (float) (x0 - camX), (float) (y0 - camY), (float) (z0 - camZ),
                    (float) (x1 - camX), (float) (y1 - camY), (float) (z1 - camZ)
            );
        }
    }

    private static void drawScannerOverlay(
            double x0, double y0, double z0,
            double x1, double y1, double z1,
            float progress, int argb, float pulse
    ) {
        double h = y1 - y0;
        double scanY = y0 + h * progress;
        double bandBottom = Math.max(y0, scanY - Math.max(0.08, h * 0.24));

        int cageCol = ColorMath.multiplyAlpha(argb, (0.28F + 0.52F * progress) * pulse);
        Render3DUtils.drawBoxOutline(x0, y0, z0, x1, y1, z1, cageCol, 1.4F, true);

        int fillCol = ColorMath.multiplyAlpha(argb, (0.11F + 0.18F * progress) * pulse);
        Render3DUtils.drawFilledBox(x0, y0, z0, x1, scanY, z1, fillCol, true);

        int bandTop = ColorMath.multiplyAlpha(ColorMath.brighter(argb, 0.45F), 0.72F * pulse);
        int bandZero = argb & 0x00FFFFFF;
        Render3DUtils.drawQuad(x0, bandBottom, z0, x1, bandBottom, z0, x1, scanY, z0, x0, scanY, z0,
                bandZero, bandZero, bandTop, bandTop, true);
        Render3DUtils.drawQuad(x0, bandBottom, z1, x1, bandBottom, z1, x1, scanY, z1, x0, scanY, z1,
                bandZero, bandZero, bandTop, bandTop, true);
        Render3DUtils.drawQuad(x0, bandBottom, z0, x0, bandBottom, z1, x0, scanY, z1, x0, scanY, z0,
                bandZero, bandZero, bandTop, bandTop, true);
        Render3DUtils.drawQuad(x1, bandBottom, z0, x1, bandBottom, z1, x1, scanY, z1, x1, scanY, z0,
                bandZero, bandZero, bandTop, bandTop, true);

        int capCol = ColorMath.multiplyAlpha(ColorMath.brighter(argb, 0.40F), (0.26F + 0.24F * progress) * pulse);
        Render3DUtils.drawQuad(x0, scanY, z0, x1, scanY, z0, x1, scanY, z1, x0, scanY, z1, capCol, true);

        int ringCol = ColorMath.multiplyAlpha(ColorMath.brighter(argb, 0.65F), Math.min(1.0F, (0.75F + 0.25F * progress) * pulse));
        Render3DUtils.drawLine(x0, scanY, z0, x1, scanY, z0, ringCol, ringCol, 2.6F, true);
        Render3DUtils.drawLine(x1, scanY, z0, x1, scanY, z1, ringCol, ringCol, 2.6F, true);
        Render3DUtils.drawLine(x1, scanY, z1, x0, scanY, z1, ringCol, ringCol, 2.6F, true);
        Render3DUtils.drawLine(x0, scanY, z1, x0, scanY, z0, ringCol, ringCol, 2.6F, true);
    }

    private static void applyDestroyAnimation(
            PoseStack poseStack,
            DestroyEntry entry,
            float t,
            double camX,
            double camY,
            double camZ
    ) {
        double bx = entry.pos.getX() - camX;
        double by = entry.pos.getY() - camY;
        double bz = entry.pos.getZ() - camZ;
        float s = entry.strength;
        Direction face = entry.hitFace;

        switch (entry.mode) {
            case ANIM_SHRINK -> {
                float scale = Math.max(0.01F, 1.0F - easeInBack(t, 0.9F * Math.min(1.5F, s)));
                poseStack.translate(bx + 0.5, by + 0.5, bz + 0.5);
                poseStack.scale(scale, scale, scale);
                poseStack.translate(-0.5, -0.5, -0.5);
            }
            case ANIM_TUMBLE -> {
                float inv = 1.0F - t;
                float scale = Math.max(0.01F, inv * inv * (1.0F + 0.12F * (1.0F - inv)));
                float hopY = (t * 0.65F - t * t * 1.45F) * (0.55F * s);
                float drift = t * (0.28F * s);
                float ox = -face.getStepX() * drift;
                float oz = -face.getStepZ() * drift;
                float rot = t * t * (165.0F * Math.min(1.5F, s));
                poseStack.translate(bx + 0.5 + ox, by + 0.5 + hopY, bz + 0.5 + oz);
                poseStack.rotateDegrees(Axis.YP, rot * entry.seedSign);
                poseStack.rotateDegrees(Axis.XP, rot * 0.75F);
                poseStack.rotateDegrees(Axis.ZP, rot * 0.45F * entry.seedSign);
                poseStack.scale(scale, scale, scale);
                poseStack.translate(-0.5, -0.5, -0.5);
            }
            case ANIM_FALL -> {
                float drop = t * t * (0.95F * s);
                float scale = Math.max(0.01F, 1.0F - t * t);
                float tilt = easeOutCubic(t) * (22.0F * Math.min(1.5F, s)) * entry.seedSign;
                poseStack.translate(bx + 0.5, by - drop, bz + 0.5);
                poseStack.rotateDegrees(Axis.ZP, tilt);
                poseStack.scale(scale, scale * (1.0F + 0.18F * t), scale);
                poseStack.translate(-0.5, 0.0, -0.5);
            }
            case ANIM_SPIN -> {
                float ease = t * t;
                float scale = Math.max(0.01F, 1.0F - easeInCubic(t));
                float angleDeg = ease * (240.0F * Math.min(1.6F, s)) * (entry.seedSign >= 0.0F ? 1.0F : -1.0F);
                float lift = easeOutCubic(t) * (0.30F * s);
                poseStack.translate(bx + 0.5, by + 0.5 + lift, bz + 0.5);
                poseStack.rotateDegrees(Axis.YP, angleDeg);
                poseStack.scale(scale, scale, scale);
                poseStack.translate(-0.5, -0.5, -0.5);
            }
            case ANIM_PULSE -> {
                float sx, sy;
                if (t < 0.38F) {
                    float u = t / 0.38F;
                    float squash = easeOutCubic(u);
                    sy = 1.0F - 0.52F * squash * Math.min(1.3F, s);
                    sx = 1.0F + 0.24F * squash * Math.min(1.3F, s);
                } else {
                    float u = (t - 0.38F) / 0.62F;
                    float collapse = easeInCubic(u);
                    sy = Math.max(0.01F, (1.0F - 0.52F * Math.min(1.3F, s)) * (1.0F - collapse) + 0.32F * (float) Math.sin(u * Math.PI) * (1.0F - u));
                    sx = Math.max(0.01F, (1.0F + 0.24F * Math.min(1.3F, s)) * (1.0F - collapse));
                }
                poseStack.translate(bx + 0.5, by + 0.5, bz + 0.5);
                poseStack.scale(sx, sy, sx);
                poseStack.translate(-0.5, -0.5, -0.5);
            }
            default -> poseStack.translate(bx, by, bz);
        }
    }

    private static AABB resolveBlockBounds(ClientLevel level, BlockPos pos, BlockState state) {
        try {
            VoxelShape shape = state.getShape(level, pos);
            if (!shape.isEmpty()) {
                return shape.bounds();
            }
        } catch (RuntimeException ignored) {
        }
        return new AABB(0.0, 0.0, 0.0, 1.0, 1.0, 1.0);
    }

    private static float easeOutCubic(float t) {
        float inv = 1.0F - t;
        return 1.0F - inv * inv * inv;
    }

    private static float easeInCubic(float t) {
        return t * t * t;
    }

    private static float easeInBack(float t, float overshoot) {
        return (overshoot + 1.0F) * t * t * t - overshoot * t * t;
    }

    private record ExternalBreak(BlockPos pos, BlockState state, float progress) {
    }

    private static final class DestroyEntry {
        final BlockPos pos;
        final Direction hitFace;
        final MovingBlockRenderState moving;
        final long startNs;
        final String mode;
        final float durationSec;
        final float strength;
        final float seedSign;

        DestroyEntry(
                BlockPos pos,
                Direction hitFace,
                MovingBlockRenderState moving,
                long startNs,
                String mode,
                float durationSec,
                float strength,
                float seedSign
        ) {
            this.pos = pos;
            this.hitFace = hitFace;
            this.moving = moving;
            this.startNs = startNs;
            this.mode = mode;
            this.durationSec = durationSec;
            this.strength = strength;
            this.seedSign = seedSign;
        }
    }
}
