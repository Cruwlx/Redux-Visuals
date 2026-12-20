package com.ion.redux.client.modules.display;

import com.ion.redux.client.core.event.EventTarget;
import com.ion.redux.client.core.event.impl.EventAttack;
import com.ion.redux.client.core.event.impl.EventDisplay;
import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.settings.BooleanSetting;
import com.ion.redux.client.modules.settings.SliderSetting;
import com.ion.redux.client.render.DisplayUtil;
import com.ion.redux.client.render.Render2DUtils;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.head.PlayerHead;
import com.ion.redux.client.render.text.font.Fonts;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.EntityHitResult;
import org.jspecify.annotations.Nullable;

public class AppleTargetHUD extends Module implements HudPreviewable {
    private static final long TARGET_TIMEOUT_NANOS = 4_000_000_000L;
    private static volatile @Nullable AppleTargetHUD instance;

    private final SliderSetting scaleSetting = addSetting(new SliderSetting("Размер", 1.0F, 0.7F, 1.5F, 0.05F));
    private final BooleanSetting onLook = addSetting(new BooleanSetting("При наведении", true));
    private final BooleanSetting showAvatar = addSetting(new BooleanSetting("Аватар", true));
    private final BooleanSetting showStatus = addSetting(new BooleanSetting("Статус Win/Lose", true));
    private final BooleanSetting showDistance = addSetting(new BooleanSetting("Дистанция", true));
    private final BooleanSetting showArmor = addSetting(new BooleanSetting("Броня", true));
    private final BooleanSetting showHpText = addSetting(new BooleanSetting("Число HP", true));

    private @Nullable LivingEntity lastTarget;
    private @Nullable LivingEntity displayTarget;
    private long lastHitNanos;
    private float openProgress;
    private float smoothHp;
    private float damageTrailHp;

    public AppleTargetHUD() {
        super("TargetHUD", "ТаргетХуд в стиле Apple Liquid Glass", Category.DISPLAY);
        instance = this;
        setEnabled(true);
    }

    public static @Nullable LivingEntity getActiveTarget() {
        AppleTargetHUD mod = instance;
        if (mod == null || !mod.isEnabled()) {
            return null;
        }
        return mod.openProgress > 0.12F ? mod.displayTarget : null;
    }

    @EventTarget
    public void onAttack(EventAttack event) {
        if (event.target() instanceof LivingEntity living && living.isAlive()) {
            lastTarget = living;
            lastHitNanos = System.nanoTime();
        }
    }

