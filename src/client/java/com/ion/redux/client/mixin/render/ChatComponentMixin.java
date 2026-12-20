package com.ion.redux.client.mixin.render;

import com.ion.redux.client.modules.other.BetterChat;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChatComponent.class)
public abstract class ChatComponentMixin {
    @ModifyVariable(
            method = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/multiplayer/chat/GuiMessageSource;Lnet/minecraft/client/multiplayer/chat/GuiMessageTag;)V",
            at = @At("HEAD"),
            argsOnly = true
    )
    private Component redux$decorateChatMessage(Component message) {
        return BetterChat.decorateMessage(message);
    }

    @Inject(method = "clearMessages(Z)V", at = @At("HEAD"), cancellable = true)
    private void redux$keepChatHistory(boolean clearSentHistory, CallbackInfo ci) {
        if (BetterChat.shouldKeepHistory()) {
            ci.cancel();
        }
    }

    @ModifyConstant(method = "addMessageToDisplayQueue(Lnet/minecraft/client/multiplayer/chat/GuiMessage;)V", constant = @Constant(intValue = 100))
    private int redux$extendTrimmedHistory(int original) {
        return BetterChat.modifyHistoryLimit(original);
    }

    @ModifyConstant(method = "addMessageToQueue(Lnet/minecraft/client/multiplayer/chat/GuiMessage;)V", constant = @Constant(intValue = 100))
    private int redux$extendAllHistory(int original) {
        return BetterChat.modifyHistoryLimit(original);
    }

    @ModifyConstant(method = "addRecentChat(Ljava/lang/String;)V", constant = @Constant(intValue = 100))
    private int redux$extendRecentHistory(int original) {
        return BetterChat.modifyHistoryLimit(original);
    }

    @Redirect(
            method = "lambda$extractRenderState$1",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/components/ChatComponent$ChatGraphicsAccess;fill(IIIII)V"
            )
    )
    private static void redux$skipChatBackground(
            ChatComponent.ChatGraphicsAccess access,
            int x0,
            int y0,
            int x1,
            int y1,
            int color
    ) {
        if (!BetterChat.shouldRemoveBackground()) {
            access.fill(x0, y0, x1, y1, color);
        }
    }
}
