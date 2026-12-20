package com.ion.redux.client.mixin.render;

import com.ion.redux.client.core.command.CommandManager;
import com.mojang.brigadier.suggestion.Suggestions;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.gui.components.CommandSuggestions;
import net.minecraft.client.gui.components.EditBox;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CommandSuggestions.class)
public abstract class CommandSuggestionsMixin {
    @Shadow
    @Final
    private EditBox input;

    @Shadow
    @Final
    private boolean commandsOnly;

    @Shadow
    private boolean keepSuggestions;

    @Shadow
    private @Nullable CompletableFuture<Suggestions> pendingSuggestions;

    @Shadow
    public abstract void showSuggestions(boolean narrateFirstSuggestion);

    @Inject(method = "updateCommandInfo", at = @At("TAIL"))
    private void redux$suggestDotCommands(CallbackInfo ci) {
        if (this.commandsOnly) {
            return;
        }
        String value = input.getValue();
        if (!value.startsWith(CommandManager.PREFIX)) {
            return;
        }
        Suggestions suggestions = CommandManager.buildSuggestions(value, input.getCursorPosition());
        if (suggestions != null && !suggestions.isEmpty()) {
            this.pendingSuggestions = CompletableFuture.completedFuture(suggestions);
            if (!this.keepSuggestions) {
                this.showSuggestions(false);
            }
        }
    }
}
