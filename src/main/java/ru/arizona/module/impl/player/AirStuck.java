package ru.arizona.module.impl.player;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.CloseHandledScreenC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.math.Vec3d;
import net.minecraft.text.Text;
import net.minecraft.network.packet.Packet;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import ru.arizona.util.other.StopWatch;
import ru.arizona.event.EventInit;
import ru.arizona.event.impl.EventPacket;
import ru.arizona.event.lifecycle.ClientTickEvent;
import ru.arizona.event.player.EventInput;
import ru.arizona.module.api.Category;
import ru.arizona.module.api.IModule;
import ru.arizona.module.api.Module;
import ru.arizona.module.api.setting.Setting;
import ru.arizona.module.api.setting.impl.BooleanSetting;
import ru.arizona.module.api.setting.impl.ModeSetting;

@IModule(name = "Аир Стак", description = "Freezes your position and suspends you in mid-air", category = Category.Player, bind = -1)
@Environment(EnvType.CLIENT)
public class AirStuck extends Module {
   private final ModeSetting mode = new ModeSetting("Mode", "Grim", "Grim", "FunTime");
   private final BooleanSetting fallCheck = new BooleanSetting("Fall Check", true).hidden(() -> !this.mode.is("FunTime"));
   private final BooleanSetting swapElytra = new BooleanSetting("Swap Elytra", true);

   private Vec3d savedVelocity = Vec3d.ZERO;
   private boolean frozen = false;
   private final Queue<Packet<?>> packets = new ConcurrentLinkedQueue<>();
   private final StopWatch stopWatch = new StopWatch();

   public AirStuck() {
      this.addSettings(new Setting[] { this.mode, this.fallCheck, this.swapElytra });
   }

   @Override
   public void onEnable() {
      super.onEnable();
      this.frozen = false;
      this.stopWatch.reset();
      this.packets.clear();
      
      if (mc.player == null) {
         return;
      }

      if (this.mode.is("FunTime")) {
         if (mc.player.isOnGround() && this.fallCheck.get()) {
            mc.player.sendMessage(Text.literal("Вам нужно находиться в воздухе"), false);
            this.toggle();
            return;
         }
         this.freeze();
      }

      if (this.swapElytra.get()) {
         this.swapChestEquipment();
      }
   }

   @Override
   public void onDisable() {
      super.onDisable();
      this.frozen = false;
      if (mc.player == null) {
         return;
      }

      if (!this.packets.isEmpty()) {
         for (Packet<?> packet : this.packets) {
            if (mc.getNetworkHandler() != null) {
               mc.getNetworkHandler().sendPacket(packet);
            }
         }
         this.packets.clear();
      }

      mc.player.setNoGravity(false);
      if (this.savedVelocity != null) {
         mc.player.setVelocity(this.savedVelocity);
      }
   }

   private void freeze() {
      this.savedVelocity = mc.player.getVelocity();
      mc.player.setNoGravity(true);
      this.frozen = true;
   }

   private void swapChestEquipment() {
      ItemStack chestStack = mc.player.getEquippedStack(EquipmentSlot.CHEST);
      if (!chestStack.isOf(Items.ELYTRA)) {
         return;
      }

      int chestplateSlot = this.findChestArmorSlot();
      if (chestplateSlot != -1) {
         this.doSwap(chestplateSlot);
      }
   }

   private int findChestArmorSlot() {
      for (int i = 0; i < 36; i++) {
         if (this.isChestplate(mc.player.getInventory().getStack(i))) {
            return i;
         }
      }

      return -1;
   }

   private boolean isChestplate(ItemStack stack) {
      return !stack.isEmpty()
         && (stack.isOf(Items.NETHERITE_CHESTPLATE)
            || stack.isOf(Items.DIAMOND_CHESTPLATE)
            || stack.isOf(Items.IRON_CHESTPLATE)
            || stack.isOf(Items.GOLDEN_CHESTPLATE)
            || stack.isOf(Items.CHAINMAIL_CHESTPLATE)
            || stack.isOf(Items.LEATHER_CHESTPLATE));
   }

   private void doSwap(int slot) {
      int syncId = mc.player.playerScreenHandler.syncId;
      if (slot >= 0 && slot < 9) {
         mc.interactionManager.clickSlot(syncId, 6, slot, SlotActionType.SWAP, mc.player);
      } else {
         mc.interactionManager.clickSlot(syncId, slot, 0, SlotActionType.SWAP, mc.player);
         mc.interactionManager.clickSlot(syncId, 6, 0, SlotActionType.SWAP, mc.player);
         mc.interactionManager.clickSlot(syncId, slot, 0, SlotActionType.SWAP, mc.player);
      }

      mc.player.networkHandler.sendPacket(new CloseHandledScreenC2SPacket(syncId));
   }

   @EventInit
   public void onInput(EventInput event) {
      if (this.frozen) {
         event.setForward(0.0F);
         event.setStrafe(0.0F);
         event.setJump(false);
         event.setSneak(false);
         event.setSneakSlowDownMultiplier(0.0D);
      }
   }

   @EventInit
   public void onTick(ClientTickEvent event) {
      if (mc.player == null) {
         return;
      }

      if (this.mode.is("FunTime") && this.stopWatch.finished(28000)) {
         mc.player.sendMessage(Text.literal("§c[AirStuck] Автоматически выключен (защита от кика)"), false);
         this.toggle();
         return;
      }

      if (this.mode.is("Grim") && !this.frozen && mc.player.fallDistance > 0.0F && mc.player.getVelocity().y < 0.0) {
         this.freeze();
      }

      if (this.frozen) {
         mc.player.setVelocity(0.0, 0.0, 0.0);
         mc.player.setNoGravity(true);
      }
   }

   @EventInit
   public void onPacket(EventPacket event) {
      if (!this.frozen || !event.isSend() || mc.player == null) {
         return;
      }

      if (this.mode.is("FunTime")) {
         if (event.getPacket() instanceof PlayerMoveC2SPacket) {
            event.cancel();
         } else {
            this.packets.add(event.getPacket());
            event.cancel();
         }
      } else if (this.mode.is("Grim")) {
         if (event.getPacket() instanceof PlayerMoveC2SPacket packet) {
            event.cancel();
         }
      }
   }
}