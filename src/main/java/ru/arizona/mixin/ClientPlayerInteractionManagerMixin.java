package ru.arizona.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.arizona.event.EventManager;
import ru.arizona.event.player.AttackEvent;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.arizona.Arizona;
import ru.arizona.module.impl.visuals.FuntimeCooldowns;

@Environment(EnvType.CLIENT)
@Mixin({ClientPlayerInteractionManager.class})
public abstract class ClientPlayerInteractionManagerMixin {
   @Inject(
           method = {"interactItem"},
           at = {@At("HEAD")}
   )
   private void onInteractItem(PlayerEntity player, Hand hand, CallbackInfoReturnable<ActionResult> cir) {
      if (player == null || player != MinecraftClient.getInstance().player || Arizona.get == null || Arizona.get.manager == null) {
         return;
      }

      ItemStack stack = player.getStackInHand(hand);
      FuntimeCooldowns cooldowns = Arizona.get.manager.get(FuntimeCooldowns.class);
      if (cooldowns != null && cooldowns.enable) {
         cooldowns.trackItemUse(stack);
      }
   }
}
