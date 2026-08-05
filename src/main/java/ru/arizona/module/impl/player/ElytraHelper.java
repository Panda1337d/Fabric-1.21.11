package ru.arizona.module.impl.player;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket;
import net.minecraft.network.packet.c2s.play.CloseHandledScreenC2SPacket;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.screen.slot.SlotActionType;
import ru.arizona.Arizona;
import ru.arizona.event.EventInit;
import ru.arizona.event.lifecycle.ClientTickEvent;
import ru.arizona.module.api.Category;
import ru.arizona.module.api.IModule;
import ru.arizona.module.api.Module;
import ru.arizona.module.api.setting.Setting;
import ru.arizona.module.api.setting.impl.BindSettings;
import ru.arizona.util.other.StopWatch;
import ru.arizona.util.player.MovementManager;
import ru.arizona.event.player.EventMotion;

@IModule(name = "Элитра хелпер", description = "Свап элитры и фейерверков", category = Category.Player, bind = -1)
@Environment(EnvType.CLIENT)
public class ElytraHelper extends Module {
   public static BindSettings swapKey = new BindSettings("Swap Elytra", -1);
   public static BindSettings fireworkKeySetting = new BindSettings("Firework Rocket", -1);
   private final Map<Integer, Boolean> previousKeyStates = new HashMap<>();
   private final StopWatch armorWatch = new StopWatch();
   private final StopWatch fireworkWatch = new StopWatch();
   private boolean needRestoreMovement;
   private boolean armorActive;
   private boolean fireworkActive;
   private boolean armorHotbarMode;
   private boolean fireworkHotbarMode;
   private boolean armorSwapToElytra;
   private boolean armorSwapToChestplate;
   private boolean fireworkReturnAfterUse;
   private boolean wasSprinting;
   private int armorSwapSlot = -1;
   private int armorHotbarSlot = -1;
   private int originalInventorySlot = -1;
   private int originalSelectedSlot = -1;
   private int fireworkSlot = -1;
   private int oldSelectedFireworkSlot = -1;
   private int armorPhase;
   private int fireworkPhase;

   public ElytraHelper() {
      this.addSettings(new Setting[] { swapKey, fireworkKeySetting });
   }

   @EventInit
   public void onTick(EventMotion e) {
      if (mc.player == null || mc.world == null) {
         return;
      }

      boolean screenOpen = mc.currentScreen != null;
      this.handleKeyBinds(screenOpen);
      this.handleProcesses();
      this.handleMovement();
   }

   private void handleKeyBinds(boolean screenOpen) {
      int fireworkBind = fireworkKeySetting.get();
      boolean fireworkPressed = this.isBindPressed(fireworkBind);
      boolean wasFireworkPressed = this.previousKeyStates.getOrDefault(fireworkBind, false);
      if (fireworkPressed && !wasFireworkPressed && !this.fireworkActive && !this.armorActive && !screenOpen) {
         this.startFirework();
      }
      this.previousKeyStates.put(fireworkBind, fireworkPressed);

      int armorBind = swapKey.get();
      boolean armorPressed = this.isBindPressed(armorBind);
      boolean wasArmorPressed = this.previousKeyStates.getOrDefault(armorBind, false);
      if (armorPressed && !wasArmorPressed && !this.armorActive && !this.fireworkActive && !screenOpen) {
         this.startArmorSwap();
      }
      this.previousKeyStates.put(armorBind, armorPressed);
   }

   private boolean isBindPressed(int bind) {
      if (bind == -1 || mc.getWindow() == null) {
         return false;
      }

      if (bind <= -100) {
         return org.lwjgl.glfw.GLFW.glfwGetMouseButton(mc.getWindow().getHandle(), -100 - bind) == 1;
      }

      return org.lwjgl.glfw.GLFW.glfwGetKey(mc.getWindow().getHandle(), bind) == 1;
   }

   private void handleProcesses() {
      if (this.fireworkActive) {
         this.handleFirework();
      }

      if (this.armorActive) {
         this.handleArmorSwap();
      }
   }

   private void handleMovement() {
      boolean needsInventoryBypass = this.armorActive || (this.fireworkActive && !this.fireworkHotbarMode);
      if (needsInventoryBypass) {
         this.movementKeys().forEach(key -> key.setPressed(false));
         this.needRestoreMovement = true;
      } else if (this.needRestoreMovement) {
         if (mc.getWindow() != null) {
            this.movementKeys().forEach(key -> {
               int code = key.getDefaultKey().getCode();
               key.setPressed(net.minecraft.client.util.InputUtil.isKeyPressed(mc.getWindow(), code));
            });
         }
         this.needRestoreMovement = false;
      }
   }

