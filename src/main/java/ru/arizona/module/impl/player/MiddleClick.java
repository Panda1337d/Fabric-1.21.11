package ru.arizona.module.impl.player;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.util.Formatting;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.hit.HitResult;
import net.minecraft.text.Text;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult.Type;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.CloseHandledScreenC2SPacket;
import net.minecraft.screen.slot.SlotActionType;
import ru.arizona.Arizona;
import ru.arizona.event.EventInit;
import ru.arizona.event.input.KeyInputEvent;
import ru.arizona.event.input.MouseButtonEvent;
import ru.arizona.event.impl.EventPacket;
import ru.arizona.event.player.EventMotion;
import ru.arizona.event.player.EventInput;
import ru.arizona.module.api.Category;
import ru.arizona.module.api.IModule;
import ru.arizona.module.api.Module;
import ru.arizona.module.api.setting.Setting;
import ru.arizona.module.api.setting.impl.BindSettings;
import ru.arizona.module.api.setting.impl.BooleanSetting;
import ru.arizona.module.impl.combat.HitAura;
import ru.arizona.util.other.StopWatchShadow;
import ru.arizona.util.render.utils.SoundUtil;
import ru.arizona.util.render.utils.KeyUtil;
import org.lwjgl.glfw.GLFW;
import net.minecraft.client.option.KeyBinding;

@IModule(
   name = "Добалвение по кнопке",
   category = Category.Player,
   description = "Allows you to look through the blocks",
   bind = -1
)
@Environment(EnvType.CLIENT)
public class MiddleClick extends Module {
   public static BooleanSetting pearl = new BooleanSetting("Pearl", true);
   public static BindSettings pearlkey = new BindSettings("Pearl Key", -1).hidden(() -> !pearl.get());
   public static BooleanSetting friend = new BooleanSetting("Friend", true);
   public static BindSettings friendkey = new BindSettings("Friend Key", -1).hidden(() -> !friend.get());
   private final StopWatchShadow swapWatchK = new StopWatchShadow();

    private enum Phase {
        IDLE, PRE_SWAP, 
        SWAP_TO_HAND_1, SWAP_TO_HAND_2, SWAP_TO_HAND_3, 
        USE, 
        SWAP_BACK_1, SWAP_BACK_2, SWAP_BACK_3, 
        RESUMING
    }

    private Phase phase = Phase.IDLE;
    private final StopWatchShadow phaseTimer = new StopWatchShadow();
    private long delayMs = 0;
    private int savedSlot = -1;
    private int sourceSlot = -1;
    private boolean fromInventory;
    private boolean sprintDisabled;


   public MiddleClick() {
      this.addSettings(new Setting[]{pearl, pearlkey, friend, friendkey});
   }

   @EventInit
   public void onKey(KeyInputEvent e) {
      if (pearl.get() && e.key() == pearlkey.get() && this.swapWatchK.hasTimeElapsed(200L) && this.phase == Phase.IDLE && mc.currentScreen == null) {
         this.startPearlAction();
      }

      if (friend.get() && e.key() == friendkey.get() && this.swapWatchK.hasTimeElapsed(200L)) {
         this.handleFriendAction();
      }
   }

   @EventInit
   public void onMouse(MouseButtonEvent event) {
      if (pearl.get() && event.isPress() && KeyUtil.mouseButtonToKey(event.button()) == pearlkey.get() && this.swapWatchK.hasTimeElapsed(200L) && this.phase == Phase.IDLE && mc.currentScreen == null) {
         this.startPearlAction();
      }

      if (friend.get() && event.isPress() && KeyUtil.mouseButtonToKey(event.button()) == friendkey.get() && this.swapWatchK.hasTimeElapsed(200L)) {
         this.handleFriendAction();
      }
   }

    @EventInit
    public void onTick(EventMotion event) {
       if (mc.player == null || mc.world == null || mc.interactionManager == null) {
          this.resetState();
          return;
       }

        if (this.phase != Phase.IDLE) {
            mc.options.sprintKey.setPressed(false);
            mc.player.setSprinting(false);
            if (this.fromInventory) {
                ru.arizona.util.player.MovementManager.getInstance().lockMovement("MiddleClick");
            }
        } else {
            return;
        }

        if (!this.phaseTimer.hasTimeElapsed(this.delayMs)) {
            return;
        }
        this.processTick();
    }

