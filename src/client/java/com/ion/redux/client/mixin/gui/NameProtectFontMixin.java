package com.ion.redux.client.mixin.gui;

import com.ion.redux.client.modules.other.NameProtect;
import net.minecraft.client.gui.Font;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(Font.class)
abstract class NameProtectFontMixin {
    @ModifyVariable(method = {"prepareText(Ljava/lang/String;FFIZI)Lnet/minecraft/client/gui/Font$PreparedText;",
                              "width(Ljava/lang/String;)I"}, at = @At("HEAD"), argsOnly = true)
    private String redux$maskString(String text) {
        return NameProtect.mask(text);
    }

    @ModifyVariable(method = {"prepareText(Lnet/minecraft/util/FormattedCharSequence;FFIZZI)Lnet/minecraft/client/gui/Font$PreparedText;",
                              "prepare8xTextOutline", "width(Lnet/minecraft/util/FormattedCharSequence;)I"},
            at = @At("HEAD"), argsOnly = true)
    private FormattedCharSequence redux$maskFormatted(FormattedCharSequence text) {
        return NameProtect.mask(text);
    }
}
