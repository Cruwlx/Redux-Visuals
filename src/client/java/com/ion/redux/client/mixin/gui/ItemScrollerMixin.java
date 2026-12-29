package com.ion.redux.client.mixin.gui;

import com.ion.redux.client.modules.ModuleRegister;
import com.ion.redux.client.modules.other.ItemScroller;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractContainerScreen.class)
abstract class ItemScrollerMixin {
    @Shadow @Final protected AbstractContainerMenu menu;
    @Shadow private Slot getHoveredSlot(double x, double y) { throw new AssertionError(); }
    @Shadow protected abstract void slotClicked(Slot slot, int slotId, int button, ContainerInput input);

    @Unique private double redux$scroll;

    @Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true)
    private void redux$scrollItems(double x, double y, double horizontal, double vertical,
                                  CallbackInfoReturnable<Boolean> cir) {
        ItemScroller module = ModuleRegister.get(ItemScroller.class);
        var client = Minecraft.getInstance();
        if (module == null || !module.isEnabled() || client.player == null || client.gameMode == null
                || !menu.getCarried().isEmpty() || vertical == 0) return;
        Slot hovered = getHoveredSlot(x, y);
        if (hovered == null || !hovered.isActive()
                || client.player.containerMenu != menu) return;
        boolean push = (vertical > 0) != module.reverse.get();
        if (push && !hovered.hasItem()) return;
        if (Math.signum(redux$scroll) != Math.signum(vertical)) redux$scroll = 0;
        redux$scroll += vertical;
        int count = Math.min(8, (int) Math.abs(redux$scroll));
        redux$scroll %= 1;
        for (int step = 0; step < count; step++) {
            Slot selected = null;
            boolean foundMatch = false;
            for (Slot slot : menu.slots) {
                if (slot.container == hovered.container || !slot.isActive()) continue;
                Slot source = push ? hovered : slot;
                Slot target = push ? slot : hovered;
                ItemStack stack = source.getItem();
                ItemStack existing = target.getItem();
                if (stack.isEmpty() || !source.mayPickup(client.player) || !source.mayPlace(stack)
                        || !target.mayPlace(stack) || existing.getCount() >= target.getMaxStackSize(stack)
                        || (!existing.isEmpty() && !ItemStack.isSameItemSameComponents(stack, existing))) continue;
                boolean matches = !existing.isEmpty();
                if (selected == null || matches && !foundMatch) {
                    selected = slot;
                    foundMatch = matches;
                }
            }
            if (selected == null) break;
            Slot source = push ? hovered : selected;
            Slot target = push ? selected : hovered;
            slotClicked(source, source.index, 0, ContainerInput.PICKUP);
            if (menu.getCarried().isEmpty()) break;
            slotClicked(target, target.index, 1, ContainerInput.PICKUP);
            if (!menu.getCarried().isEmpty()) slotClicked(source, source.index, 0, ContainerInput.PICKUP);
            if (!menu.getCarried().isEmpty()) break;
        }
        cir.setReturnValue(true);
    }
}
