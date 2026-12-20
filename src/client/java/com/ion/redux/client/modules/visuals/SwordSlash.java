package com.ion.redux.client.modules.visuals;

import com.ion.redux.client.clickgui.GuiTheme;
import com.ion.redux.client.core.event.EventTarget;
import com.ion.redux.client.core.event.impl.EventAttack;
import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.settings.BooleanSetting;
import com.ion.redux.client.modules.settings.ColorSetting;
import com.ion.redux.client.modules.settings.ModeSetting;
import com.ion.redux.client.modules.settings.SliderSetting;
import com.ion.redux.client.render.color.Color;
import com.ion.redux.client.render.color.ColorMath;
import com.ion.redux.client.render.slash.SwordSlashNeonRenderer;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.InputStream;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MaceItem;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

public class SwordSlash extends Module {
    private static final String TRIGGER_HIT = "Удар";
    private static final String TRIGGER_SWING = "Удар и взмах";

    private static final float HH_TRANS_X = 1.13F / 16.0F;
    private static final float HH_TRANS_Y = 3.20F / 16.0F;
    private static final float HH_TRANS_Z = 1.13F / 16.0F;
    private static final float HH_SCALE = 0.68F;
    private static final float DEG_TO_RAD = (float) (Math.PI / 180.0);

    private static final TipData DEFAULT_TIP = new TipData(
            14.5F / 16.0F, 1.5F / 16.0F,
            0.7071F, -0.7071F
    );

    private static volatile @Nullable SwordSlash instance;

    private final ModeSetting style = addSetting(new ModeSetting(
            "Стиль",
            "Градиент",
            List.of("Градиент", "Моно", "Радуга")
    ));
    private final ColorSetting color = addSetting(new ColorSetting("Цвет", Color.rgb(127, 147, 255)));
    private final ModeSetting trigger = addSetting(new ModeSetting(
            "Триггер",
            TRIGGER_SWING,
            List.of(TRIGGER_HIT, TRIGGER_SWING)
    ));
    private final BooleanSetting onlySwords = addSetting(new BooleanSetting("Только мечи", true));
    private final SliderSetting trailTime = addSetting(new SliderSetting("Длина следа", 0.34F, 0.14F, 0.75F, 0.02F, "с"));
    private final SliderSetting width = addSetting(new SliderSetting("Ширина", 0.12F, 0.04F, 0.30F, 0.01F));
    private final SliderSetting opacity = addSetting(new SliderSetting("Прозрачность", 0.85F, 0.00F, 1.00F, 0.05F));
    private final SliderSetting blurStrength = addSetting(new SliderSetting("Сила блюра", 0.90F, 0.00F, 2.00F, 0.05F));
    private final SliderSetting outlineWidth = addSetting(new SliderSetting("Толщина обводки", 1.90F, 0.75F, 4.00F, 0.25F));
    private final SliderSetting bloomStrength = addSetting(new SliderSetting("Bloom", 1.25F, 0.00F, 2.00F, 0.05F));

    private final Map<Identifier, TipData> tipCache = new HashMap<>();
    private final Deque<TrailSample> samples = new ArrayDeque<>();
    private final Vector3f scratchTip = new Vector3f();
    private final Vector3f scratchInner = new Vector3f();
    private final Quaternionf scratchQuat = new Quaternionf();
    private final Matrix4f scratchMat = new Matrix4f();

    private long recordUntilNanos;
    private long lastFrameNanos;
    private boolean hadTipLastFrame;
    private float lastTipX, lastTipY, lastTipZ;
    private float lastInX, lastInY, lastInZ;

    public SwordSlash() {
        super("SwordSlash", "Неоновый след за верхушкой меча по его текстуре", Category.EFFECTS);
        instance = this;
    }

    public static @Nullable SwordSlash getInstance() {
        return instance;
    }

    public static boolean isActive() {
        SwordSlash mod = instance;
        return mod != null && mod.isEnabled();
    }

    @Override
    protected void onEnable() {
        tipCache.clear();
        samples.clear();
        hadTipLastFrame = false;
        recordUntilNanos = 0L;
        lastFrameNanos = System.nanoTime();
    }

