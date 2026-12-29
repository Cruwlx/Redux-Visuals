package com.ion.redux.client.mixin.gui;

import com.ion.redux.client.modules.ModuleRegister;
import com.ion.redux.client.modules.other.WindowName;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
abstract class WindowTitleMixin {
    @Inject(method = "createTitle", at = @At("RETURN"), cancellable = true)
    private void redux$windowTitle(CallbackInfoReturnable<String> cir) {
        WindowName module = ModuleRegister.get(WindowName.class);
        if (module != null && module.isEnabled()) cir.setReturnValue(module.title(cir.getReturnValue()));
    }
}
