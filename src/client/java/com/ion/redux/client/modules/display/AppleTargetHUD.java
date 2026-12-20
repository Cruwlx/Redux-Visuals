package com.ion.redux.client.modules.display;

import com.ion.redux.client.core.event.EventTarget;
import com.ion.redux.client.core.event.impl.EventAttack;
import com.ion.redux.client.core.event.impl.EventDisplay;
import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.settings.BooleanSetting;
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

public class AppleTargetHUD extends Module {
    private static final long TARGET_TIMEOUT_NANOS = 4_000_000_000L;
    private static volatile @Nullable AppleTargetHUD instance;

    private final BooleanSetting onLook = addSetting(new BooleanSetting("При наведении", true));
    private final BooleanSetting strongFrost = addSetting(new BooleanSetting("Сильный блюр", false));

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
        float scale = 0.96F + 0.04F * alpha;

        float cardW = 148.0F;
        float cardH = 40.0F;
        float radius = AppleGlass.RADIUS_CARD;
        float defaultX = (DisplayUtil.width() - cardW) * 0.5F;
        float defaultY = DisplayUtil.height() - 120.0F;

        GuiGraphicsExtractor graphics = event.graphics();
        float[] pos = HudDragManager.begin(graphics, "targethud", "TargetHUD", defaultX, defaultY, cardW, cardH, radius);
        try {
            float x = pos[0];
            float y = pos[1];
            float cx = x + cardW * 0.5F;
            float cy = y + cardH * 0.5F;
            Color sync = AppleGlass.iconColor();

            graphics.pose().pushMatrix();
            graphics.pose().translate(cx, cy);
            graphics.pose().scale(scale, scale);
            graphics.pose().translate(-cx, -cy);
            try {
                AppleGlass.drawCard(graphics, x, y, cardW, cardH, radius, alpha, strongFrost.get());

                float headSize = 28.0F;
                float hx = x + 6.0F;
                float hy = y + (cardH - headSize) * 0.5F;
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
                Render2DUtils.drawRoundedOutline(graphics, hx, hy, headSize, headSize, headRadius, 0.5F,
                        AppleGlass.HAIRLINE.multiplyAlpha(alpha));

                float contentX = hx + headSize + 8.0F;
                float contentW = x + cardW - contentX - 8.0F;

                float row1Y = y + 11.0F;
                boolean winning = (mc.player.getHealth() + mc.player.getAbsorptionAmount()) >= (curHp + absorb);
                String statusText = preview ? "Preview" : (winning ? "Win" : "Lose");
                float statusW = AppleGlass.textWidth(statusText, AppleGlass.TEXT_LABEL);
                AppleGlass.drawTextRight(graphics, statusText, x + cardW - 8.0F, row1Y,
                        AppleGlass.TEXT_LABEL, AppleGlass.TEXT_MUTED.multiplyAlpha(alpha));

                String trimmedName = AppleGlass.FONT.trim(target.getName().getString(), AppleGlass.TEXT_TITLE,
                        Math.max(24.0F, contentW - statusW - 6.0F));
                AppleGlass.drawText(graphics, trimmedName, contentX, row1Y,
                        AppleGlass.TEXT_TITLE, AppleGlass.TEXT_PRIMARY.multiplyAlpha(alpha));

                float row2Y = y + 21.0F;
                float dist = preview ? 3.2F : target.distanceTo(mc.player);
                AppleGlass.drawIcon(graphics, Fonts.ICONS2, AppleGlass.ICON_PIN, contentX, row2Y,
                        sync.multiplyAlpha(alpha));
                String distStr = String.format(Locale.ROOT, "%.1fm", dist);
                AppleGlass.drawText(graphics, distStr, contentX + AppleGlass.ICON_BOX + AppleGlass.GAP_INNER, row2Y,
                        AppleGlass.TEXT_LABEL, AppleGlass.TEXT_MUTED.multiplyAlpha(alpha));

                int armor = target.getArmorValue();
                if (armor > 0) {
                    float ax = contentX + AppleGlass.ICON_BOX + AppleGlass.GAP_INNER + AppleGlass.textWidth(distStr, AppleGlass.TEXT_LABEL) + 6.0F;
                    AppleGlass.drawIcon(graphics, Fonts.ICONS2, AppleGlass.ICON_SHIELD, ax, row2Y,
                            sync.multiplyAlpha(alpha));
                    AppleGlass.drawText(graphics, String.valueOf(armor), ax + AppleGlass.ICON_BOX + AppleGlass.GAP_INNER,
                            row2Y, AppleGlass.TEXT_LABEL, AppleGlass.TEXT_MUTED.multiplyAlpha(alpha));
                }

                String hpText = absorb > 0.05F
                        ? AppleGlass.formatHp(curHp) + " +" + AppleGlass.formatHp(absorb)
                        : AppleGlass.formatHp(curHp) + " / " + AppleGlass.formatHp(maxHp);
                AppleGlass.drawTextRight(graphics, hpText, x + cardW - 8.0F, row2Y,
                        AppleGlass.TEXT_LABEL, AppleGlass.TEXT_SECONDARY.multiplyAlpha(alpha));

                float barY = y + 29.0F;
                float barH = AppleGlass.BAR_HEIGHT;
                float barR = barH * 0.5F;
                float trailRatio = Math.clamp(damageTrailHp / maxHp, 0.0F, 1.0F);
                float hpRatio = Math.clamp(smoothHp / maxHp, 0.0F, 1.0F);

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
            } finally {
                graphics.pose().popMatrix();
            }
        } finally {
            HudDragManager.end(graphics);
        }
    }
}
