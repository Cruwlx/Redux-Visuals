package com.ion.redux.client.modules.display;

import com.ion.redux.client.modules.settings.ActionSetting;
import com.ion.redux.client.modules.settings.TextSetting;
import java.util.BitSet;
import com.ion.redux.client.core.event.EventTarget;
import com.ion.redux.client.core.event.impl.EventDisplay;
import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.settings.BooleanSetting;
import com.ion.redux.client.modules.settings.ColorSetting;
import com.ion.redux.client.modules.settings.ModeSetting;
import com.ion.redux.client.modules.settings.SliderSetting;
import com.ion.redux.client.render.DisplayUtil;
import com.ion.redux.client.render.Render2DUtils;
import com.ion.redux.client.render.color.Color;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.EntityHitResult;
import org.jspecify.annotations.Nullable;

public class CrossHair extends Module implements HudPreviewable {
    private static final String MODE_RECOVERY = "Восстановление";
    private static final String MODE_SHRINK = "Уменьшение";

    private static volatile @Nullable CrossHair instance;

    private static final String MODE_DRAWN = "Рисунок";
    private final ModeSetting mode = addSetting(new ModeSetting(
            "Режим",
            MODE_RECOVERY,
            List.of(MODE_RECOVERY, MODE_SHRINK, MODE_DRAWN)
    ));
    private final ColorSetting color = addSetting(new ColorSetting(
            "Цвет",
            Color.rgb(255, 110, 140)
    ));
    private final SliderSetting radius = addSetting(new SliderSetting(
            "Радиус",
            7.5F, 4.0F, 18.0F, 0.5F
    ).visible(this::isArcMode));
    private final SliderSetting thickness = addSetting(new SliderSetting(
            "Толщина",
            1.6F, 0.8F, 4.0F, 0.1F
    ).visible(this::isArcMode));
    private final BooleanSetting additive = addSetting(new BooleanSetting("Аддитивный блендинг", true).visible(this::isArcMode));
    private final BooleanSetting roundCaps = addSetting(new BooleanSetting("Закруглённые края", true).visible(this::isArcMode));
    private final BooleanSetting centerDot = addSetting(new BooleanSetting("Точка в центре", false).visible(this::isArcMode));
    private final BooleanSetting targetAnimation = addSetting(new BooleanSetting("Анимация при наведении", true).visible(this::isArcMode));
    private final BooleanSetting showInThirdPerson = addSetting(new BooleanSetting("Показывать в F5", false));

    private final TextSetting pattern = addSetting(new TextSetting("Рисунок", "").visible(() -> false));
    private final SliderSetting pixelSize = addSetting(new SliderSetting("Размер пикселя", 1.0F, 0.5F, 3.0F, 0.5F)
            .visible(() -> mode.is(MODE_DRAWN)));
    private String previousPattern;
    private BitSet drawnPixels;

    private float smoothProgress = 1.0F;
    private float targetExpand;

    public CrossHair() {
        super("CrossHair", "Прицел с индикатором перезарядки и редактором рисунка", Category.INTERFACE);
        addSetting(new ActionSetting("Редактор прицела", () -> {
            Minecraft client = Minecraft.getInstance();
            client.gui.setScreen(new CrosshairEditor(client.gui.screen(), pattern, color));
        }).visible(() -> mode.is(MODE_DRAWN)));
        instance = this;
        setEnabled(true);
    }

    private boolean isArcMode() {
        return !mode.is(MODE_DRAWN);
    }

    public static boolean shouldHideVanilla() {
        CrossHair mod = instance;
        return mod != null && mod.isEnabled();
    }

    @Override
    protected void onEnable() {
        smoothProgress = mode.is(MODE_SHRINK) ? 0.0F : 1.0F;
        targetExpand = 0.0F;
    }