   @EventInit
   public void onInput(EventInput event) {
   }

    private void startPhase(Phase newPhase, long ms) {
       this.phase = newPhase;
       this.delayMs = ms;
       this.phaseTimer.reset();
    }

    private void startPearlAction() {
       if (mc.player == null || mc.interactionManager == null || mc.getNetworkHandler() == null) {
          return;
       }

       this.savedSlot = mc.player.getInventory().getSelectedSlot();

       int foundSlot = this.findPearlSlot();
       if (foundSlot == -1) {
          return;
       }

       this.sourceSlot = foundSlot;
       this.fromInventory = foundSlot >= 9;

       mc.options.sprintKey.setPressed(false);
       mc.player.setSprinting(false);
       if (this.fromInventory) {
           ru.arizona.util.player.MovementManager.getInstance().lockMovement("MiddleClick");
       }

         if (!this.fromInventory) {
            mc.player.getInventory().setSelectedSlot(foundSlot);
            this.startPhase(Phase.USE, 0L);
         } else {
            this.startPhase(Phase.SWAP_TO_HAND_1, 50L);
         }

       this.swapWatchK.reset();
    }

    private void processTick() {
       if (mc.player == null || mc.interactionManager == null || mc.currentScreen != null) {
          this.resetState();
          return;
       }

       long delay = 35L;

       switch (this.phase) {
           case SWAP_TO_HAND_1 -> {
              if (this.fromInventory) mc.interactionManager.clickSlot(0, this.sourceSlot, 0, net.minecraft.screen.slot.SlotActionType.PICKUP, mc.player);
              this.startPhase(Phase.SWAP_TO_HAND_2, 50L);
           }
           case SWAP_TO_HAND_2 -> {
              if (this.fromInventory) mc.interactionManager.clickSlot(0, this.savedSlot + 36, 0, net.minecraft.screen.slot.SlotActionType.PICKUP, mc.player);
              this.startPhase(Phase.SWAP_TO_HAND_3, 50L);
           }
           case SWAP_TO_HAND_3 -> {
              if (this.fromInventory) mc.interactionManager.clickSlot(0, this.sourceSlot, 0, net.minecraft.screen.slot.SlotActionType.PICKUP, mc.player);
              this.startPhase(Phase.USE, delay);
           }
           case USE -> {
              this.simulateRightClick();
              this.startPhase(this.fromInventory ? Phase.SWAP_BACK_1 : Phase.SWAP_BACK_3, delay);
           }
           case SWAP_BACK_1 -> {
              if (this.fromInventory) mc.interactionManager.clickSlot(0, this.sourceSlot, 0, net.minecraft.screen.slot.SlotActionType.PICKUP, mc.player);
              this.startPhase(Phase.SWAP_BACK_2, 50L);
           }
           case SWAP_BACK_2 -> {
              if (this.fromInventory) mc.interactionManager.clickSlot(0, this.savedSlot + 36, 0, net.minecraft.screen.slot.SlotActionType.PICKUP, mc.player);
              this.startPhase(Phase.SWAP_BACK_3, 50L);
           }
           case SWAP_BACK_3 -> {
              if (this.fromInventory) {
                 mc.interactionManager.clickSlot(0, this.sourceSlot, 0, net.minecraft.screen.slot.SlotActionType.PICKUP, mc.player);
              } else if (this.savedSlot >= 0 && this.sourceSlot != this.savedSlot) {
                 mc.player.getInventory().setSelectedSlot(this.savedSlot);
              }
              this.startPhase(Phase.RESUMING, 0L);
           }
           case RESUMING -> {
              ru.arizona.util.player.MovementManager.getInstance().unlockMovement("MiddleClick");
              this.resetState();
           }
          default -> {
             this.resetState();
          }
       }
    }

   public boolean isBypassing() {
      return false;
   }

