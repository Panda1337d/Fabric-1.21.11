package ru.arizona.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.slot.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.arizona.Arizona;
import ru.arizona.module.impl.visuals.FuntimeCooldowns;

@Environment(EnvType.CLIENT)
@Mixin({HandledScreen.class})
public abstract class HandledScreenMixin {
    @Inject(
            method = {"drawSlot"},
            at = {@At("TAIL")}
    )
    private void arizona$drawCooldownInSlot(DrawContext context, Slot slot, int mouseX, int mouseY, CallbackInfo ci) {
        if (!Arizona.isModInitialized() || context == null || slot == null) {
            return;
        }

        ItemStack stack = slot.getStack();
        if (stack.isEmpty()) {
            return;
        }

        FuntimeCooldowns.renderSlotCooldown(context, stack, slot.x, slot.y);
    }
}