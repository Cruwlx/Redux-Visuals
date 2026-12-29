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
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public class AppleTargetHUD extends Module implements HudPreviewable {
    public static final String STYLE_CLASSIC = "Классик";
    public static final String STYLE_RING = "Кольцо";
    public static final String STYLE_COMPACT = "Компакт";

    // Toned semantic colors (unslop dark ramp)
    private static final Color COLOR_WIN = Color.rgb(76, 195, 138);
    private static final Color COLOR_LOSE = Color.rgb(229, 72, 77);
    private static final Color COLOR_ABSORB = Color.rgb(222, 184, 92);

    private static final long TARGET_TIMEOUT_NANOS = 4_000_000_000L;
    private static final float MAX_TARGET_DISTANCE = 16.0F;
    private static volatile @Nullable AppleTargetHUD instance;

    private final SliderSetting scaleSetting = addSetting(new SliderSetting("Размер", 1.0F, 0.7F, 1.5F, 0.05F));
    private final BooleanSetting onLook = addSetting(new BooleanSetting("При наведении", true));
    private final BooleanSetting showAvatar = addSetting(new BooleanSetting("Аватар", true));
    private final BooleanSetting showStatus = addSetting(new BooleanSetting("Статус Win/Lose", false));
    private final BooleanSetting showDistance = addSetting(new BooleanSetting("Дистанция", false));
    private final BooleanSetting showArmor = addSetting(new BooleanSetting("Броня", true));
    private final BooleanSetting showHpText = addSetting(new BooleanSetting("Число HP", true));

    private @Nullable LivingEntity lastTarget;
    private @Nullable LivingEntity displayTarget;
    private long lastHitNanos;
    private float openProgress;
    private float smoothHp;
    private float damageTrailHp;
    private final List<HpParticle> hpParticles = new ArrayList<>();
    private float particleClock;
    private float nextParticle;

    private record HpParticle(float origin, float xVelocity, float yVelocity, float radius,
                              float born, float lifetime) {}


    private record TargetSnapshot(
            @Nullable LivingEntity entity, String name, String statusText,
            boolean preview, boolean winning,
            float dist, int armor, float curHp, float maxHp, float absorb,
            float hpVal, float trailVal, float hurtFlash, float alpha, boolean avatar
    ) {}

    public AppleTargetHUD() {
        super("TargetHUD", "ТаргетХуд в стиле Apple Liquid Glass", Category.INTERFACE);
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
        Minecraft mc = Minecraft.getInstance();
        if (event.target() instanceof LivingEntity living && living.isAlive()
                && !living.isInvisible() && hasLineOfSight(mc, living)) {
            lastTarget = living;
            lastHitNanos = System.nanoTime();
        }
    }

    private static boolean hasLineOfSight(Minecraft mc, LivingEntity target) {
        if (mc.player == null || mc.level == null) {
            return false;
        }
        Vec3 from = mc.player.getEyePosition();
        Vec3 to = target.position().add(0.0, target.getBbHeight() * 0.5, 0.0);
        BlockHitResult hit = mc.level.clip(new ClipContext(
                from,
                to,
                ClipContext.Block.OUTLINE,
                ClipContext.Fluid.NONE,
                mc.player
        ));
        return hit.getType() == HitResult.Type.MISS;
    }

    @EventTarget
    public void onDisplay(EventDisplay event) {
        Minecraft mc = Minecraft.getInstance();
        if (AppleGlass.isHudHidden(mc) || mc.player == null) {
            return;
        }
        float dt = AppleGlass.beginFrame();
        particleClock += dt;
        hpParticles.removeIf(particle -> particleClock - particle.born() >= particle.lifetime());
        boolean inChat = HudDragManager.isChatOpen();

        LivingEntity candidate = null;
        if (lastTarget != null) {
            boolean expired = System.nanoTime() - lastHitNanos > TARGET_TIMEOUT_NANOS;
            boolean tooFar = lastTarget.distanceTo(mc.player) > MAX_TARGET_DISTANCE;
            boolean hidden = lastTarget.isInvisible() || !hasLineOfSight(mc, lastTarget);
            if (!expired && !tooFar && !hidden && lastTarget.isAlive() && !lastTarget.isRemoved()) {
                candidate = lastTarget;
            } else {
                lastTarget = null;
            }
        }
        if (candidate == null && onLook.get() && mc.hitResult instanceof EntityHitResult ehr) {
            if (ehr.getEntity() instanceof LivingEntity living && living != mc.player
                    && living.isAlive() && !living.isInvisible()) {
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
                hpParticles.clear();
                nextParticle = particleClock;
            }
            openProgress = AppleGlass.lerp(openProgress, 1.0F, 11.0F, dt);
        } else {
            if (displayTarget != null && displayTarget != mc.player
                    && (displayTarget.isInvisible()
                    || displayTarget.isRemoved() || !hasLineOfSight(mc, displayTarget))) {
                openProgress = 0.0F;
                displayTarget = null;
                return;
            }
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

        float previousHp = smoothHp;
        smoothHp = AppleGlass.lerp(smoothHp, curHp, 11.0F, dt);
        if (!preview && previousHp - smoothHp > 0.015F && particleClock >= nextParticle) {
            var random = ThreadLocalRandom.current();
            nextParticle = particleClock + 0.022F;
            float start = Math.clamp(smoothHp / maxHp, 0, 1);
            float end = Math.clamp(previousHp / maxHp, start, 1);
            for (int i = 0; i < 3 && hpParticles.size() < 60; i++) {
                hpParticles.add(new HpParticle(start + random.nextFloat() * (end - start),
                        random.nextFloat(4, 20), random.nextFloat(-13, 4), random.nextFloat(0.35F, 1.25F),
                        particleClock, random.nextFloat(0.22F, 0.48F)));
            }
        }
        damageTrailHp = damageTrailHp > smoothHp
                ? AppleGlass.lerp(damageTrailHp, smoothHp, 3.8F, dt)
                : smoothHp;

        float alpha = AppleGlass.easeOutCubic(openProgress);
        float openScale = 0.96F + 0.04F * alpha;
        float userScale = scaleSetting.floatValue() * AppleGlass.hudScale();
        boolean avatar = showAvatar.get();
        String style = STYLE_CLASSIC;

        float[] size = computeCardSize(style, avatar);
        float cardW = size[0];
        float cardH = size[1];
        float scaledW = cardW * userScale;
        float scaledH = cardH * userScale;
        float radius = cardRadius(style);
        float defaultX = (DisplayUtil.width() - scaledW) * 0.5F;
        float defaultY = (DisplayUtil.height() - scaledH) * .5f;

        GuiGraphicsExtractor graphics = event.graphics();
        float[] pos = HudDragManager.begin(graphics, "targethud", "TargetHUD", defaultX, defaultY, scaledW, scaledH, radius * userScale);
        try {
            boolean winning = (mc.player.getHealth() + mc.player.getAbsorptionAmount()) >= (curHp + absorb);
            String statusText = preview ? "Preview" : (winning ? "Win" : "Lose");
            float dist = preview ? 3.2F : target.distanceTo(mc.player);
            int armor = target.getArmorValue();
            float hurtFlash = preview ? 0.0F : Math.clamp(target.hurtTime / 10.0F, 0.0F, 1.0F) * 0.35F;

            TargetSnapshot snap = new TargetSnapshot(
                    target, target.getName().getString(), statusText,
                    preview, winning, dist, armor, curHp, maxHp, absorb,
                    smoothHp, damageTrailHp, hurtFlash, alpha, avatar
            );

            graphics.pose().pushMatrix();
            graphics.pose().translate(pos[0] + scaledW * 0.5F, pos[1] + scaledH * 0.5F);
            graphics.pose().scale(userScale * openScale, userScale * openScale);
            graphics.pose().translate(-cardW * 0.5F, -cardH * 0.5F);
            try {
                renderStyle(graphics, style, cardW, cardH, snap);
            } finally {
                graphics.pose().popMatrix();
            }
        } finally {
            HudDragManager.end(graphics);
        }
    }

    private static float[] computeCardSize(String style, boolean avatar) {
        return switch (style) {
            case STYLE_RING -> new float[]{avatar ? 152.0F : 122.0F, 44.0F};
            case STYLE_COMPACT -> new float[]{avatar ? 136.0F : 112.0F, 28.0F};
            default -> new float[]{avatar ? 111f : 84f, 33f};
        };
    }

    private static float cardRadius(String style) {
        return switch (style) {
            case STYLE_RING -> AppleGlass.RADIUS_CARD;
            case STYLE_COMPACT -> AppleGlass.RADIUS_CONTROL;
            default -> 5.5F;
        };
    }

    private void renderStyle(GuiGraphicsExtractor graphics, String style, float cardW, float cardH, TargetSnapshot s) {
        switch (style) {
            case STYLE_RING -> renderRing(graphics, cardW, cardH, s);
            case STYLE_COMPACT -> renderCompact(graphics, cardW, cardH, s);
            default -> renderClassic(graphics, cardW, cardH, s);
        }
    }

    private static Color statusColor(TargetSnapshot s) {
        if (s.preview()) {
            return AppleGlass.textMuted();
        }
        return s.winning() ? COLOR_WIN : COLOR_LOSE;
    }

    private static void drawAvatar(GuiGraphicsExtractor graphics, @Nullable LivingEntity target,
                                   float hx, float hy, float size, float radius, boolean circle,
                                   float hurtFlash, float alpha) {
        if (target instanceof AbstractClientPlayer playerTarget) {
            PlayerHead head = PlayerHead.of(hx, hy, size).player(playerTarget).alpha(alpha);
            if (circle) {
                head.circle();
            } else {
                head.radius(radius);
            }
            if (hurtFlash > 0.01F) {
                head.mix(COLOR_LOSE, hurtFlash);
            }
            head.render(graphics);
        } else {
            AppleGlass.drawIconSlot(graphics, Fonts.ICONS2, AppleGlass.ICON_SWORD,
                    hx, hy, size, circle ? size * 0.5F : radius, alpha);
        }
    }

    private static String formatHpPair(TargetSnapshot s) {
        if (s.absorb() > 0.05F) {
            return AppleGlass.formatHp(s.curHp()) + " +" + AppleGlass.formatHp(s.absorb());
        }
        return AppleGlass.formatHp(s.curHp()) + " / " + AppleGlass.formatHp(s.maxHp());
    }

    // --- 0. Classic (original 148x40 Apple Liquid Glass card) ---

    private void drawDamageParticles(GuiGraphicsExtractor graphics, TargetSnapshot s, Color accent,
                                     float x, float y, float width, float ringRadius) {
        if (s.preview() || s.entity() != displayTarget) return;
        for (HpParticle particle : hpParticles) {
            float age = particleClock - particle.born();
            float fade = 1 - age / particle.lifetime();
            float opacity = fade * fade * s.alpha();
            float px = x + particle.origin() * width;
            float py = y;
            if (ringRadius > 0) {
                double angle = (particle.origin() - 0.25) * Math.TAU;
                px += Math.cos(angle) * ringRadius;
                py += Math.sin(angle) * ringRadius;
            }
            px += particle.xVelocity() * age;
            py += particle.yVelocity() * age - 12 * age * age;
            float size = particle.radius() * (0.65F + fade * 0.35F);
            Render2DUtils.drawCircle(graphics, px, py, size * 2.8F, accent.multiplyAlpha(opacity * 0.18F));
            Render2DUtils.drawCircle(graphics, px, py, size * 1.7F, accent.multiplyAlpha(opacity * 0.36F));
            Render2DUtils.drawCircle(graphics, px, py, size, accent.lerp(Color.WHITE, 0.68F).multiplyAlpha(opacity));
        }
    }

    private void renderClassic(GuiGraphicsExtractor g, float cardW, float cardH, TargetSnapshot s) {
        float a = s.alpha();
        Color accent = AppleGlass.iconColor();
        AppleGlass.drawCard(g, 0, 0, cardW, cardH, 5.5f, a, false);
        if (s.avatar()) drawAvatar(g, s.entity(), 5.5f, 4.5f, 24, 3.5f, false, s.hurtFlash(), a);
        float x = s.avatar() ? 35 : 5.5f;
        float right = cardW - 5.5f;
        float available = right - x;
        if (showHpText.get()) {
            String hp = String.format(Locale.ROOT, "%.1f", s.curHp() + s.absorb());
            float heartX = right - AppleGlass.textWidth(hp, 6.5f) - 6;
            com.ion.redux.client.gui.DesignIcon.HEART.draw(g, heartX, 9, 6.5f, accent.multiplyAlpha(a));
            AppleGlass.drawTextRight(g, hp, right, 9, 6.5f, AppleGlass.textPrimary().multiplyAlpha(a));
            available = heartX - x - 6;
        }
        AppleGlass.drawText(g, AppleGlass.FONT.trim(s.name(), 6.5f, available), x, 9, 6.5f, AppleGlass.textPrimary().multiplyAlpha(a));
        String extra = (showDistance.get() ? Math.round(s.dist()) + "m " : "") + (showStatus.get() ? s.statusText() : "");
        boolean armorVisible = showArmor.get() && s.entity() != null && a > .15f;
        float statusWidth = Math.max(0, right - x - (armorVisible ? 36 : 0));
        if (!extra.isBlank() && statusWidth > 0) {
            AppleGlass.drawTextRight(g, AppleGlass.FONT.trim(extra.strip(), 5.5f, statusWidth),
                    right, 19.5f, 5.5f, AppleGlass.textSecondary().multiplyAlpha(a));
        }
        AppleGlass.drawProgressBar(g, x, 26, right - x, 2, s.hpVal() / Math.max(1, s.maxHp()), accent, a);
        drawDamageParticles(g, s, accent, x, 27, right - x, 0);
        if (armorVisible) {
            Render2DUtils.nextStratum(g);
            AppleGlass.drawEquipment(g, s.entity(), x, 19.5f, 7);
        }
    }

    // --- 1. Ring (circular avatar framed by radial HP arc gauge) ---

    private void renderRing(GuiGraphicsExtractor graphics, float cardW, float cardH, TargetSnapshot s) {
        Color sync = AppleGlass.iconColor();
        Color stColor = statusColor(s);
        AppleGlass.drawCard(graphics, 0.0F, 0.0F, cardW, cardH, AppleGlass.RADIUS_CARD, s.alpha(), true);

        float hpRatio = Math.clamp(s.hpVal() / s.maxHp(), 0.0F, 1.0F);
        float trailRatio = Math.clamp(s.trailVal() / s.maxHp(), 0.0F, 1.0F);

        float ringCx = 22.0F;
        float ringCy = cardH * 0.5F;
        float ringR = 14.5F;
        float contentX;

        if (s.avatar()) {
            Render2DUtils.arc(ringCx, ringCy, ringR)
                    .thickness(2.2F)
                    .progress(1.0F)
                    .startAngle(-90.0F)
                    .roundCap(false)
                    .color(com.ion.redux.client.clickgui.GuiTheme.trackBg().multiplyAlpha(s.alpha()))
                    .render(graphics);
            if (trailRatio > hpRatio + 0.005F) {
                Render2DUtils.arc(ringCx, ringCy, ringR)
                        .thickness(2.2F)
                        .progress(trailRatio)
                        .startAngle(-90.0F)
                        .roundCap(true)
                        .color(Color.rgba(255, 255, 255, 72).multiplyAlpha(s.alpha()))
                        .render(graphics);
            }
            if (hpRatio > 0.01F) {
                Render2DUtils.arc(ringCx, ringCy, ringR)
                        .thickness(2.2F)
                        .progress(hpRatio)
                        .startAngle(-90.0F)
                        .roundCap(true)
                        .color(sync.multiplyAlpha(s.alpha()))
                        .render(graphics);
            }
            drawDamageParticles(graphics, s, sync, ringCx, ringCy, 0, ringR);
            float headSize = 22.0F;
            drawAvatar(graphics, s.entity(), ringCx - headSize * 0.5F, ringCy - headSize * 0.5F,
                    headSize, headSize * 0.5F, true, s.hurtFlash(), s.alpha());
            contentX = 44.0F;
        } else {
            // Compact arc badge for HP percentage when avatar is hidden
            contentX = 8.0F;
        }

        float contentW = cardW - contentX - 8.0F;
        float hasAbsorb = s.absorb() > 0.05F ? 1.0F : 0.0F;
        float row1Y = hasAbsorb > 0.5F ? 12.0F : 16.0F;
        float row2Y = hasAbsorb > 0.5F ? 23.0F : 28.0F;

        boolean drawStatus = showStatus.get();
        float statusW = drawStatus ? AppleGlass.textWidth(s.statusText(), AppleGlass.TEXT_LABEL) + 10.0F : 0.0F;
        if (drawStatus) {
            float sx = cardW - 8.0F;
            AppleGlass.drawTextRight(graphics, s.statusText(), sx, row1Y,
                    AppleGlass.TEXT_LABEL, stColor.multiplyAlpha(s.alpha()));
            float dotX = sx - AppleGlass.textWidth(s.statusText(), AppleGlass.TEXT_LABEL) - 5.0F;
            Render2DUtils.drawCircle(graphics, dotX, row1Y, 1.5F, stColor.multiplyAlpha(s.alpha()));
        }

        String trimmedName = AppleGlass.FONT.trim(s.name(), AppleGlass.TEXT_TITLE, Math.max(24.0F, contentW - statusW));
        AppleGlass.drawText(graphics, trimmedName, contentX, row1Y,
                AppleGlass.TEXT_TITLE, AppleGlass.textPrimary().multiplyAlpha(s.alpha()));

        float rx = contentX;
        if (showDistance.get()) {
            AppleGlass.drawIcon(graphics, Fonts.ICONS2, AppleGlass.ICON_PIN, rx, row2Y, AppleGlass.textMuted().multiplyAlpha(s.alpha()));
            String distStr = String.format(Locale.ROOT, "%.1fm", s.dist());
            AppleGlass.drawText(graphics, distStr, rx + AppleGlass.ICON_BOX + AppleGlass.GAP_INNER, row2Y,
                    AppleGlass.TEXT_LABEL, AppleGlass.textMuted().multiplyAlpha(s.alpha()));
            rx += AppleGlass.ICON_BOX + AppleGlass.GAP_INNER + AppleGlass.textWidth(distStr, AppleGlass.TEXT_LABEL) + 6.0F;
        }
        if (showArmor.get() && s.armor() > 0) {
            AppleGlass.drawIcon(graphics, Fonts.ICONS2, AppleGlass.ICON_SHIELD, rx, row2Y, AppleGlass.textMuted().multiplyAlpha(s.alpha()));
            AppleGlass.drawText(graphics, String.valueOf(s.armor()), rx + AppleGlass.ICON_BOX + AppleGlass.GAP_INNER,
                    row2Y, AppleGlass.TEXT_LABEL, AppleGlass.textMuted().multiplyAlpha(s.alpha()));
        }
        if (showHpText.get()) {
            String hpStr = s.avatar() ? formatHpPair(s) : Math.round(hpRatio * 100.0F) + "%";
            AppleGlass.drawTextRight(graphics, hpStr, cardW - 8.0F, row2Y,
                    AppleGlass.TEXT_LABEL, AppleGlass.textPrimary().multiplyAlpha(s.alpha()));
        }

        if (hasAbsorb > 0.5F && s.avatar()) {
            float absorbRatio = Math.clamp(s.absorb() / 20.0F, 0.0F, 1.0F);
            AppleGlass.drawProgressBar(graphics, contentX, 32.0F, contentW, 3.0F, absorbRatio, COLOR_ABSORB, s.alpha());
        } else if (!s.avatar()) {
            AppleGlass.drawProgressBar(graphics, contentX, 34.0F, contentW, 3.0F, hpRatio, sync, s.alpha());
            drawDamageParticles(graphics, s, sync, contentX, 35.5F, contentW, 0);
        }
    }

    // --- 2. Compact (tight 28px horizontal combat strip) ---

    private void renderCompact(GuiGraphicsExtractor graphics, float cardW, float cardH, TargetSnapshot s) {
        Color sync = AppleGlass.iconColor();
        Color stColor = statusColor(s);
        AppleGlass.drawCard(graphics, 0.0F, 0.0F, cardW, cardH, AppleGlass.RADIUS_CONTROL, s.alpha(), false);

        float contentX = 8.0F;
        if (s.avatar()) {
            float headSize = 20.0F;
            drawAvatar(graphics, s.entity(), 4.0F, 4.0F, headSize, 4.0F, false, s.hurtFlash(), s.alpha());
            contentX = 28.0F;
        }

        String hpStr = AppleGlass.formatHp(s.curHp());
        float rightReserved = showHpText.get() ? AppleGlass.textWidth(hpStr, AppleGlass.TEXT_TITLE) + 8.0F : 0.0F;
        if (showStatus.get()) {
            rightReserved += 7.0F;
        }
        float barW = cardW - contentX - rightReserved - 8.0F;
        barW = Math.max(36.0F, barW);

        String trimmedName = AppleGlass.FONT.trim(s.name(), AppleGlass.TEXT_BODY, barW);
        AppleGlass.drawText(graphics, trimmedName, contentX, 9.5F,
                AppleGlass.TEXT_BODY, AppleGlass.textPrimary().multiplyAlpha(s.alpha()));

        float barY = 19.0F;
        float barH = 3.0F;
        float hpRatio = Math.clamp(s.hpVal() / s.maxHp(), 0.0F, 1.0F);
        float trailRatio = Math.clamp(s.trailVal() / s.maxHp(), 0.0F, 1.0F);
        Render2DUtils.drawRoundedRect(graphics, contentX, barY, barW, barH, 1.5F,
                com.ion.redux.client.clickgui.GuiTheme.trackBg().multiplyAlpha(s.alpha()));
        if (trailRatio > hpRatio + 0.005F) {
            Render2DUtils.drawRoundedRect(graphics, contentX, barY, barW * trailRatio, barH, 1.5F,
                    Color.rgba(255, 255, 255, 68).multiplyAlpha(s.alpha()));
        }
        if (hpRatio > 0.01F) {
            Render2DUtils.drawRoundedRect(graphics, contentX, barY, barW * hpRatio, barH, 1.5F,
                    sync.multiplyAlpha(s.alpha()));
        }

        drawDamageParticles(graphics, s, sync, contentX, barY + barH * 0.5F, barW, 0);
        float rx = cardW - 8.0F;
        if (showStatus.get()) {
            Render2DUtils.drawCircle(graphics, rx - 2.0F, cardH * 0.5F, 2.0F, stColor.multiplyAlpha(s.alpha()));
            rx -= 8.0F;
        }
        if (showHpText.get()) {
            AppleGlass.drawTextRight(graphics, hpStr, rx, cardH * 0.5F,
                    AppleGlass.TEXT_TITLE, AppleGlass.textPrimary().multiplyAlpha(s.alpha()));
        }
    }

    @Override
    public float previewHeight() {
        return 52.0F;
    }

    @Override
    public void renderPreview(GuiGraphicsExtractor graphics, float x, float y, float width, float height, float alpha, float dt) {
        Minecraft mc = Minecraft.getInstance();
        boolean avatar = showAvatar.get();
        String style = STYLE_CLASSIC;
        float[] size = computeCardSize(style, avatar);
        float cardW = size[0];
        float cardH = size[1];
        String name = mc.player != null ? mc.player.getName().getString() : "Player";
        TargetSnapshot sample = new TargetSnapshot(
                mc.player, name, "Win",
                false, true, 3.2F, 12,
                16.0F, 20.0F, 0.0F, 16.0F, 18.2F, 0.0F, alpha, avatar
        );
        HudPreviewable.withCenteredScale(graphics, x, y, width, height, cardW, cardH, 5.0F, 0.92F, () ->
                renderStyle(graphics, style, cardW, cardH, sample));
    }
}
