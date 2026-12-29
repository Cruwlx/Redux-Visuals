package com.ion.redux.client.modules.visuals;

import com.ion.redux.client.modules.Category;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.ModuleRegister;
import com.ion.redux.client.modules.settings.ModeSetting;
import com.ion.redux.client.modules.settings.SliderSetting;
import java.util.List;
import net.minecraft.client.renderer.DynamicGpuData;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;

public final class ChunkAnimator extends Module {
    private final ModeSetting curve = addSetting(new ModeSetting("Интерполяция", "Плавная",
            List.of("Линейная", "Плавная", "Квадратичная", "Кубическая", "Синус")));
    private final SliderSetting duration = addSetting(new SliderSetting("Длительность, с", 0.7F, 0.15F, 2.0F, 0.05F));

    public ChunkAnimator() {
        super("Chunk Animator", "Поднимает новые секции чанков снизу вверх", Category.WORLD);
    }

    public static float sectionAge(SectionRenderDispatcher.RenderSection section, long now, long vanillaDuration) {
        ChunkAnimator module = ModuleRegister.get(ChunkAnimator.class);
        long fadeTime = module != null && module.isEnabled()
                ? Math.round(module.duration.floatValue() * 1000)
                : vanillaDuration;
        return section.getVisibility(now, fadeTime);
    }

    public static DynamicGpuData.ChunkSectionInfo sectionInfo(int x, int y, int z, float age) {
        ChunkAnimator module = ModuleRegister.get(ChunkAnimator.class);
        if (module == null || !module.isEnabled() || age >= 1) {
            return new DynamicGpuData.ChunkSectionInfo(x, y, z, age);
        }
        float t = Math.clamp(age, 0, 1);
        float progress = switch (module.curve.get()) {
            case "Плавная" -> t * t * (3 - 2 * t);
            case "Квадратичная" -> t * t;
            case "Кубическая" -> 1 - (1 - t) * (1 - t) * (1 - t);
            case "Синус" -> (float) Math.sin(t * Math.PI / 2);
            default -> t;
        };
        int offset = Math.round((1 - progress) * 12);
        return new DynamicGpuData.ChunkSectionInfo(x, y - offset, z, 1);
    }
}