    @Override
    protected void onDisable() {
        samples.clear();
        hadTipLastFrame = false;
        recordUntilNanos = 0L;
    }

    @EventTarget
    public void onAttack(EventAttack event) {
        armRecording();
    }

    public static void onPlayerSwing() {
        SwordSlash mod = instance;
        if (mod == null || !mod.isEnabled() || !mod.trigger.is(TRIGGER_SWING)) {
            return;
        }
        mod.armRecording();
    }

    private void armRecording() {
        long now = System.nanoTime();
        long dur = Math.round(trailTime.floatValue() * 1_150_000_000.0);
        recordUntilNanos = Math.max(recordUntilNanos, now + dur);
    }

    public static void captureWeaponTip(
            InteractionHand hand,
            HumanoidArm arm,
            ItemStack item,
            Matrix4f itemPoseMatrix
    ) {
        SwordSlash mod = instance;
        if (mod == null || !mod.isEnabled() || hand != InteractionHand.MAIN_HAND) {
            return;
        }
        if (!mod.isValidWeapon(item)) {
            mod.hadTipLastFrame = false;
            return;
        }

        long now = System.nanoTime();
        boolean recording = now <= mod.recordUntilNanos;
        TipData tip = mod.resolveTip(item);
        boolean leftHand = arm == HumanoidArm.LEFT;

        float tipLx = tip.u - 0.5F;
        float tipLy = 0.5F - tip.v;
        float ribbonW = mod.width.floatValue();
        float inLx = tipLx - tip.dirU * ribbonW;
        float inLy = tipLy + tip.dirV * ribbonW;

        mod.scratchTip.set(tipLx, tipLy, 0.0F);
        mod.scratchInner.set(inLx, inLy, 0.0F);

        float tx = leftHand ? -HH_TRANS_X : HH_TRANS_X;
        float ry = (leftHand ? 90.0F : -90.0F) * DEG_TO_RAD;
        float rz = (leftHand ? -25.0F : 25.0F) * DEG_TO_RAD;
        mod.scratchQuat.identity().rotationXYZ(0.0F, ry, rz);

        mod.scratchTip.mul(HH_SCALE).rotate(mod.scratchQuat).add(tx, HH_TRANS_Y, HH_TRANS_Z);
        mod.scratchInner.mul(HH_SCALE).rotate(mod.scratchQuat).add(tx, HH_TRANS_Y, HH_TRANS_Z);

        mod.scratchMat.set(SwordSlashNeonRenderer.activeViewRotation()).mul(itemPoseMatrix);
        mod.scratchTip.mulPosition(mod.scratchMat);
        mod.scratchInner.mulPosition(mod.scratchMat);

        if (recording) {
            if (!mod.hadTipLastFrame || distSq(
                    mod.scratchTip.x, mod.scratchTip.y, mod.scratchTip.z,
                    mod.lastTipX, mod.lastTipY, mod.lastTipZ
            ) > 0.00018F) {
                if (mod.samples.size() >= 64) {
                    mod.samples.removeFirst();
                }
                mod.samples.addLast(new TrailSample(
                        mod.scratchTip.x, mod.scratchTip.y, mod.scratchTip.z,
                        mod.scratchInner.x, mod.scratchInner.y, mod.scratchInner.z,
                        now
                ));
                mod.lastTipX = mod.scratchTip.x;
                mod.lastTipY = mod.scratchTip.y;
                mod.lastTipZ = mod.scratchTip.z;
                mod.lastInX = mod.scratchInner.x;
                mod.lastInY = mod.scratchInner.y;
                mod.lastInZ = mod.scratchInner.z;
                mod.hadTipLastFrame = true;
            }
        } else {
            mod.hadTipLastFrame = false;
        }
    }