    private void simulateRightClick() {
       if (mc.interactionManager == null || mc.player == null) return;
       boolean wasSprinting = mc.player.isSprinting();
       if (wasSprinting) {
           mc.getNetworkHandler().sendPacket(new net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket(mc.player, net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket.Mode.STOP_SPRINTING));
       }
       boolean used = false;
       if (mc.crosshairTarget != null) {
           if (mc.crosshairTarget.getType() == net.minecraft.util.hit.HitResult.Type.BLOCK) {
               net.minecraft.util.hit.BlockHitResult blockHit = (net.minecraft.util.hit.BlockHitResult) mc.crosshairTarget;
               net.minecraft.util.ActionResult result = mc.interactionManager.interactBlock(mc.player, net.minecraft.util.Hand.MAIN_HAND, blockHit);
               if (result.isAccepted()) used = true;
           } else if (mc.crosshairTarget.getType() == net.minecraft.util.hit.HitResult.Type.ENTITY) {
               net.minecraft.util.hit.EntityHitResult entityHit = (net.minecraft.util.hit.EntityHitResult) mc.crosshairTarget;
               net.minecraft.util.ActionResult result = mc.interactionManager.interactEntity(mc.player, entityHit.getEntity(), net.minecraft.util.Hand.MAIN_HAND);
               if (result.isAccepted()) used = true;
           }
       }
       if (!used) {
           mc.interactionManager.interactItem(mc.player, net.minecraft.util.Hand.MAIN_HAND);
       }
       mc.player.swingHand(net.minecraft.util.Hand.MAIN_HAND);
       if (wasSprinting) {
           mc.getNetworkHandler().sendPacket(new net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket(mc.player, net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket.Mode.START_SPRINTING));
       }
       ((ru.arizona.mixin.MinecraftClientAccessor) mc).setItemUseCooldown(0);
    }

   private void restoreKey(KeyBinding key, long handle) {
      int code = key.getDefaultKey().getCode();
      key.setPressed(GLFW.glfwGetKey(handle, code) == GLFW.GLFW_PRESS);
   }

   private int findPearlSlot() {
      for (int i = 0; i < 36; i++) {
         ItemStack stack = mc.player.getInventory().getStack(i);
         if (!stack.isEmpty() && stack.isOf(Items.ENDER_PEARL)) {
            return i;
         }
      }
      return -1;
   }

    private void resetState() {
       this.phase = Phase.IDLE;
       this.delayMs = 0;
       this.fromInventory = false;
       this.sprintDisabled = false;
       this.sourceSlot = -1;
       this.savedSlot = -1;

       if (mc.options != null && mc.options.useKey != null && mc.getWindow() != null) {
          long handle = mc.getWindow().getHandle();
          this.restoreKey(mc.options.useKey, handle);
       }
    }

   private void handleFriendAction() {
      if (HitAura.target != null) {
         return;
      }

      HitResult hitResult = mc.crosshairTarget;
      if (hitResult == null || hitResult.getType() != Type.ENTITY) {
         return;
      }

      if (!(((EntityHitResult)hitResult).getEntity() instanceof PlayerEntity player)) {
         return;
      }

      String name = player.getName().getString();
      if (!Arizona.get.friendManager.isFriend(name)) {
         Text msg = Text.literal("Friend - ")
            .formatted(Formatting.WHITE)
            .append(Text.literal(name).formatted(Formatting.GREEN))
            .append(Text.literal(" added").formatted(Formatting.GRAY));
         mc.player.sendMessage(msg, false);
         Arizona.get.friendManager.add(name);
         SoundUtil.playSound_wav("add", 0.5F);
      } else {
         Text msg = Text.literal("Friend - ")
            .formatted(Formatting.WHITE)
            .append(Text.literal(name).formatted(Formatting.RED))
            .append(Text.literal(" removed").formatted(Formatting.GRAY));
         mc.player.sendMessage(msg, false);
         Arizona.get.friendManager.remove(name);
         SoundUtil.playSound_wav("remove", 0.5F);
      }

      this.swapWatchK.reset();
   }

   @Override
   public void onDisable() {
      super.onDisable();
      this.resetState();
   }
}
