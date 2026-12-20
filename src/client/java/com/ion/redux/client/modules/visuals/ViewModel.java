package com.ion.redux.client.modules.visuals;

import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.settings.GroupSetting;
import com.ion.redux.client.modules.settings.ModeSetting;
import com.ion.redux.client.modules.settings.SliderSetting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.List;
import net.minecraft.world.InteractionHand;
import org.jspecify.annotations.Nullable;

public class ViewModel extends Module {
    private static final String EQUIP_ON = "Вкл";
    private static final String EQUIP_OFF = "Выкл";

    private static volatile @Nullable ViewModel instance;

    private final GroupSetting mainHandGroup = addSetting(new GroupSetting("Основная рука"));
    private final SliderSetting mainX = addSetting(new SliderSetting("Main X", 0.00F, -1.50F, 1.50F, 0.02F));
    private final SliderSetting mainY = addSetting(new SliderSetting("Main Y", 0.00F, -1.50F, 1.50F, 0.02F));
    private final SliderSetting mainZ = addSetting(new SliderSetting("Main Z", 0.00F, -1.50F, 1.50F, 0.02F));
    private final SliderSetting mainScale = addSetting(new SliderSetting("Main Scale", 1.00F, 0.25F, 2.00F, 0.05F, "x"));
    private final SliderSetting mainRotX = addSetting(new SliderSetting("Main Rot X", 0.0F, -180.0F, 180.0F, 1.0F));
    private final SliderSetting mainRotY = addSetting(new SliderSetting("Main Rot Y", 0.0F, -180.0F, 180.0F, 1.0F));
    private final SliderSetting mainRotZ = addSetting(new SliderSetting("Main Rot Z", 0.0F, -180.0F, 180.0F, 1.0F));

    private final GroupSetting offHandGroup = addSetting(new GroupSetting("Вторая рука"));
    private final SliderSetting offX = addSetting(new SliderSetting("Off X", 0.00F, -1.50F, 1.50F, 0.02F));
    private final SliderSetting offY = addSetting(new SliderSetting("Off Y", 0.00F, -1.50F, 1.50F, 0.02F));
    private final SliderSetting offZ = addSetting(new SliderSetting("Off Z", 0.00F, -1.50F, 1.50F, 0.02F));
    private final SliderSetting offScale = addSetting(new SliderSetting("Off Scale", 1.00F, 0.25F, 2.00F, 0.05F, "x"));
    private final SliderSetting offRotX = addSetting(new SliderSetting("Off Rot X", 0.0F, -180.0F, 180.0F, 1.0F));
    private final SliderSetting offRotY = addSetting(new SliderSetting("Off Rot Y", 0.0F, -180.0F, 180.0F, 1.0F));
    private final SliderSetting offRotZ = addSetting(new SliderSetting("Off Rot Z", 0.0F, -180.0F, 180.0F, 1.0F));

    private final ModeSetting equipAnim = addSetting(new ModeSetting(
            "Смена предмета",
            EQUIP_ON,
            List.of(EQUIP_ON, EQUIP_OFF)
    ));

    public ViewModel() {
        super("ViewModel", "Настройка позиции, размера и поворота предметов в руках", Category.EFFECTS);
        instance = this;
    }

    public static void applyTranslation(PoseStack poseStack, InteractionHand hand) {
        ViewModel mod = instance;
        if (mod == null || !mod.isEnabled()) {
            return;
        }
        boolean main = hand == InteractionHand.MAIN_HAND;
        float x = (main ? mod.mainX : mod.offX).floatValue();
        float y = (main ? mod.mainY : mod.offY).floatValue();
        float z = (main ? mod.mainZ : mod.offZ).floatValue();
        if (x != 0.0F || y != 0.0F || z != 0.0F) {
            poseStack.translate(x, y, z);
        }
    }

    public static void applyRotationAndScale(PoseStack poseStack, InteractionHand hand) {
        ViewModel mod = instance;
        if (mod == null || !mod.isEnabled()) {
            return;
        }
        boolean main = hand == InteractionHand.MAIN_HAND;
        float rx = (main ? mod.mainRotX : mod.offRotX).floatValue();
        float ry = (main ? mod.mainRotY : mod.offRotY).floatValue();
        float rz = (main ? mod.mainRotZ : mod.offRotZ).floatValue();
        float scale = (main ? mod.mainScale : mod.offScale).floatValue();

        if (ry != 0.0F) {
            poseStack.rotateDegrees(Axis.YP, ry);
        }
        if (rx != 0.0F) {
            poseStack.rotateDegrees(Axis.XP, rx);
        }
        if (rz != 0.0F) {
            poseStack.rotateDegrees(Axis.ZP, rz);
        }
        if (scale != 1.0F) {
            poseStack.scale(scale, scale, scale);
        }
    }

    public static boolean shouldDisableEquipAnim() {
        ViewModel mod = instance;
        return mod != null && mod.isEnabled() && mod.equipAnim.is(EQUIP_OFF);
    }
}
