package com.ion.redux.client.modules;

import com.ion.redux.client.modules.other.AutoRespawn;
import com.ion.redux.client.modules.other.DeathCords;
import com.ion.redux.client.modules.other.FreeLook;
import com.ion.redux.client.modules.other.HitSound;
import com.ion.redux.client.modules.other.ItemScroller;
import com.ion.redux.client.modules.other.NameProtect;
import com.ion.redux.client.modules.other.WindowName;
import com.ion.redux.client.modules.visuals.Animations;
import com.ion.redux.client.modules.visuals.BabyBoy;
import com.ion.redux.client.modules.visuals.BlockOutline;
import com.ion.redux.client.modules.visuals.CombatRipples;
import com.ion.redux.client.modules.visuals.GlowFootsteps;
import com.ion.redux.client.modules.visuals.ImpactSigils;
import com.ion.redux.client.modules.visuals.DamageNumbers;
import com.ion.redux.client.modules.visuals.ShieldSignals;
import com.ion.redux.client.modules.visuals.Cape;
import com.ion.redux.client.modules.visuals.ChunkAnimator;
import com.ion.redux.client.modules.visuals.CustomModels;
import com.ion.redux.client.modules.display.AppleArrayList;
import com.ion.redux.client.modules.display.AppleDynamicIsland;
import com.ion.redux.client.modules.display.ApplePotions;
import com.ion.redux.client.modules.display.AppleStyle;
import com.ion.redux.client.modules.display.AppleTargetHUD;
import com.ion.redux.client.modules.display.AppleTotemCounter;
import com.ion.redux.client.modules.display.AppleWatermark;
import com.ion.redux.client.modules.display.CrossHair;
import com.ion.redux.client.modules.other.BetterChat;
import com.ion.redux.client.modules.other.FullBright;
import com.ion.redux.client.modules.other.NoRender;
import com.ion.redux.client.modules.other.Sprint;
import com.ion.redux.client.modules.other.StaticFOV;
import com.ion.redux.client.modules.other.UnfocusedFPS;
import com.ion.redux.client.modules.other.Zoom;
import com.ion.redux.client.modules.visuals.Ambience;
import com.ion.redux.client.modules.visuals.AspectRatio;
import com.ion.redux.client.modules.visuals.ChinaHat;
import com.ion.redux.client.modules.visuals.CustomHitbox;
import com.ion.redux.client.modules.visuals.DestroyFX;
import com.ion.redux.client.modules.visuals.FireFly;
import com.ion.redux.client.modules.visuals.HandChams;
import com.ion.redux.client.modules.visuals.HandTrail;
import com.ion.redux.client.modules.visuals.HitColor;
import com.ion.redux.client.modules.visuals.HitEffect;
import com.ion.redux.client.modules.visuals.JumpCircles;
import com.ion.redux.client.modules.visuals.AttackParticles;
import com.ion.redux.client.modules.visuals.PlacementFX;
import com.ion.redux.client.modules.visuals.SwingAnimations;
import com.ion.redux.client.modules.visuals.SwordSlash;
import com.ion.redux.client.modules.visuals.TargetESP;
import com.ion.redux.client.modules.visuals.Trails;
import com.ion.redux.client.modules.visuals.ViewModel;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

public final class ModuleRegister {
    private static final List<Module> MODULES = new ArrayList<>();
    private static final Map<Category, List<Module>> BY_CATEGORY = new EnumMap<>(Category.class);

    static {
        for (Category category : Category.values()) {
            BY_CATEGORY.put(category, new ArrayList<>());
        }
    }

    private ModuleRegister() {
    }

    public static void init() {
        if (!MODULES.isEmpty()) {
            return;
        }

        register(new Animations());
        register(new BabyBoy());
        register(new BlockOutline());
        register(new GlowFootsteps());
        register(new ImpactSigils());
        register(new CombatRipples());
        register(new DamageNumbers());
        register(new ShieldSignals());
        register(new Cape());
        register(new ChunkAnimator());
        register(new CustomModels());
        register(new Ambience());
        register(new AspectRatio());
        register(new ChinaHat());
        register(new CustomHitbox());
        register(new DestroyFX());
        register(new FireFly());
        register(new HandChams());
        register(new HandTrail());
        register(new HitColor());
        register(new HitEffect());
        register(new JumpCircles());
        register(new AttackParticles());
        register(new PlacementFX());
        register(new SwingAnimations());
        register(new SwordSlash());
        register(new TargetESP());
        register(new Trails());
        register(new ViewModel());

        register(new AppleStyle());
        register(new AppleWatermark());
        register(new AppleArrayList());
        register(new AppleDynamicIsland());
        register(new AppleTargetHUD());
        register(new AppleTotemCounter());
        register(new ApplePotions());
        register(new CrossHair());

        register(new AutoRespawn());
        register(new DeathCords());
        register(new FreeLook());
        register(new HitSound());
        register(new ItemScroller());
        register(new NameProtect());
        register(new WindowName());
        register(new BetterChat());
        register(new FullBright());
        register(new NoRender());
        register(new Sprint());
        register(new StaticFOV());
        register(new UnfocusedFPS());
        register(new Zoom());
    }

    public static void register(Module module) {
        MODULES.add(module);
        BY_CATEGORY.get(module.category()).add(module);
    }

    public static List<Module> getModules() {
        return Collections.unmodifiableList(MODULES);
    }

    public static List<Module> getByCategory(Category category) {
        return Collections.unmodifiableList(BY_CATEGORY.get(category));
    }

    public static @Nullable Module getByName(String name) {
        for (Module module : MODULES) {
            if (module.name().equalsIgnoreCase(name)) {
                return module;
            }
        }
        return null;
    }

    public static <T extends Module> @Nullable T get(Class<T> clazz) {
        for (Module module : MODULES) {
            if (clazz.isInstance(module)) {
                return clazz.cast(module);
            }
        }
        return null;
    }
}
