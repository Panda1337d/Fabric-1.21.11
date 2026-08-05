package ru.arizona.event.player;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.entity.Entity;
import ru.arizona.event.Event;

@Environment(EnvType.CLIENT)
public class AttackEvent extends Event {
   private Entity target;

   public Entity getTarget() {
      return this.target;
   }

   public void setTarget(Entity target) {
      this.target = target;
   }

   public AttackEvent(Entity target) {
      this.target = target;
   }
}