   private List<KeyBinding> movementKeys() {
      return List.of(mc.options.forwardKey, mc.options.backKey, mc.options.leftKey, mc.options.rightKey, mc.options.jumpKey, mc.options.sprintKey);
   }

   private void startFirework() {
      if (mc.player.getEquippedStack(EquipmentSlot.CHEST).getItem() != Items.ELYTRA) {
         return;
      }

      int slot = this.findItemSlot(Items.FIREWORK_ROCKET);
      if (slot == -1) {
         return;
      }

      this.fireworkActive = true;
      this.fireworkWatch.reset();
      this.fireworkPhase = 0;
      this.oldSelectedFireworkSlot = mc.player.getInventory().getSelectedSlot();
      this.fireworkSlot = slot;
      this.fireworkHotbarMode = slot < 9;
      this.fireworkReturnAfterUse = true;
      this.wasSprinting = mc.player.isSprinting();
   }

   private void handleFirework() {
      if (mc.player == null || mc.getNetworkHandler() == null || mc.interactionManager == null) {
         this.stopFirework();
         return;
      }

      if (this.fireworkHotbarMode) {
         switch (this.fireworkPhase) {
            case 0 -> {
               mc.player.getInventory().setSelectedSlot(this.fireworkSlot);
               this.fireworkPhase = 1;
            }
            case 1 -> {
               mc.interactionManager.interactItem(mc.player, net.minecraft.util.Hand.MAIN_HAND);
               mc.player.swingHand(net.minecraft.util.Hand.MAIN_HAND);
               this.fireworkPhase = 2;
            }
            case 2 -> {
               if (this.oldSelectedFireworkSlot >= 0 && this.oldSelectedFireworkSlot != mc.player.getInventory().getSelectedSlot()) {
                  mc.player.getInventory().setSelectedSlot(this.oldSelectedFireworkSlot);
               }
               this.stopFirework();
            }
         }
      } else {
         switch (this.fireworkPhase) {
            case 0 -> {
               if (this.wasSprinting) {
                  mc.player.setSprinting(false);
               }
               this.fireworkPhase = 1;
            }
            case 1 -> {
               if (this.swapInventorySlotToHotbar(this.fireworkSlot, this.oldSelectedFireworkSlot)) {
                  this.fireworkPhase = 2;
               }
            }
            case 2 -> {
               if (this.wasSprinting) {
                  mc.player.setSprinting(true);
               }
               this.fireworkPhase = 3;
            }
            case 3 -> {
               mc.interactionManager.interactItem(mc.player, net.minecraft.util.Hand.MAIN_HAND);
               mc.player.swingHand(net.minecraft.util.Hand.MAIN_HAND);
               this.fireworkPhase = 4;
            }
            case 4 -> {
               if (this.wasSprinting) {
                  mc.player.setSprinting(false);
               }
               this.fireworkPhase = 5;
            }
            case 5 -> {
               if (this.swapHotbarSlotBack(this.fireworkSlot, this.oldSelectedFireworkSlot)) {
                  this.fireworkPhase = 6;
               }
            }
            case 6 -> {
               if (this.wasSprinting) {
                  mc.player.setSprinting(true);
               }
               this.stopFirework();
            }
         }
      }
   }

   private void startArmorSwap() {
      ItemStack chestStack = mc.player.getEquippedStack(EquipmentSlot.CHEST);
      boolean hasElytra = chestStack.getItem() == Items.ELYTRA;
      boolean hasChestplate = this.isChestplate(chestStack);
      int targetSlot = -1;
      if (hasElytra) {
         targetSlot = this.findChestplate();
         this.armorSwapToChestplate = true;
         this.armorSwapToElytra = false;
      } else if (hasChestplate || chestStack.isEmpty()) {
         targetSlot = this.findElytra();
         this.armorSwapToElytra = true;
         this.armorSwapToChestplate = false;
      }

      if (targetSlot == -1) {
         return;
      }

      this.armorActive = true;
      this.armorWatch.reset();
      this.armorPhase = 0;
      this.originalSelectedSlot = mc.player.getInventory().getSelectedSlot();
      this.armorSwapSlot = targetSlot;
      this.armorHotbarMode = targetSlot < 9;
      this.originalInventorySlot = targetSlot;
      this.wasSprinting = mc.player.isSprinting();
      if (this.armorHotbarMode) {
         this.armorHotbarSlot = targetSlot;
      } else {
         this.armorHotbarSlot = this.findTempHotbarSlot();
         if (this.armorHotbarSlot == -1) {
            this.stopArmor();
            return;
         }
      }
   }

