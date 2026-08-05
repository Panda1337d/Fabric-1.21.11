package ru.arizona.event.render;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.util.Hand;
import net.minecraft.client.util.math.MatrixStack;
import ru.arizona.event.Event;

@Environment(EnvType.CLIENT)
public class HandAnimationEvent extends Event {
   private MatrixStack matrices;
   private Hand hand;
   private float swingProgress;
   private float equipProgress;

   public HandAnimationEvent(MatrixStack matrices, Hand hand, float swingProgress) {
      this(matrices, hand, swingProgress, 0.0F);
   }

   public HandAnimationEvent(MatrixStack matrices, Hand hand, float swingProgress, float equipProgress) {
      this.matrices = matrices;
      this.hand = hand;
      this.swingProgress = swingProgress;
      this.equipProgress = equipProgress;
   }

   public MatrixStack getMatrices() {
      return this.matrices;
   }

   public Hand getHand() {
      return this.hand;
   }

   public float getSwingProgress() {
      return this.swingProgress;
   }

   public float getEquipProgress() {
      return this.equipProgress;
   }

   public void setMatrices(MatrixStack matrices) {
      this.matrices = matrices;
   }

   public void setHand(Hand hand) {
      this.hand = hand;
   }

   public void setSwingProgress(float swingProgress) {
      this.swingProgress = swingProgress;
   }

   public void setEquipProgress(float equipProgress) {
      this.equipProgress = equipProgress;
   }
}