    public void buildRibbonGeometry() {
        long now = System.nanoTime();
        lastFrameNanos = now;
        long lifeNanos = Math.max(100_000_000L, Math.round(trailTime.floatValue() * 1_000_000_000.0));

        Iterator<TrailSample> it = samples.iterator();
        while (it.hasNext()) {
            if (now - it.next().timeNanos >= lifeNanos) {
                it.remove();
            }
        }
        if (samples.size() < 2) {
            return;
        }

        int primary = resolvePrimaryArgb();
        int secondary = resolveSecondaryArgb(primary);
        int count = samples.size();
        float maxFade = 0.0F;

        TrailSample prev = null;
        int idx = 0;
        float prevLife = 0.0F;
        int prevTipCol = 0;
        int prevInCol = 0;
        float prevInX = 0, prevInY = 0, prevInZ = 0;

        for (TrailSample cur : samples) {
            float ageFrac = Math.clamp((now - cur.timeNanos) / (float) lifeNanos, 0.0F, 1.0F);
            float life = 1.0F - ageFrac;
            float taper = (float) Math.pow(life, 0.72);
            float posU = idx / (float) Math.max(1, count - 1);

            float inX = cur.tipX + (cur.inX - cur.tipX) * (0.12F + 0.88F * taper);
            float inY = cur.tipY + (cur.inY - cur.tipY) * (0.12F + 0.88F * taper);
            float inZ = cur.tipZ + (cur.inZ - cur.tipZ) * (0.12F + 0.88F * taper);

            float fade = (float) Math.pow(life, 0.85);
            int rgb = ColorMath.lerp(secondary, primary, posU);
            int tipCol = ColorMath.multiplyAlpha(ColorMath.brighter(rgb, 0.25F), fade);
            int inCol = ColorMath.multiplyAlpha(rgb, fade * 0.88F);
            if (fade > maxFade) {
                maxFade = fade;
            }

            if (prev != null && (life > 0.01F || prevLife > 0.01F)) {
                SwordSlashNeonRenderer.addQuadView(
                        prevInX, prevInY, prevInZ, prevInCol,
                        prev.tipX, prev.tipY, prev.tipZ, prevTipCol,
                        cur.tipX, cur.tipY, cur.tipZ, tipCol,
                        inX, inY, inZ, inCol
                );
            }

            prev = cur;
            prevLife = life;
            prevTipCol = tipCol;
            prevInCol = inCol;
            prevInX = inX;
            prevInY = inY;
            prevInZ = inZ;
            idx++;
        }

        if (maxFade > 0.005F) {
            SwordSlashNeonRenderer.registerFade(maxFade);
        }
    }

    private boolean isValidWeapon(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        if (stack.is(ItemTags.SWORDS)) {
            return true;
        }
        if (onlySwords.isEnabled()) {
            return false;
        }
        return stack.is(ItemTags.AXES)
                || stack.is(ItemTags.PICKAXES)
                || stack.is(ItemTags.SHOVELS)
                || stack.is(ItemTags.HOES)
                || stack.is(ItemTags.SPEARS)
                || stack.is(Items.TRIDENT)
                || stack.getItem() instanceof MaceItem;
    }

    private TipData resolveTip(ItemStack stack) {
        Identifier key = BuiltInRegistries.ITEM.getKey(stack.getItem());
        Identifier modelId = stack.get(DataComponents.ITEM_MODEL);
        Identifier cacheKey = modelId != null ? modelId : key;
        TipData cached = tipCache.get(cacheKey);
        if (cached != null) {
            return cached;
        }
        TipData computed = scanTextureTip(modelId, key);
        tipCache.put(cacheKey, computed);
        return computed;
    }

