package com.ion.redux.client.modules.visuals;

import com.ion.redux.client.render.Render3DUtils;
import com.ion.redux.client.core.event.EventTarget;
import java.util.List;
import com.ion.redux.client.core.event.impl.EventRender3D;
import com.ion.redux.client.gui.MenuTheme;
import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.settings.ModeSetting;
import com.ion.redux.client.modules.settings.BooleanSetting;
import com.ion.redux.client.modules.settings.SliderSetting;
import com.ion.redux.client.render.MarkerTextures;
import com.ion.redux.client.render.EffectSprite;
import java.math.BigDecimal;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public final class DamageNumbers extends Module {
    private static final long WAIT = 950_000_000L;
    private static final String DEFAULT_TEXTURE = "Без фона";
    private static final Identifier DECIMAL = Identifier.fromNamespaceAndPath("redux", "textures/effects/damage_decimal.png");
    private static final Identifier[] DIGITS = new Identifier[10];
    static {
        for (int digit = 0; digit < DIGITS.length; digit++) {
            DIGITS[digit] = Identifier.fromNamespaceAndPath("redux", "textures/effects/damage_" + digit + ".png");
        }
    }

    private record Pending(LivingEntity target, float health, boolean localOnly, long until) {}
    private record Number(Vec3 pos, String digits, long born) {}

    private final ModeSetting glowStyle = addSetting(new ModeSetting(
            "Свечение", "Классика", List.of("Классика", Render3DUtils.BLOOM)
    ));
    private final ModeSetting texture = addSetting(new ModeSetting("Текстура", DEFAULT_TEXTURE,
            MarkerTextures.withDefault(DEFAULT_TEXTURE)));
    private final SliderSetting size = addSetting(new SliderSetting("Размер цифр", 0.38F, 0.15F, 0.9F, 0.01F));
    private final SliderSetting duration = addSetting(new SliderSetting("Длительность, с", 0.9F, 0.3F, 2.5F, 0.05F));
    private final SliderSetting rise = addSetting(new SliderSetting("Высота подъёма", 0.45F, 0, 1.5F, 0.05F));
    private final BooleanSetting decimals = addSetting(new BooleanSetting("Дробные HP", true));
    private final Map<Integer, Pending> pending = new HashMap<>();
    private final ArrayDeque<Number> numbers = new ArrayDeque<>();
    private ClientLevel world;

    public DamageNumbers() {
        super("Damage Numbers", "Показывает фактическое снижение HP цели после удара", Category.COMBAT);
    }

    @Override
    protected void onDisable() {
        pending.clear();
        numbers.clear();
        world = null;
    }

    public void onDamagePacket(ClientLevel level, Entity entity, DamageSource source) {
        if (!isEnabled() || !(entity instanceof LivingEntity target)) return;
        var player = Minecraft.getInstance().player;
        if (player == null || target == player) return;
        syncWorld(level);
        boolean local = source.getEntity() == player;
        long now = System.nanoTime();
        pending.compute(target.getId(), (id, previous) -> {
            boolean sameBatch = previous != null && previous.target() == target && now <= previous.until();
            float before = sameBatch ? previous.health() : target.getHealth();
            // The server can coalesce multiple hits into one HP update.
            boolean localOnly = local && (!sameBatch || previous.localOnly());
            return new Pending(target, before, localOnly, now + WAIT);
        });
    }

    public void onEntityData(ClientLevel level, Entity entity) {
        if (!isEnabled() || level != world || !(entity instanceof LivingEntity target)) return;
        Pending hit = pending.get(target.getId());
        if (hit == null || hit.target() != target) return;
        long now = System.nanoTime();
        float health = target.getHealth();
        if (now > hit.until()) {
            pending.remove(target.getId());
            return;
        }
        // Entity metadata packets may contain unrelated fields while the HP is unchanged.
        if (health == hit.health()) return;
        pending.remove(target.getId());
        float damage = hit.health() - health;
        if (!hit.localOnly() || damage < 0.005F) return;
        if (numbers.size() >= 24) numbers.removeFirst();
        Vec3 pos = target.position().add(0, target.getBbHeight() + 0.24, 0);
        numbers.addLast(new Number(pos, formatDamage(damage), now));
    }

    private String formatDamage(float damage) {
        if (!decimals.get()) return Integer.toString(Math.round(damage));
        long hundredths = Math.round(damage * 100.0);
        return BigDecimal.valueOf(hundredths, 2).stripTrailingZeros().toPlainString();
    }

    private void syncWorld(ClientLevel level) {
        if (level == world) return;
        onDisable();
        world = level;
    }

    @EventTarget
    public void onRender(EventRender3D event) {
        syncWorld(Minecraft.getInstance().level);
        long now = System.nanoTime();
        pending.values().removeIf(hit -> now > hit.until() || hit.target().isRemoved());
        float lifetime = duration.floatValue();
        long lifetimeNanos = Math.round(lifetime * 1.0E9);
        while (!numbers.isEmpty() && now - numbers.getFirst().born() >= lifetimeNanos) numbers.removeFirst();
        if (numbers.isEmpty()) return;
        var right = new Vector3f(1, 0, 0).rotate(event.camera().orientation);
        var color = MenuTheme.accent().withAlpha(255);
        Identifier marker = MarkerTextures.resolve(texture.get());
        for (Number number : numbers) {
            float seconds = (now - number.born()) / 1.0E9F;
            float age = seconds / lifetime;
            float glyphSize = size.floatValue() * (1 - 0.18F * age);
            float opacity = TargetESP.hitAlpha(seconds, lifetime);
            Vec3 center = number.pos().add(0, rise.floatValue() * age, 0).lerp(event.cameraPos(), 0.035);
            var ink = color.multiplyAlpha(opacity);
            if (marker != null) {
                float frameSize = glyphSize * (0.86F + 0.55F * number.digits().length());
                EffectSprite.billboard(marker, center, frameSize, 0, ink, glowStyle.get());
            }
            for (int i = 0; i < number.digits().length(); i++) {
                float offset = (i - (number.digits().length() - 1) * 0.5F) * glyphSize * 0.52F;
                Vec3 pos = center.add(right.x * offset, right.y * offset, right.z * offset);
                char glyph = number.digits().charAt(i);
                Identifier sprite = glyph == '.' ? DECIMAL : DIGITS[glyph - '0'];
                EffectSprite.billboard(sprite, pos, glyphSize, 0, ink, glowStyle.get());
            }
        }
    }

}
