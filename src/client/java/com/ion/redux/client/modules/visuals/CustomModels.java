package com.ion.redux.client.modules.visuals;

import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.ModuleRegister;
import com.ion.redux.client.modules.settings.ModeSetting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;

public final class CustomModels extends Module {
    private static final Identifier WHITE = Identifier.fromNamespaceAndPath("redux", "textures/cape/white.png");
    private static final List<String> NAMES = List.of("Робот", "Ракета", "Гриб", "Призрак", "Кристалл");
    private static final int[][] PALETTES = {
            {0xff788995, 0xff9af0ff, 0xff465260},
            {0xffdce6ef, 0xffff665c, 0xff587da0},
            {0xffe6d9bb, 0xffbc564c, 0xffffe7be},
            {0xffaeb9ee, 0xfff0f3ff, 0xff4b4676},
            {0xff784cca, 0xff91ddff, 0xff544398}
    };
    private final ModeSetting model = addSetting(new ModeSetting("Модель", NAMES.getFirst(), NAMES));
    private List<ModelPart> meshes;

    public CustomModels() {
        super("CustomModels", "Пять объёмных моделей для своего персонажа", Category.PLAYER);
    }

    public static boolean submit(SubmitNodeCollector collector, Object state, PoseStack poses,
                                 int light, int overlay, int outline) {
        CustomModels module = ModuleRegister.get(CustomModels.class);
        var player = Minecraft.getInstance().player;
        if (module == null || !module.isEnabled() || player == null || !(state instanceof AvatarRenderState avatar)
                || avatar.id != player.getId() || avatar.isInvisible) return false;
        if (module.meshes == null) module.meshes = createMeshes();
        int selected = NAMES.indexOf(module.model.get());
        ModelPart mesh = module.meshes.get(selected);
        int[] colors = PALETTES[selected];
        poses.pushPose();
        if (selected == 1 || selected == 3 || selected == 4) {
            poses.translate(0, -0.07F - 0.06F * (float) Math.sin(avatar.ageInTicks * 0.18F), 0);
        }
        if (selected == 4) {
            poses.translate(0, 0.72F, 0);
            poses.rotate(Axis.YP, avatar.ageInTicks * 0.08F);
            poses.translate(0, -0.72F, 0);
        }
        var renderType = RenderTypes.entityCutout(WHITE);
        for (int i = 0; i < colors.length; i++) {
            collector.submitModelPart(mesh.getChild("part" + i), poses, renderType, light, overlay, null, colors[i], outline);
        }
        poses.popPose();
        return true;
    }

    private static List<ModelPart> createMeshes() {
        return List.of(
                mesh(boxes().addBox(-5, 5, -3, 10, 11, 6).addBox(-4, -2, -4, 8, 7, 8),
                        boxes().addBox(-3, 0, -4.25F, 6, 2, 1).addBox(-1, -6, -1, 2, 4, 2),
                        boxes().addBox(-8, 6, -2, 3, 10, 4).addBox(5, 6, -2, 3, 10, 4)
                                .addBox(-5, 16, -3, 4, 8, 6).addBox(1, 16, -3, 4, 8, 6)),
                mesh(boxes().addBox(-4, 4, -4, 8, 16, 8).addBox(-3, 1, -3, 6, 3, 6),
                        boxes().addBox(-2, -3, -2, 4, 4, 4).addBox(-7, 13, -2, 3, 8, 4)
                                .addBox(4, 13, -2, 3, 8, 4).addBox(-2, 20, -2, 4, 3, 4),
                        boxes().addBox(-2, 7, -4.25F, 4, 4, 1)),
                mesh(boxes().addBox(-3, 6, -3, 6, 17, 6),
                        boxes().addBox(-9, 1, -9, 18, 5, 18).addBox(-6, -2, -6, 12, 3, 12),
                        boxes().addBox(-6, 1, -9.25F, 3, 2, 1).addBox(3, 2, -9.25F, 4, 2, 1)
                                .addBox(-2, -2.25F, -2, 4, 1, 4)),
                mesh(boxes().addBox(-6, 0, -4, 12, 17, 8).addBox(-5, 17, -4, 3, 5, 8)
                                .addBox(2, 17, -4, 3, 4, 8),
                        boxes().addBox(-8, 7, -3, 2, 6, 6).addBox(6, 7, -3, 2, 6, 6),
                        boxes().addBox(-4, 4, -4.25F, 2, 3, 1).addBox(2, 4, -4.25F, 2, 3, 1)
                                .addBox(-1, 9, -4.25F, 2, 2, 1)),
                mesh(boxes().addBox(-4, 4, -4, 8, 12, 8),
                        boxes().addBox(-2, 0, -2, 4, 4, 4).addBox(-1, -3, -1, 2, 3, 2)
                                .addBox(-2, 16, -2, 4, 4, 4).addBox(-1, 20, -1, 2, 3, 2),
                        boxes().addBox(-7, 8, -2, 3, 5, 4).addBox(4, 8, -2, 3, 5, 4)));
    }

    private static CubeListBuilder boxes() {
        return CubeListBuilder.create().texOffs(0, 0);
    }

    private static ModelPart mesh(CubeListBuilder... colors) {
        var definition = new MeshDefinition();
        for (int i = 0; i < colors.length; i++) {
            definition.getRoot().addOrReplaceChild("part" + i, colors[i], PartPose.ZERO);
        }
        return LayerDefinition.create(definition, 64, 32).bakeRoot();
    }
}
