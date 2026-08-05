package ru.arizona.event.player;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import ru.arizona.event.Event;

@Environment(EnvType.CLIENT)
public class UsingItemEvent extends Event {
   byte type;

   public byte getType() {
      return this.type;
   }

   public void setType(byte type) {
      this.type = type;
   }

   public UsingItemEvent(byte type) {
      this.type = type;
   }
}