    @EventTarget
    public void onDisplay(EventDisplay event) {
        Minecraft mc = Minecraft.getInstance();
        if (AppleGlass.isHudHidden(mc) || mc.player == null) {
            return;
        }
        if (mc.gui.screen() != null && !(mc.gui.screen() instanceof ChatScreen)) {
            return;
        }
        if (!showInThirdPerson.isEnabled() && !mc.options.getCameraType().isFirstPerson()) {
            return;
        }
        if (mc.gameMode != null && mc.gameMode.getPlayerMode() == GameType.SPECTATOR) {
            if (!(mc.hitResult instanceof EntityHitResult)) {
                return;
            }
        }

        if (mode.is(MODE_DRAWN)) {
            drawPattern(event.graphics(), DisplayUtil.width() * 0.5F, DisplayUtil.height() * 0.5F,
                    pixelSize.floatValue(), 1);
            return;
        }

        float dt = AppleGlass.beginFrame();
        float partialTick = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        float cooldown = Math.clamp(mc.player.getAttackStrengthScale(partialTick), 0.0F, 1.0F);
        boolean shrinkMode = mode.is(MODE_SHRINK);
        float targetProgress = shrinkMode ? (1.0F - cooldown) : cooldown;

        float diff = Math.abs(targetProgress - smoothProgress);
        if (diff > 0.65F) {
            smoothProgress = targetProgress;
        } else {
            smoothProgress = AppleGlass.lerp(smoothProgress, targetProgress, 24.0F, dt);
        }

        boolean lookingAtLiving = targetAnimation.isEnabled()
                && mc.hitResult instanceof EntityHitResult ehr
                && ehr.getEntity() instanceof LivingEntity living
                && living != mc.player
                && living.isAlive();

        targetExpand = AppleGlass.lerp(targetExpand, lookingAtLiving ? 1.0F : 0.0F, 14.0F, dt);

        float cx = DisplayUtil.width() * 0.5F;
        float cy = DisplayUtil.height() * 0.5F;
        float r = radius.floatValue() + targetExpand * 1.4F;
        float t = thickness.floatValue();
        boolean caps = roundCaps.isEnabled();
        boolean useAdditive = additive.isEnabled();

        Color baseColor = color.get();
        Color highlight = baseColor.lerp(Color.rgb(255, 255, 255), 0.28F).withAlpha(baseColor.alpha());

        GuiGraphicsExtractor graphics = event.graphics();

        Render2DUtils.arc(cx, cy, r)
                .thickness(t + 1.0F)
                .progress(1.0F)
                .roundCap(true)
                .softness(1.25F)
                .color(Color.rgba(0, 0, 0, 96))
                .render(graphics);

        int trackAlpha = shrinkMode ? 120 : 50;
        Render2DUtils.arc(cx, cy, r)
                .thickness(Math.max(0.75F, t * 0.85F))
                .progress(1.0F)
                .roundCap(true)
                .color(Color.rgba(255, 255, 255, trackAlpha))
                .render(graphics);

        if (smoothProgress > 0.002F) {
            Render2DUtils.arc(cx, cy, r)
                    .thickness(t)
                    .progress(smoothProgress)
                    .startAngle(0.0F)
                    .anchoredStart(true)
                    .roundCap(caps)
                    .additive(useAdditive)
                    .verticalGradient(highlight, baseColor)
                    .render(graphics);
        }

        if (centerDot.isEnabled()) {
            Render2DUtils.arc(cx, cy, 0.05F)
                    .thickness(2.6F)
                    .progress(1.0F)
                    .roundCap(true)
                    .softness(0.75F)
                    .color(Color.rgba(0, 0, 0, 120))
                    .render(graphics);
            Render2DUtils.arc(cx, cy, 0.05F)
                    .thickness(1.6F)
                    .progress(1.0F)
                    .roundCap(true)
                    .additive(useAdditive)
                    .color(baseColor.lerp(Color.rgb(255, 255, 255), 0.45F))
                    .render(graphics);
        }
    }

    private void drawPattern(GuiGraphicsExtractor graphics, float cx, float cy, float pixel, float alpha) {
        String value = pattern.get();
        if (!value.equals(previousPattern)) {
            drawnPixels = CrosshairEditor.decode(value);
            previousPattern = value;
        }
        float offset = CrosshairEditor.GRID * pixel * 0.5F;
        Color ink = color.get().multiplyAlpha(alpha);
        for (int i = drawnPixels.nextSetBit(0); i >= 0; i = drawnPixels.nextSetBit(i + 1)) {
            float x = cx - offset + i % CrosshairEditor.GRID * pixel;
            float y = cy - offset + i / CrosshairEditor.GRID * pixel;
            Render2DUtils.drawRoundedRect(graphics, x, y, pixel, pixel, 0, ink);
        }
    }

    @Override
    public float previewHeight() {
        return 46.0F;
    }

    @Override
    public void renderPreview(GuiGraphicsExtractor graphics, float x, float y, float width, float height, float alpha, float dt) {
        float cx = x + width * 0.5F;
        float cy = y + height * 0.5F;
        if (mode.is(MODE_DRAWN)) {
            drawPattern(graphics, cx, cy, Math.min(pixelSize.floatValue(), height / CrosshairEditor.GRID), alpha);
            return;
        }
        boolean shrinkMode = mode.is(MODE_SHRINK);
        float cycle = (System.nanoTime() / 1.0E9F) % 1.4F / 1.4F;
        float cooldown = Math.clamp(cycle, 0.15F, 1.0F);
        float progress = shrinkMode ? (1.0F - cooldown) : cooldown;
        float r = Math.min(radius.floatValue(), Math.min(width, height) * 0.36F);
        float t = thickness.floatValue();
        boolean caps = roundCaps.isEnabled();
        boolean useAdditive = additive.isEnabled();
        Color baseColor = color.get().multiplyAlpha(alpha);
        Color highlight = baseColor.lerp(Color.rgb(255, 255, 255), 0.28F).withAlpha(baseColor.alpha());

        Render2DUtils.arc(cx, cy, r)
                .thickness(t + 1.0F)
                .progress(1.0F)
                .roundCap(true)
                .softness(1.25F)
                .color(Color.rgba(0, 0, 0, 96).multiplyAlpha(alpha))
                .render(graphics);

        int trackAlpha = shrinkMode ? 120 : 50;
        Render2DUtils.arc(cx, cy, r)
                .thickness(Math.max(0.75F, t * 0.85F))
                .progress(1.0F)
                .roundCap(true)
                .color(Color.rgba(255, 255, 255, trackAlpha).multiplyAlpha(alpha))
                .render(graphics);

        if (progress > 0.002F) {
            Render2DUtils.arc(cx, cy, r)
                    .thickness(t)
                    .progress(progress)
                    .startAngle(0.0F)
                    .anchoredStart(true)
                    .roundCap(caps)
                    .additive(useAdditive)
                    .verticalGradient(highlight, baseColor)
                    .render(graphics);
        }

        if (centerDot.isEnabled()) {
            Render2DUtils.arc(cx, cy, 0.05F)
                    .thickness(2.6F)
                    .progress(1.0F)
                    .roundCap(true)
                    .softness(0.75F)
                    .color(Color.rgba(0, 0, 0, 120).multiplyAlpha(alpha))
                    .render(graphics);
            Render2DUtils.arc(cx, cy, 0.05F)
                    .thickness(1.6F)
                    .progress(1.0F)
                    .roundCap(true)
                    .additive(useAdditive)
                    .color(baseColor.lerp(Color.rgb(255, 255, 255), 0.45F))
                    .render(graphics);
        }
    }
}
