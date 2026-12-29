package com.ion.redux.client;

import com.ion.redux.client.modules.other.FreeLook;
import com.ion.redux.client.modules.other.WindowName;
import com.ion.redux.client.clickgui.ClickGuiScreen;
import com.ion.redux.client.core.command.FakePlayerManager;
import com.ion.redux.client.core.config.ConfigManager;
import com.ion.redux.client.core.liteapi.LiteApiClient;
import com.ion.redux.client.gui.account.AccountManager;
import com.ion.redux.client.core.event.EventBus;
import com.ion.redux.client.core.event.impl.EventAttack;
import com.ion.redux.client.core.event.impl.EventRender3D;
import com.ion.redux.client.modules.Module;
import com.ion.redux.client.modules.ModuleRegister;
import com.ion.redux.client.modules.other.Sprint;
import com.ion.redux.client.render.Render2DUtils;
import com.ion.redux.client.render.Render3DUtils;
import com.ion.redux.client.script.ScriptManager;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.HashSet;
import java.util.Set;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

public class ReduxClient implements ClientModInitializer {
	private static ReduxClient instance;
	private EventBus eventBus;
	private KeyMapping clickGuiKey;
	private ClickGuiScreen clickGuiScreen;
	private final Set<Module> heldModules = new HashSet<>();
	private final Set<Integer> pressedModuleKeys = new HashSet<>();

	@Override
	public void onInitializeClient() {
		instance = this;
		eventBus = new EventBus();

		Render2DUtils.init();
		Render3DUtils.init();
		ModuleRegister.init();
		ConfigManager.init();
		ScriptManager.init();
		AccountManager.init();
		LiteApiClient.init();

		clickGuiScreen = new ClickGuiScreen();
		clickGuiKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.redux.clickgui",
				InputConstants.Type.KEYBOARD,
				InputConstants.KEY_RSHIFT,
				KeyMapping.Category.MISC
		));

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			ConfigManager.tick();
			FakePlayerManager.tick();
			LiteApiClient.tick();
			Sprint.tick(client);
			WindowName title = ModuleRegister.get(WindowName.class);
			if (title != null && title.isEnabled()) client.updateTitle();
			ScriptManager.onTick();
			while (clickGuiKey.consumeClick()) {
				if (client.gui.screen() == null) {
					openClickGui();
				} else if (client.gui.screen() instanceof ClickGuiScreen gui) {
					if (gui.isClosing()) {
						gui.cancelClose();
					} else {
						gui.requestClose();
					}
				}
			}

			heldModules.removeIf(module -> {
                if (client.gui.screen() == null && module.holdBind() && module.keyCode() > 0
                        && InputConstants.isKeyDown(module.keyCode())) return false;
                if (module.holdBind()) module.setEnabled(false);
                return true;
            });
            if (client.gui.screen() == null) {
                Set<Integer> stillDown = new HashSet<>();
				for (Module module : ModuleRegister.getModules()) {
					int key = module.keyCode();
					if (key == InputConstants.UNKNOWN.getValue() || key <= 0) {
						continue;
					}
					if (InputConstants.isKeyDown(key)) {
						stillDown.add(key);
						if (!pressedModuleKeys.contains(key)) {
							if (module.holdBind()) {
                                if (!module.isEnabled() && !module.isBlockedByServer()) {
                                    module.setEnabled(true);
                                    heldModules.add(module);
                                }
                            } else {
                                module.toggle();
                            }
						}
					}
				}
				pressedModuleKeys.clear();
				pressedModuleKeys.addAll(stillDown);
			} else {
				pressedModuleKeys.clear();
			}
			FreeLook.tick(client);
		});

		LevelRenderEvents.COLLECT_SUBMITS.register(context -> {
			EventRender3D event = new EventRender3D(context);
			Render3DUtils.begin(event);
			try {
				eventBus.post(event);
				ScriptManager.onRender3D(event);
			} finally {
				Render3DUtils.end();
			}
		});

		AttackEntityCallback.EVENT.register((player, level, hand, entity, hitResult) -> {
			Minecraft mc = Minecraft.getInstance();
			if (level.isClientSide() && player == mc.player) {
				Vec3 hitPos;
				if (hitResult != null) {
					hitPos = hitResult.getLocation();
				} else if (mc.hitResult instanceof EntityHitResult ehr && ehr.getEntity() == entity) {
					hitPos = ehr.getLocation();
				} else {
					hitPos = entity.position().add(0.0, entity.getBbHeight() * 0.55, 0.0);
				}
				eventBus.post(new EventAttack(entity, hitPos));
				FakePlayerManager.onAttack(entity);
			}
			return InteractionResult.PASS;
		});
	}

	public static EventBus getEventBus() {
		return instance.eventBus;
	}

	public static KeyMapping getClickGuiKey() {
		return instance.clickGuiKey;
	}

	public static void openClickGui() {
		if (instance == null) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc.gui.screen() == null) {
			mc.gui.setScreen(instance.clickGuiScreen);
		} else if (mc.gui.screen() instanceof ClickGuiScreen gui && gui.isClosing()) {
			gui.cancelClose();
		}
	}
}