    @EventTarget
    public void onDisplay(EventDisplay event) {
        Minecraft mc = Minecraft.getInstance();
        if (AppleGlass.isHudHidden(mc) || mc.player == null) {
            return;
        }
        float dt = AppleGlass.beginFrame();
        boolean inChat = HudDragManager.isChatOpen();

        LivingEntity candidate = null;
        if (lastTarget != null) {
            boolean expired = System.nanoTime() - lastHitNanos > TARGET_TIMEOUT_NANOS;
            boolean tooFar = lastTarget.distanceTo(mc.player) > 32.0F;
            if (!expired && !tooFar && lastTarget.isAlive() && !lastTarget.isRemoved()) {
                candidate = lastTarget;
            } else {
                lastTarget = null;
            }
        }
        if (candidate == null && onLook.get() && mc.hitResult instanceof EntityHitResult ehr) {
            if (ehr.getEntity() instanceof LivingEntity living && living != mc.player && living.isAlive()) {
                candidate = living;
            }
        }

        boolean preview = candidate == null && inChat;
        if (preview) {
            candidate = mc.player;
        }

        if (candidate != null) {
            if (displayTarget != candidate) {
                displayTarget = candidate;
                smoothHp = candidate.getHealth();
                damageTrailHp = smoothHp;
            }
            openProgress = AppleGlass.lerp(openProgress, 1.0F, 11.0F, dt);
        } else {
            openProgress = AppleGlass.lerp(openProgress, 0.0F, 11.0F, dt);
            if (openProgress < 0.01F) {
                openProgress = 0.0F;
                displayTarget = null;
                return;
            }
        }

        LivingEntity target = displayTarget;
        if (target == null) {
            return;
        }

        float maxHp = Math.max(1.0F, target.getMaxHealth());
        float curHp = Math.clamp(target.getHealth(), 0.0F, maxHp);
        float absorb = Math.max(0.0F, target.getAbsorptionAmount());

        smoothHp = AppleGlass.lerp(smoothHp, curHp, 11.0F, dt);
        damageTrailHp = damageTrailHp > smoothHp
                ? AppleGlass.lerp(damageTrailHp, smoothHp, 3.8F, dt)
                : smoothHp;

        float alpha = AppleGlass.easeOutCubic(openProgress);
        float openScale = 0.96F + 0.04F * alpha;
        float userScale = scaleSetting.floatValue();

        boolean avatar = showAvatar.get();
        float cardW = avatar ? 148.0F : 122.0F;
        float cardH = 40.0F;
        float scaledW = cardW * userScale;
        float scaledH = cardH * userScale;
        float radius = AppleGlass.RADIUS_CARD;
        float defaultX = (DisplayUtil.width() - scaledW) * 0.5F;
        float defaultY = DisplayUtil.height() - 120.0F;

        GuiGraphicsExtractor graphics = event.graphics();
        float[] pos = HudDragManager.begin(graphics, "targethud", "TargetHUD", defaultX, defaultY, scaledW, scaledH, radius * userScale);
        try {
            boolean winning = (mc.player.getHealth() + mc.player.getAbsorptionAmount()) >= (curHp + absorb);
            String statusText = preview ? "Preview" : (winning ? "Win" : "Lose");
            float dist = preview ? 3.2F : target.distanceTo(mc.player);
            int armor = target.getArmorValue();

            graphics.pose().pushMatrix();
            graphics.pose().translate(pos[0] + scaledW * 0.5F, pos[1] + scaledH * 0.5F);
            graphics.pose().scale(userScale * openScale, userScale * openScale);
            graphics.pose().translate(-cardW * 0.5F, -cardH * 0.5F);
            try {
                renderCard(graphics, cardW, cardH, target, target.getName().getString(), statusText,
                        dist, armor, curHp, maxHp, absorb, smoothHp, damageTrailHp, alpha, avatar);
            } finally {
                graphics.pose().popMatrix();
            }
        } finally {
            HudDragManager.end(graphics);
        }
    }

