package com.ion.redux.client.modules.visuals;

import com.ion.redux.client.core.event.EventTarget;
import com.ion.redux.client.core.event.impl.EventRender3D;
import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.settings.ModeSetting;
import com.ion.redux.client.modules.settings.SliderSetting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Util;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public class PlacementFX extends Module {
    private static final String MODE_POP = "Pop";
    private static final String MODE_RISE = "Rise";
    private static final String MODE_DROP = "Drop";
    private static final String MODE_SPIN = "Spin";
    private static final String MODE_SPRING = "Spring";

    private static final int MAX_ACTIVE_BLOCKS = 128;
    private static final long SETTLE_FALLBACK_NANOS = 500_000_000L;

    private static final ConcurrentHashMap<Long, Boolean> HIDDEN_BLOCKS = new ConcurrentHashMap<>();
    private static final ConcurrentLinkedQueue<SectionCompiled> COMPILED_SECTIONS = new ConcurrentLinkedQueue<>();
    private static volatile boolean hasHiddenBlocks;
    private static volatile boolean hasActiveEntries;
    private static volatile @Nullable PlacementFX instance;

    private final ModeSetting animation = addSetting(new ModeSetting(
            "Анимация",
            MODE_POP,
            List.of(MODE_POP, MODE_RISE, MODE_DROP, MODE_SPIN, MODE_SPRING)
    ));
    private final SliderSetting duration = addSetting(new SliderSetting(
            "Длительность",
            0.30F,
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

    private final Map<Long, PlacementEntry> activeEntries = new LinkedHashMap<>();
    private @Nullable ClientLevel lastLevel;

    public PlacementFX() {
        super("Placement FX", "Плавные анимации постановки блоков", Category.EFFECTS);
        instance = this;
    }

    public static boolean hasHiddenBlocks() {
        return hasHiddenBlocks;
    }

    public static boolean shouldHideBlock(long posLong) {
        return hasHiddenBlocks && HIDDEN_BLOCKS.containsKey(posLong);
    }

    public static void onSectionCompiled(long sectionNode, long compileTaskStartTimeNs) {
        if (!hasActiveEntries) {
            return;
        }
        COMPILED_SECTIONS.add(new SectionCompiled(sectionNode, compileTaskStartTimeNs));
    }

    public static void onBlockPlaced(BlockPos pos, BlockState state, Direction clickedFace) {
        PlacementFX mod = instance;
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
        mod.trackPlacement(level, pos.immutable(), state, clickedFace);
    }

    public static void clearAll() {
        PlacementFX mod = instance;
        if (mod != null) {
            mod.flushAndClear(Minecraft.getInstance().level);
        } else {
            HIDDEN_BLOCKS.clear();
            COMPILED_SECTIONS.clear();
            hasHiddenBlocks = false;
        }
    }

    @Override
    protected void onEnable() {
        flushAndClear(Minecraft.getInstance().level);
        lastLevel = Minecraft.getInstance().level;
    }

    @Override
    protected void onDisable() {
        flushAndClear(Minecraft.getInstance().level);
        lastLevel = null;
    }

    private void trackPlacement(ClientLevel level, BlockPos pos, BlockState state, Direction clickedFace) {
        if (level != lastLevel) {
            flushAndClear(null);
            lastLevel = level;
        }

        long posKey = pos.asLong();
        if (activeEntries.size() >= MAX_ACTIVE_BLOCKS && !activeEntries.containsKey(posKey)) {
            Iterator<PlacementEntry> it = activeEntries.values().iterator();
            if (it.hasNext()) {
                PlacementEntry oldest = it.next();
                it.remove();
                releaseHiddenAndDirty(level, oldest);
            }
        }

        MovingBlockRenderState moving = new MovingBlockRenderState();
        moving.randomSeedPos = pos;
        moving.blockPos = pos;
        moving.blockState = state;
        moving.biome = level.getBiome(pos);
        moving.cardinalLighting = level.cardinalLighting();
        moving.lightEngine = level.getLightEngine();

        PlacementEntry entry = new PlacementEntry(
                pos,
                posKey,
                SectionPos.blockToSection(posKey),
                state,
                clickedFace,
                moving,
                Util.getNanos(),
                animation.get(),
                Math.max(0.05F, duration.floatValue()),
                strength.floatValue()
        );
        activeEntries.put(posKey, entry);
        hasActiveEntries = true;
        HIDDEN_BLOCKS.put(posKey, Boolean.TRUE);
        hasHiddenBlocks = true;
    }

    private void flushAndClear(@Nullable ClientLevel level) {
        if (!activeEntries.isEmpty() && level != null) {
            for (PlacementEntry entry : activeEntries.values()) {
                if (HIDDEN_BLOCKS.remove(entry.posKey) != null) {
                    markSectionDirty(level, entry.pos);
                }
            }
        }
        activeEntries.clear();
        HIDDEN_BLOCKS.clear();
        COMPILED_SECTIONS.clear();
        hasActiveEntries = false;
        hasHiddenBlocks = false;
    }

    private static void releaseHiddenAndDirty(ClientLevel level, PlacementEntry entry) {
        if (HIDDEN_BLOCKS.remove(entry.posKey) != null) {
            hasHiddenBlocks = !HIDDEN_BLOCKS.isEmpty();
            markSectionDirty(level, entry.pos);
        }
    }

    private static void markSectionDirty(ClientLevel level, BlockPos pos) {
        level.setSectionDirtyWithNeighbors(
                SectionPos.blockToSectionCoord(pos.getX()),
                SectionPos.blockToSectionCoord(pos.getY()),
                SectionPos.blockToSectionCoord(pos.getZ())
        );
    }

    private void drainCompiledSections() {
        SectionCompiled compiled;
        while ((compiled = COMPILED_SECTIONS.poll()) != null) {
            if (activeEntries.isEmpty()) {
                continue;
            }
            Iterator<PlacementEntry> it = activeEntries.values().iterator();
            while (it.hasNext()) {
                PlacementEntry entry = it.next();
                if (entry.settling
                        && entry.sectionNode == compiled.sectionNode
                        && entry.settleReadyAtNs <= compiled.compileTaskStartTimeNs) {
                    it.remove();
                }
            }
        }
    }

    @EventTarget
    public void onRender3D(EventRender3D event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            flushAndClear(null);
            lastLevel = null;
            return;
        }
        if (level != lastLevel) {
            flushAndClear(null);
            lastLevel = level;
        }
        if (activeEntries.isEmpty()) {
            hasActiveEntries = false;
            COMPILED_SECTIONS.clear();
            return;
        }

        drainCompiledSections();
        if (activeEntries.isEmpty()) {
            hasActiveEntries = false;
            return;
        }

        long nowNs = Util.getNanos();
        PoseStack poseStack = event.poseStack();
        Vec3 camPos = event.cameraPos();
        double camX = camPos.x;
        double camY = camPos.y;
        double camZ = camPos.z;

        Iterator<PlacementEntry> it = activeEntries.values().iterator();
        while (it.hasNext()) {
            PlacementEntry entry = it.next();
            BlockState current = level.getBlockState(entry.pos);
            if (current.isAir() || current != entry.state) {
                it.remove();
                releaseHiddenAndDirty(level, entry);
                continue;
            }

            entry.moving.lightEngine = level.getLightEngine();

            if (entry.settling) {
                if (nowNs - entry.settleReadyAtNs >= SETTLE_FALLBACK_NANOS) {
                    it.remove();
                    continue;
                }
                poseStack.pushPose();
                poseStack.translate(entry.pos.getX() - camX, entry.pos.getY() - camY, entry.pos.getZ() - camZ);
                event.collector().submitMovingBlock(poseStack, entry.moving, 0);
                poseStack.popPose();
                continue;
            }

            long durationNs = (long) (entry.durationSec * 1.0E9F);
            float t = Math.clamp((float) (nowNs - entry.startNs) / Math.max(1L, durationNs), 0.0F, 1.0F);
            if (t >= 1.0F) {
                entry.settling = true;
                entry.settleReadyAtNs = nowNs;
                releaseHiddenAndDirty(level, entry);

                poseStack.pushPose();
                poseStack.translate(entry.pos.getX() - camX, entry.pos.getY() - camY, entry.pos.getZ() - camZ);
                event.collector().submitMovingBlock(poseStack, entry.moving, 0);
                poseStack.popPose();
                continue;
            }

            poseStack.pushPose();
            applyAnimation(poseStack, entry, t, camX, camY, camZ);
            event.collector().submitMovingBlock(poseStack, entry.moving, 0);
            poseStack.popPose();
        }
        hasActiveEntries = !activeEntries.isEmpty();
    }

    private static void applyAnimation(
            PoseStack poseStack,
            PlacementEntry entry,
            float t,
            double camX,
            double camY,
            double camZ
    ) {
        double bx = entry.pos.getX() - camX;
        double by = entry.pos.getY() - camY;
        double bz = entry.pos.getZ() - camZ;
        float s = entry.strength;
        Direction face = entry.clickedFace;

        switch (entry.mode) {
            case MODE_POP -> {
                float overshoot = 1.15F + 0.55F * s;
                float scale = Math.max(0.05F, 0.12F + 0.88F * easeOutBack(t, overshoot));
                poseStack.translate(bx + 0.5, by + 0.5, bz + 0.5);
                poseStack.scale(scale, scale, scale);
                poseStack.translate(-0.5, -0.5, -0.5);
            }
            case MODE_RISE -> {
                float ease = easeOutQuint(t);
                float dist = (1.0F - ease) * (0.48F * s);
                float ox = -face.getStepX() * dist;
                float oy = -face.getStepY() * dist;
                float oz = -face.getStepZ() * dist;
                float scale = 0.62F + 0.38F * easeOutCubic(t);
                poseStack.translate(bx + 0.5 + ox, by + 0.5 + oy, bz + 0.5 + oz);
                poseStack.scale(scale, scale, scale);
                poseStack.translate(-0.5, -0.5, -0.5);
            }
            case MODE_DROP -> {
                float dropPhase = Math.clamp(t / 0.58F, 0.0F, 1.0F);
                float yOffset = (1.0F - dropPhase * dropPhase) * (0.72F * s);
                float sx = 1.0F;
                float sy = 1.0F;
                float sz = 1.0F;
                if (t < 0.58F) {
                    float stretch = 0.14F * Math.min(1.5F, s) * dropPhase;
                    sy = 1.0F + stretch;
                    sx = sz = 1.0F - stretch * 0.45F;
                    float appear = Math.min(1.0F, t / 0.16F);
                    sx *= (0.78F + 0.22F * appear);
                    sy *= (0.78F + 0.22F * appear);
                    sz *= (0.78F + 0.22F * appear);
                } else {
                    float bt = (t - 0.58F) / 0.42F;
                    float decay = (float) Math.exp(-bt * 4.2F);
                    float wave = (float) Math.sin(bt * Math.PI * 2.2F);
                    float squash = wave * decay * (0.20F * Math.min(1.6F, s));
                    sy = Math.max(0.65F, 1.0F - squash);
                    sx = sz = 1.0F + squash * 0.52F;
                }
                poseStack.translate(bx + 0.5, by + yOffset, bz + 0.5);
                poseStack.scale(sx, sy, sz);
                poseStack.translate(-0.5, 0.0, -0.5);
            }
            case MODE_SPIN -> {
                float ease = easeOutQuart(t);
                float scale = Math.max(0.05F, 0.16F + 0.84F * easeOutBack(t, 1.10F));
                float angleDeg = (1.0F - ease) * (180.0F * Math.min(1.5F, s));
                float lift = (1.0F - ease) * (0.26F * s);
                poseStack.translate(bx + 0.5, by + 0.5 + lift, bz + 0.5);
                poseStack.rotateDegrees(Axis.YP, angleDeg);
                poseStack.scale(scale, scale, scale);
                poseStack.translate(-0.5, -0.5, -0.5);
            }
            case MODE_SPRING -> {
                float spring = dampedSpring(t, 6.2F, 13.5F);
                float scaleY = Math.max(0.18F, spring);
                float inv = (float) Math.exp(-t * 5.6F) * (float) Math.cos(t * 14.0F);
                float scaleXZ = Math.max(0.25F, 1.0F + inv * (0.24F * Math.min(1.5F, s)) * (1.0F - t));
                float tilt = inv * (16.0F * Math.min(1.5F, s));
                float ox = -face.getStepX() * (1.0F - Math.min(1.0F, spring)) * (0.25F * s);
                float oz = -face.getStepZ() * (1.0F - Math.min(1.0F, spring)) * (0.25F * s);

                poseStack.translate(bx + 0.5 + ox, by, bz + 0.5 + oz);
                if (face.getAxis() == Direction.Axis.X) {
                    poseStack.rotateDegrees(Axis.ZP, tilt * face.getStepX());
                } else {
                    poseStack.rotateDegrees(Axis.XP, -tilt * (face.getAxis() == Direction.Axis.Z ? face.getStepZ() : 1.0F));
                }
                poseStack.scale(scaleXZ, scaleY, scaleXZ);
                poseStack.translate(-0.5, 0.0, -0.5);
            }
            default -> poseStack.translate(bx, by, bz);
        }
    }

    private static float easeOutCubic(float t) {
        float inv = 1.0F - t;
        return 1.0F - inv * inv * inv;
    }

    private static float easeOutQuart(float t) {
        float inv = 1.0F - t;
        float inv2 = inv * inv;
        return 1.0F - inv2 * inv2;
    }

    private static float easeOutQuint(float t) {
        float inv = 1.0F - t;
        float inv2 = inv * inv;
        return 1.0F - inv2 * inv2 * inv;
    }

    private static float easeOutBack(float t, float overshoot) {
        float c3 = overshoot + 1.0F;
        float u = t - 1.0F;
        return 1.0F + c3 * u * u * u + overshoot * u * u;
    }

    private static float dampedSpring(float t, float damping, float frequency) {
        return 1.0F - (float) (Math.exp(-damping * t) * Math.cos(frequency * t));
    }

    private record SectionCompiled(long sectionNode, long compileTaskStartTimeNs) {
    }

    private static final class PlacementEntry {
        final BlockPos pos;
        final long posKey;
        final long sectionNode;
        final BlockState state;
        final Direction clickedFace;
        final MovingBlockRenderState moving;
        final long startNs;
        final String mode;
        final float durationSec;
        final float strength;
        boolean settling;
        long settleReadyAtNs;

        PlacementEntry(
                BlockPos pos,
                long posKey,
                long sectionNode,
                BlockState state,
                Direction clickedFace,
                MovingBlockRenderState moving,
                long startNs,
                String mode,
                float durationSec,
                float strength
        ) {
            this.pos = pos;
            this.posKey = posKey;
            this.sectionNode = sectionNode;
            this.state = state;
            this.clickedFace = clickedFace;
            this.moving = moving;
            this.startNs = startNs;
            this.mode = mode;
            this.durationSec = durationSec;
            this.strength = strength;
        }
    }
}
