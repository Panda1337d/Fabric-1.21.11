package ru.arizona.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.client.network.ClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.arizona.Arizona;
import ru.arizona.module.impl.player.NoPush;

@Environment(EnvType.CLIENT)
@Mixin({ Entity.class })
public abstract class EntityMixin {

   @Inject(method = { "pushAwayFrom" }, at = { @At("HEAD") }, cancellable = true)
   private void onPushAwayFrom(Entity entity, CallbackInfo ci) {
      Entity self = (Entity) (Object) this;
      if (self instanceof ClientPlayerEntity) {
         if (Arizona.get != null && Arizona.get.manager != null) {
            NoPush noPush = (NoPush) Arizona.get.manager.getModule(NoPush.class);
            if (noPush != null && noPush.enable) {
               if (entity instanceof PlayerEntity && noPush.players.get()) {
                  ci.cancel();
               } else if (entity instanceof LivingEntity && !(entity instanceof PlayerEntity) && noPush.mobs.get()) {
                  ci.cancel();
               }
            }
         }
      }
   }
}