    private void renderCard(GuiGraphicsExtractor graphics, float cardW, float cardH,
                            @Nullable LivingEntity target, String name, String statusText,
                            float dist, int armor, float curHp, float maxHp, float absorb,
                            float hpVal, float trailVal, float alpha, boolean avatar) {
        Color sync = AppleGlass.iconColor();
        AppleGlass.drawCard(graphics, 0.0F, 0.0F, cardW, cardH, AppleGlass.RADIUS_CARD, alpha, false);

        float contentX = 8.0F;
        if (avatar) {
            float headSize = 28.0F;
            float hx = 6.0F;
            float hy = (cardH - headSize) * 0.5F;
            float headRadius = AppleGlass.RADIUS_SMALL;
            if (target instanceof AbstractClientPlayer playerTarget) {
                PlayerHead.of(hx, hy, headSize)
                        .player(playerTarget)
                        .radius(headRadius)
                        .alpha(alpha)
                        .render(graphics);
            } else {
                AppleGlass.drawIconSlot(graphics, Fonts.ICONS2, AppleGlass.ICON_SWORD,
                        hx, hy, headSize, headRadius, alpha);
            }
            contentX = hx + headSize + 8.0F;
        }
        float contentW = cardW - contentX - 8.0F;

        float row1Y = 11.0F;
        boolean drawStatus = showStatus.get();
        float statusW = drawStatus ? AppleGlass.textWidth(statusText, AppleGlass.TEXT_LABEL) + 6.0F : 0.0F;
        if (drawStatus) {
            AppleGlass.drawTextRight(graphics, statusText, cardW - 8.0F, row1Y,
                    AppleGlass.TEXT_LABEL, AppleGlass.TEXT_MUTED.multiplyAlpha(alpha));
        }

        String trimmedName = AppleGlass.FONT.trim(name, AppleGlass.TEXT_TITLE, Math.max(24.0F, contentW - statusW));
        AppleGlass.drawText(graphics, trimmedName, contentX, row1Y,
                AppleGlass.TEXT_TITLE, AppleGlass.TEXT_PRIMARY.multiplyAlpha(alpha));

        float row2Y = 21.0F;
        float rx = contentX;
        if (showDistance.get()) {
            AppleGlass.drawIcon(graphics, Fonts.ICONS2, AppleGlass.ICON_PIN, rx, row2Y, sync.multiplyAlpha(alpha));
            String distStr = String.format(Locale.ROOT, "%.1fm", dist);
            AppleGlass.drawText(graphics, distStr, rx + AppleGlass.ICON_BOX + AppleGlass.GAP_INNER, row2Y,
                    AppleGlass.TEXT_LABEL, AppleGlass.TEXT_MUTED.multiplyAlpha(alpha));
            rx += AppleGlass.ICON_BOX + AppleGlass.GAP_INNER + AppleGlass.textWidth(distStr, AppleGlass.TEXT_LABEL) + 6.0F;
        }
        if (showArmor.get() && armor > 0) {
            AppleGlass.drawIcon(graphics, Fonts.ICONS2, AppleGlass.ICON_SHIELD, rx, row2Y, sync.multiplyAlpha(alpha));
            AppleGlass.drawText(graphics, String.valueOf(armor), rx + AppleGlass.ICON_BOX + AppleGlass.GAP_INNER,
                    row2Y, AppleGlass.TEXT_LABEL, AppleGlass.TEXT_MUTED.multiplyAlpha(alpha));
        }
        if (showHpText.get()) {
            String hpText = absorb > 0.05F
                    ? AppleGlass.formatHp(curHp) + " +" + AppleGlass.formatHp(absorb)
                    : AppleGlass.formatHp(curHp) + " / " + AppleGlass.formatHp(maxHp);
            AppleGlass.drawTextRight(graphics, hpText, cardW - 8.0F, row2Y,
                    AppleGlass.TEXT_LABEL, AppleGlass.TEXT_SECONDARY.multiplyAlpha(alpha));
        }

        float barY = 29.0F;
        float barH = AppleGlass.BAR_HEIGHT;
        float barR = barH * 0.5F;
        float trailRatio = Math.clamp(trailVal / maxHp, 0.0F, 1.0F);
        float hpRatio = Math.clamp(hpVal / maxHp, 0.0F, 1.0F);

        Render2DUtils.drawRoundedRect(graphics, contentX, barY, contentW, barH, barR,
                AppleGlass.TRACK_BG.multiplyAlpha(alpha));
        if (trailRatio > hpRatio + 0.005F) {
            Render2DUtils.drawRoundedRect(graphics, contentX, barY, contentW * trailRatio, barH, barR,
                    Color.rgba(255, 255, 255, 68).multiplyAlpha(alpha));
        }
        if (hpRatio > 0.01F) {
            Render2DUtils.drawRoundedRect(graphics, contentX, barY, contentW * hpRatio, barH, barR,
                    sync.multiplyAlpha(alpha));
        }
    }

    @Override
    public float previewHeight() {
        return 48.0F;
    }

    @Override
    public void renderPreview(GuiGraphicsExtractor graphics, float x, float y, float width, float height, float alpha, float dt) {
        Minecraft mc = Minecraft.getInstance();
        boolean avatar = showAvatar.get();
        float cardW = avatar ? 148.0F : 122.0F;
        float cardH = 40.0F;
        String name = mc.player != null ? mc.player.getName().getString() : "Player";
        HudPreviewable.withCenteredScale(graphics, x, y, width, height, cardW, cardH, 5.0F, 0.92F, () ->
                renderCard(graphics, cardW, cardH, mc.player, name, "Win", 3.2F, 12,
                        16.0F, 20.0F, 0.0F, 16.0F, 16.0F, alpha, avatar));
    }
}
