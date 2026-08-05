package ru.arizona.event.player;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import ru.arizona.event.Event;

@Environment(EnvType.CLIENT)
public class SlowWalkingEvent extends Event {
   private float moveForward;
   private float moveStrafe;

   public SlowWalkingEvent(float moveForward, float moveStrafe) {
      this.moveForward = moveForward;
      this.moveStrafe = moveStrafe;
   }


   public float getMoveForward() {
      return this.moveForward;
   }

   public float getMoveStrafe() {
      return this.moveStrafe;
   }

   public void setMoveForward(float moveForward) {
      this.moveForward = moveForward;
   }

   public void setMoveStrafe(float moveStrafe) {
      this.moveStrafe = moveStrafe;
   }
}
