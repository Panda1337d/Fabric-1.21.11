package ru.arizona.module.impl.misc;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.screen.slot.Slot;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import org.lwjgl.glfw.GLFW;
import ru.arizona.event.EventInit;
import ru.arizona.event.lifecycle.ClientTickEvent;
import ru.arizona.mixin.HandledScreenAccessor;
import ru.arizona.module.api.Category;
import ru.arizona.module.api.IModule;
import ru.arizona.module.api.Module;
import ru.arizona.module.api.setting.Setting;
import ru.arizona.module.api.setting.impl.SliderSetting;
import ru.arizona.util.other.TimerUtil;

@IModule(
   name = "Скроллер предметов",
   description = "Быстрое перемещение предметов в инвентаре (Shift+ЛКМ)",
   category = Category.Misc,
   bind = -1
)
@Environment(EnvType.CLIENT)
public class ItemScroller extends Module {
   public static SliderSetting delay = new SliderSetting("Задержка (мс)", 35.0F, 0.0F, 200.0F, 1.0F, false);
   public final TimerUtil time = new TimerUtil();
   private static ItemScroller instance;

   private int lastClickedSlotId = -1;
   private int lastScreenSyncId = -1;
   private boolean wasLeftPressed = false;
   private boolean wasRightPressed = false;

   public ItemScroller() {
      this.addSettings(new Setting[]{delay});
      instance = this;
      this.time.reset();
   }

   public static ItemScroller getInstance() {
      return instance;
   }

   @EventInit
   public void update(ClientTickEvent event) {
      if (mc.player == null || mc.currentScreen == null) {
         this.lastClickedSlotId = -1;
         return;
      }
      if (!(mc.currentScreen instanceof HandledScreen<?> screen)) {
         this.lastClickedSlotId = -1;
         return;
      }
      if (mc.getWindow() == null) {
         return;
      }
      long windowHandle = mc.getWindow().getHandle();
      boolean isShiftPressed = GLFW.glfwGetKey(windowHandle, GLFW.GLFW_KEY_LEFT_SHIFT) == GLFW.GLFW_PRESS
            || GLFW.glfwGetKey(windowHandle, GLFW.GLFW_KEY_RIGHT_SHIFT) == GLFW.GLFW_PRESS;
      boolean isLeftPressed = GLFW.glfwGetMouseButton(windowHandle, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
      boolean isRightPressed = GLFW.glfwGetMouseButton(windowHandle, GLFW.GLFW_MOUSE_BUTTON_RIGHT) == GLFW.GLFW_PRESS;

      // Reset the slot tracker when the user releases the mouse or stops holding shift,
      // or switches between screens. This ensures the next drag-pass starts fresh.
      int syncId = screen.getScreenHandler().syncId;
      if (!isShiftPressed || (!isLeftPressed && !isRightPressed) || syncId != this.lastScreenSyncId) {
         this.lastClickedSlotId = -1;
         this.lastScreenSyncId = syncId;
      }
      // Also reset if user just pressed the mouse button (new drag).
      if ((isLeftPressed && !this.wasLeftPressed) || (isRightPressed && !this.wasRightPressed)) {
         this.lastClickedSlotId = -1;
      }
      this.wasLeftPressed = isLeftPressed;
      this.wasRightPressed = isRightPressed;

      Slot slot = ((HandledScreenAccessor) screen).getHoveredSlot();
      if (slot == null || !slot.hasStack()) {
         return;
      }
      if (!isShiftPressed || (!isLeftPressed && !isRightPressed)) {
         return;
      }

      // If the cursor moved onto a new slot during a drag, click it immediately
      // (no throttle), so fast cursor sweeps never skip items. Re-clicks of the
      // same slot are still rate-limited by the configured delay.
      boolean isNewSlot = slot.id != this.lastClickedSlotId;
      boolean delayElapsed = this.time.hasTimeElapsed((long) delay.get());
      if (!isNewSlot && !delayElapsed) {
         return;
      }

      if (isLeftPressed) {
         mc.interactionManager.clickSlot(syncId, slot.id, 0, SlotActionType.QUICK_MOVE, mc.player);
      } else {
         mc.interactionManager.clickSlot(syncId, slot.id, 1, SlotActionType.THROW, mc.player);
      }
      this.lastClickedSlotId = slot.id;
      this.time.reset();
   }
}