    private static TipData scanTextureTip(@Nullable Identifier modelId, Identifier itemKey) {
        var rm = Minecraft.getInstance().getResourceManager();
        Identifier[] candidates = modelId != null
                ? new Identifier[]{
                Identifier.fromNamespaceAndPath(modelId.getNamespace(), "textures/item/" + modelId.getPath() + ".png"),
                Identifier.fromNamespaceAndPath(itemKey.getNamespace(), "textures/item/" + itemKey.getPath() + ".png")
        }
                : new Identifier[]{
                Identifier.fromNamespaceAndPath(itemKey.getNamespace(), "textures/item/" + itemKey.getPath() + ".png")
        };

        for (Identifier texId : candidates) {
            Optional<Resource> res = rm.getResource(texId);
            if (res.isEmpty()) {
                continue;
            }
            try (InputStream in = res.get().open(); NativeImage img = NativeImage.read(in)) {
                int w = img.getWidth();
                int h = img.getHeight();
                if (w <= 0 || h <= 0) {
                    continue;
                }

                int hx = 0, hy = h - 1;
                double bestHandleDist = Double.MAX_VALUE;
                boolean foundAny = false;
                for (int y = 0; y < h; y++) {
                    for (int x = 0; x < w; x++) {
                        int alpha = (img.getPixel(x, y) >>> 24) & 0xFF;
                        if (alpha > 16) {
                            foundAny = true;
                            double dx = x;
                            double dy = (h - 1) - y;
                            double d = dx * dx + dy * dy;
                            if (d < bestHandleDist) {
                                bestHandleDist = d;
                                hx = x;
                                hy = y;
                            }
                        }
                    }
                }
                if (!foundAny) {
                    continue;
                }

                int tx = hx, ty = hy;
                double bestTipDist = -1.0;
                for (int y = 0; y < h; y++) {
                    for (int x = 0; x < w; x++) {
                        int alpha = (img.getPixel(x, y) >>> 24) & 0xFF;
                        if (alpha > 16) {
                            double dx = x - hx;
                            double dy = y - hy;
                            double d = dx * dx + dy * dy;
                            if (d > bestTipDist) {
                                bestTipDist = d;
                                tx = x;
                                ty = y;
                            }
                        }
                    }
                }

                float tipU = (tx + 0.5F) / w;
                float tipV = (ty + 0.5F) / h;
                float du = (tx - hx) / (float) w;
                float dv = (ty - hy) / (float) h;
                float len = (float) Math.sqrt(du * du + dv * dv);
                if (len < 1.0E-4F) {
                    return DEFAULT_TIP;
                }
                return new TipData(tipU, tipV, du / len, dv / len);
            } catch (Exception ignored) {
            }
        }
        return DEFAULT_TIP;
    }

    private static float distSq(float x1, float y1, float z1, float x2, float y2, float z2) {
        float dx = x1 - x2;
        float dy = y1 - y2;
        float dz = z1 - z2;
        return dx * dx + dy * dy + dz * dz;
    }

    public float resolveMasterAlpha() {
        int rawArgb = color.get().argb();
        return Math.clamp(((rawArgb >>> 24) / 255.0F) * opacity.floatValue(), 0.0F, 1.0F);
    }

    public int resolvePrimaryArgb() {
        return 0xFF000000 | (color.get().argb() & 0xFFFFFF);
    }

    public int resolveSecondaryArgb(int primaryArgb) {
        if (style.is("Градиент")) {
            return GuiTheme.isTwoColorMode()
                    ? (0xFF000000 | (GuiTheme.resolveSecondaryArgb(color, 1.0F) & 0xFFFFFF))
                    : (0xFF000000 | (ColorMath.brighter(primaryArgb, 0.28F) & 0xFFFFFF));
        }
        return primaryArgb;
    }

    public int resolveHeadGlowArgb(int secondaryArgb) {
        return 0xFF000000 | (ColorMath.brighter(secondaryArgb, 0.22F) & 0xFFFFFF);
    }

    public float styleModeFloat() {
        if (style.is("Радуга")) {
            return 2.0F;
        }
        return style.is("Градиент") ? 0.0F : 1.0F;
    }

    public float blurStrength() {
        return blurStrength.floatValue();
    }

    public float outlineWidth() {
        return outlineWidth.floatValue();
    }

    public float bloomStrength() {
        return bloomStrength.floatValue();
    }

    private record TipData(float u, float v, float dirU, float dirV) {
    }

    private record TrailSample(
            float tipX, float tipY, float tipZ,
            float inX, float inY, float inZ,
            long timeNanos
    ) {
    }
}
