package com.ion.redux.client.modules.visuals;

import com.ion.redux.client.core.event.EventTarget;
import com.ion.redux.client.core.event.impl.EventRender3D;
import com.ion.redux.client.gui.MenuTheme;
import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.ModuleRegister;
import com.ion.redux.client.modules.settings.BooleanSetting;
import com.ion.redux.client.modules.settings.ModeSetting;
import com.ion.redux.client.modules.settings.SliderSetting;
import com.ion.redux.client.render.Render3DUtils;
import java.util.List;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public final class BlockOutline extends Module {
    private final SliderSetting width = addSetting(new SliderSetting("Толщина", 2, 1, 8, 0.25F));
    private final BooleanSetting fill = addSetting(new BooleanSetting("Заливка", true));
    private final SliderSetting opacity = addSetting(new SliderSetting("Прозрачность заливки", 22, 0, 100, 1).visible(fill::get));
    private final ModeSetting shader = addSetting(new ModeSetting("Шейдер", "Обычный",
            List.of("Обычный", "Свечение", "Пульс", "Искры")));

    public BlockOutline() {
        super("BlockOutline", "Цветная обводка формы блока под курсором", Category.WORLD);
    }

    public static boolean replacesVanilla() {
        BlockOutline module = ModuleRegister.get(BlockOutline.class);
        return module != null && module.isEnabled();
    }

    @EventTarget
    public void onRender(EventRender3D event) {
        var outline = event.context().levelState().blockOutlineRenderState;
        if (outline == null || outline.shape().isEmpty()) return;
        var pos = outline.pos();
        var theme = MenuTheme.accent();
        boolean glow = !shader.is("Обычный");
        float pulse = shader.is("Пульс")
                ? 0.65F + 0.35F * (float) Math.sin(System.nanoTime() % 2_000_000_000L * Math.PI / 1_000_000_000L)
                : 1;
        var sparks = shader.is("Искры") ? Render3DUtils.getElectricGlowBatch() : null;
        Vec3 camera = event.cameraPos();
        var right = new Vector3f(0.055F, 0, 0).rotate(event.camera().orientation);
        var up = new Vector3f(0, 0.055F, 0).rotate(event.camera().orientation);
        float time = (System.nanoTime() % 3_000_000_000L) / 3_000_000_000.0F;
        if (fill.get()) {
            for (AABB box : outline.shape().toAabbs()) {
                Render3DUtils.drawFilledBox(box.move(pos.getX(), pos.getY(), pos.getZ()).inflate(0.001),
                        theme.withAlpha(Math.round(opacity.floatValue() * 2.55F * pulse)), glow);
            }
        }
        outline.shape().forAllEdges((x1, y1, z1, x2, y2, z2) -> {
            Vec3 from = new Vec3(pos.getX() + x1, pos.getY() + y1, pos.getZ() + z1);
            Vec3 to = new Vec3(pos.getX() + x2, pos.getY() + y2, pos.getZ() + z2);
            if (glow) Render3DUtils.drawLine(from, to, theme.withAlpha(Math.round(72 * pulse)).argb(),
                    width.floatValue() + 3, true);
            Render3DUtils.drawLine(from, to, theme.argb(), width.floatValue());
            if (sparks != null) {
                int ink = theme.withAlpha(180).argb();
                for (int i = 0; i < 3; i++) {
                    Vec3 center = from.lerp(to, (time * 3 + i / 3.0F) % 1).subtract(camera);
                    float x = (float) center.x;
                    float y = (float) center.y;
                    float z = (float) center.z;
                    sparks.addQuad(
                            x - right.x - up.x, y - right.y - up.y, z - right.z - up.z, -1, -1, ink,
                            x + right.x - up.x, y + right.y - up.y, z + right.z - up.z, 1, -1, ink,
                            x + right.x + up.x, y + right.y + up.y, z + right.z + up.z, 1, 1, ink,
                            x - right.x + up.x, y - right.y + up.y, z - right.z + up.z, -1, 1, ink);
                }
            }
        });
    }
}