   private void handleArmorSwap() {
      if (mc.player == null || mc.getNetworkHandler() == null || mc.interactionManager == null) {
         this.stopArmor();
         return;
      }

      if (this.armorHotbarMode) {
         switch (this.armorPhase) {
            case 0 -> {
               if (this.wasSprinting) {
                  mc.player.setSprinting(false);
               }
               this.armorPhase = 1;
            }
            case 1 -> {
               if (this.clickArmorSwap(6, this.armorSwapSlot)) {
                  this.armorPhase = 2;
               }
            }
            case 2 -> {
               if (this.wasSprinting) {
                  mc.player.setSprinting(true);
               }
               this.stopArmor();
            }
         }
      } else {
         switch (this.armorPhase) {
            case 0 -> {
               if (this.wasSprinting) {
                  mc.player.setSprinting(false);
               }
               this.armorPhase = 1;
            }
            case 1 -> {
               if (this.swapInventorySlotToHotbar(this.armorSwapSlot, this.armorHotbarSlot)) {
                  this.armorPhase = 2;
               }
            }
            case 2 -> {
               if (this.clickArmorSwap(6, this.armorHotbarSlot)) {
                  this.armorPhase = 3;
               }
            }
            case 3 -> {
               if (this.swapHotbarSlotBack(this.armorSwapSlot, this.armorHotbarSlot)) {
                  this.armorPhase = 4;
               }
            }
            case 4 -> {
               if (this.wasSprinting) {
                  mc.player.setSprinting(true);
               }
               this.stopArmor();
            }
         }
      }
   }

   private boolean clickArmorSwap(int slotId, int button) {
      mc.interactionManager.clickSlot(mc.player.playerScreenHandler.syncId, slotId, button, SlotActionType.SWAP, mc.player);
      return true;
   }

   private boolean swapInventorySlotToHotbar(int inventorySlot, int hotbarSlot) {
      mc.interactionManager.clickSlot(mc.player.playerScreenHandler.syncId, this.toScreenSlot(inventorySlot), hotbarSlot, SlotActionType.SWAP, mc.player);
      return true;
   }

   private boolean swapHotbarSlotBack(int inventorySlot, int hotbarSlot) {
      mc.interactionManager.clickSlot(mc.player.playerScreenHandler.syncId, this.toScreenSlot(inventorySlot), hotbarSlot, SlotActionType.SWAP, mc.player);
      return true;
   }

   private int findItemSlot(net.minecraft.item.Item item) {
      for (int i = 0; i < 36; i++) {
         ItemStack stack = mc.player.getInventory().getStack(i);
         if (!stack.isEmpty() && stack.isOf(item)) {
            return i;
         }
      }

      return -1;
   }

   private int toScreenSlot(int inventorySlot) {
      return inventorySlot < 9 ? inventorySlot + 36 : inventorySlot;
   }

   private int findElytra() {
      return this.findItemSlot(Items.ELYTRA);
   }

   private int findChestplate() {
      for (int i = 0; i < 36; i++) {
         ItemStack stack = mc.player.getInventory().getStack(i);
         if (this.isChestplate(stack)) {
            return i;
         }
      }

      return -1;
   }

   private int findTempHotbarSlot() {
      for (int i = 0; i < 9; i++) {
         if (mc.player.getInventory().getStack(i).isEmpty()) {
            return i;
         }
      }

      return mc.player.getInventory().getSelectedSlot();
   }

   private boolean isChestplate(ItemStack stack) {
      return !stack.isEmpty() && (stack.isOf(Items.DIAMOND_CHESTPLATE) || stack.isOf(Items.NETHERITE_CHESTPLATE) || stack.isOf(Items.IRON_CHESTPLATE)
            || stack.isOf(Items.GOLDEN_CHESTPLATE) || stack.isOf(Items.CHAINMAIL_CHESTPLATE) || stack.isOf(Items.LEATHER_CHESTPLATE));
   }


   private void stopFirework() {
      this.fireworkActive = false;
      this.fireworkHotbarMode = false;
      this.fireworkReturnAfterUse = false;
      this.fireworkPhase = 0;
      this.fireworkSlot = -1;
      this.oldSelectedFireworkSlot = -1;
   }

   private void stopArmor() {
      this.armorActive = false;
      this.armorHotbarMode = false;
      this.armorSwapToElytra = false;
      this.armorSwapToChestplate = false;
      this.armorPhase = 0;
      this.armorSwapSlot = -1;
      this.armorHotbarSlot = -1;
      this.originalInventorySlot = -1;
      this.originalSelectedSlot = -1;
   }

   @Override
   public void onDisable() {
      super.onDisable();
      MovementManager.getInstance().unlockMovement("ElytraHelper");
      this.needRestoreMovement = false;
      this.stopFirework();
      this.stopArmor();
   }
}
