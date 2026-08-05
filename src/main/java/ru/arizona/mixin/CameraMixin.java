package ru.arizona.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.entity.Entity;
import net.minecraft.world.World;
import net.minecraft.client.render.Camera;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.arizona.event.EventManager;
import ru.arizona.event.player.EventRotation;
import ru.arizona.event.render.CameraPositionEvent;

@Environment(EnvType.CLIENT)
@Mixin({Camera.class})
public abstract class CameraMixin {
   @Unique
   private EventRotation arizona$rotationEvent;
   @Unique
   private float arizona$originalYaw;
   @Unique
   private float arizona$originalPitch;

   @Shadow
   protected abstract void setRotation(float yaw, float pitch);

   @Shadow
   public abstract Vec3d getCameraPos();

   @Inject(
      method = {"update"},
      at = {@At("HEAD")}
   )
   private void onUpdateHead(World area, Entity focusedEntity, boolean thirdPerson, boolean inverseView, float tickProgress, CallbackInfo ci) {
      if (focusedEntity != null) {
         this.arizona$originalYaw = focusedEntity.getYaw(tickProgress);
         this.arizona$originalPitch = focusedEntity.getPitch(tickProgress);
         this.arizona$rotationEvent = new EventRotation(this.arizona$originalYaw, this.arizona$originalPitch, tickProgress);
         EventManager.call(this.arizona$rotationEvent);
      } else {
         this.arizona$rotationEvent = null;
      }
   }

   @Redirect(
      method = {"update"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/render/Camera;setRotation(FF)V"
      )
   )
   private void redirectSetRotation(Camera instance, float yaw, float pitch) {
      if (this.arizona$rotationEvent == null
         || this.arizona$rotationEvent.getYaw() == this.arizona$originalYaw && this.arizona$rotationEvent.getPitch() == this.arizona$originalPitch) {
         this.setRotation(yaw, pitch);
      } else {
         this.setRotation(this.arizona$rotationEvent.getYaw(), this.arizona$rotationEvent.getPitch());
      }
   }

   @Inject(
      method = {"update"},
      at = {@At("RETURN")}
   )
   private void onUpdateReturn(World area, Entity focusedEntity, boolean thirdPerson, boolean inverseView, float tickProgress, CallbackInfo ci) {
      CameraPositionEvent positionEvent = new CameraPositionEvent(this.getCameraPos(), tickProgress);
      EventManager.call(positionEvent);
      Vec3d position = positionEvent.getPosition();
      if (position != null) {
         ((CameraAccessor)this).invokeSetPos(position.x, position.y, position.z);
      }
      this.arizona$rotationEvent = null;
   }
}
