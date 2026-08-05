package ru.arizona.event.player;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.screen.Screen;
import ru.arizona.event.Event;

@Environment(EnvType.CLIENT)
public class ScreenCloseEvent extends Event {
   private Screen screen;
   private int windowId;

   public Screen getScreen() {
      return this.screen;
   }

   public int getWindowId() {
      return this.windowId;
   }

   public ScreenCloseEvent(Screen screen, int windowId) {
      this.screen = screen;
      this.windowId = windowId;
   }
}
