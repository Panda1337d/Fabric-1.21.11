package ru.arizona.module.impl.combat;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.util.Formatting;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.text.Text;
import net.minecraft.text.TextColor;
import net.minecraft.network.packet.c2s.play.CloseHandledScreenC2SPacket;
import ru.arizona.Arizona;
import ru.arizona.event.EventInit;
import ru.arizona.event.input.KeyInputEvent;
import ru.arizona.event.input.MouseButtonEvent;
import ru.arizona.event.lifecycle.ClientTickEvent;
import ru.arizona.module.api.Category;
import ru.arizona.module.api.IModule;
import ru.arizona.module.api.Module;
import ru.arizona.module.api.setting.Setting;
import ru.arizona.module.api.setting.impl.BindSettings;
import ru.arizona.module.api.setting.impl.BooleanSetting;
import ru.arizona.module.api.setting.impl.ModeSetting;
import ru.arizona.module.impl.visuals.Hud;
import ru.arizona.util.other.StopWatchShadow;
import ru.arizona.util.player.InvUtil;
import ru.arizona.util.player.MovementManager;
import ru.arizona.util.render.core.Renderer2D;
import ru.arizona.util.render.utils.KeyUtil;

@IModule(name = "Авто Свап", description = "Быстрая автоматическая замена предметов в второй руке", category = Category.Combat, bind = -1)
@Environment(EnvType.CLIENT)
public class AutoSwap extends Module {
   public static ModeSetting firstItemSetting = new ModeSetting("Первый предмет", "Сфера", "Гэппл", "Щит", "Сфера",
         "Тотем");
   public static ModeSetting secondItemSetting = new ModeSetting("Второй предмет", "Тотем 2", "Гэппл 2", "Щит 2",
         "Сфера 2", "Тотем 2");
   public static BindSettings bind = new BindSettings("Бинд", -1);
   public static BindSettings cerberusBind = new BindSettings("Бинд Цербера", -1);
   public static BooleanSetting swaprender = new BooleanSetting("Индикатор свапа", true);
   public static BooleanSetting onlyEnchanted = new BooleanSetting("Только зачарованные тотемы", false);
   private boolean swap;
   private boolean cerberusSwap;
   private boolean hand;
   private final StopWatchShadow swapWatch = new StopWatchShadow();
   private final StopWatchShadow swapWatchK = new StopWatchShadow();
   private boolean bypassActive;
   private boolean bypassSwapped;
   private int bypassSlot = -1;
   private String bypassItemName = "";
   private ItemStack bypassItemStack = ItemStack.EMPTY;

   public AutoSwap() {
      this.addSettings(
            new Setting[] { firstItemSetting, secondItemSetting, bind, cerberusBind, swaprender, onlyEnchanted });
   }

   @EventInit
   public void update(ClientTickEvent event) {
      ScreenHandler screenHandler = mc.player.currentScreenHandler;
      if (this.bypassActive) {
         if (!this.bypassSwapped && this.bypassSlot != -1) {
            mc.interactionManager
                  .clickSlot(screenHandler.syncId, this.bypassSlot < 9 ? this.bypassSlot + 36 : this.bypassSlot, 40,
                        SlotActionType.SWAP, mc.player);
            mc.player.networkHandler.sendPacket(new CloseHandledScreenC2SPacket(screenHandler.syncId));
            if (swaprender.get() && mc.player != null) {
               Hud hud = Arizona.get.manager.get(Hud.class);
               String cleanName = this.bypassItemName.replaceAll("(?i)§[0-9A-FK-OR]", "");
               if (hud != null && !this.bypassItemStack.isEmpty()) {
                  Text itemName = this.bypassItemStack.getName();
                  hud.showItemNotification(this.bypassItemStack, "АвтоСвап: заменено на", cleanName, 1200L,
                        resolveNameColor(itemName));
               } else if (hud != null) {
                  hud.showNotification("warn", "АвтоСвап: заменено на " + cleanName, 1200L,
                        Renderer2D.ColorUtil.getTextTwoColor(1, 1));
               }
            }

            this.bypassSwapped = true;
         }

         if (this.swapWatch.hasTimeElapsed(1L)) {
            MovementManager.getInstance().unlockMovement("AutoSwap");
            this.bypassActive = false;
            this.bypassSwapped = false;
            this.bypassSlot = -1;
            this.bypassItemStack = ItemStack.EMPTY;
         }
         return;
      }

      if (this.cerberusSwap) {
         int cerberusSlot = findCerberusSphere();
         if (cerberusSlot != -1) {
            ItemStack stack = mc.player.getInventory().getStack(cerberusSlot);
            MovementManager.getInstance().lockMovement("AutoSwap");
            this.bypassActive = true;
            this.bypassSwapped = false;
            this.bypassSlot = cerberusSlot;
            this.bypassItemStack = stack.copy();
            this.bypassItemName = stack.isEmpty() ? "Cerberus Sphere" : stack.getName().getString();
            this.swapWatch.reset();
         }
         this.cerberusSwap = false;
      } else if (this.swap && this.hand) {
         if (firstItemSetting.get().equals("Сфера")) {
            this.swap(Items.PLAYER_HEAD, "Сфера", false);
         } else if (firstItemSetting.get().equals("Тотем")) {
            this.swap(Items.TOTEM_OF_UNDYING, "Тотем", onlyEnchanted.get());
         } else if (firstItemSetting.get().equals("Гэппл")) {
            this.swap(Items.GOLDEN_APPLE, "Гэппл", false);
         } else if (firstItemSetting.get().equals("Щит")) {
            this.swap(Items.SHIELD, "Щит", false);
         }

         this.hand = false;
      } else if (this.swap) {
         if (secondItemSetting.get().equals("Сфера 2")) {
            this.swap(Items.PLAYER_HEAD, "Сфера", false);
         } else if (secondItemSetting.get().equals("Гэппл 2")) {
            this.swap(Items.GOLDEN_APPLE, "Гэппл", false);
         } else if (secondItemSetting.get().equals("Тотем 2")) {
            this.swap(Items.TOTEM_OF_UNDYING, "Тотем", onlyEnchanted.get());
         } else if (secondItemSetting.get().equals("Щит 2")) {
            this.swap(Items.SHIELD, "Щит", false);
         }

         this.hand = true;
      }
   }

   @EventInit
   public void input(KeyInputEvent event) {
      if (mc.currentScreen == null && this.swapWatchK.hasTimeElapsed(200L)) {
         if (event.key() == bind.get()) {
            this.swap = true;
            this.swapWatchK.reset();
         } else if (event.key() == cerberusBind.get()) {
            this.cerberusSwap = true;
            this.swapWatchK.reset();
         }
      }
   }

   @EventInit
   public void input(MouseButtonEvent event) {
      if (mc.currentScreen == null && event.isPress() && this.swapWatchK.hasTimeElapsed(200L)) {
         int key = KeyUtil.mouseButtonToKey(event.button());
         if (key == bind.get()) {
            this.swap = true;
            this.swapWatchK.reset();
         } else if (key == cerberusBind.get()) {
            this.cerberusSwap = true;
            this.swapWatchK.reset();
         }
      }
   }

   private void swap(Item item, String itemName, boolean onlyEnchanted) {
      int slot = item == Items.TOTEM_OF_UNDYING ? InvUtil.find(item, false, onlyEnchanted) : InvUtil.find(item);
      if (slot != -1) {
         ItemStack stack = mc.player.getInventory().getStack(slot);
         MovementManager.getInstance().lockMovement("AutoSwap");
         this.bypassActive = true;
         this.bypassSwapped = false;
         this.bypassSlot = slot;
         this.bypassItemStack = stack.copy();
         this.bypassItemName = stack.isEmpty() ? itemName : stack.getName().getString();
         this.swapWatch.reset();
      }

      this.swap = false;
   }

   @Override
   public void onDisable() {
      super.onDisable();
      MovementManager.getInstance().unlockMovement("AutoSwap");
      this.bypassItemStack = ItemStack.EMPTY;
   }

   private static int resolveNameColor(Text text) {
      int color = findColor(text);
      return color != 0 ? color : 0xFFFFFFFF;
   }

   private static int findColor(Text text) {
      if (text == null) {
         return 0;
      }
      TextColor color = text.getStyle().getColor();
      if (color != null) {
         return color.getRgb();
      }
      for (Text sibling : text.getSiblings()) {
         int siblingColor = findColor(sibling);
         if (siblingColor != 0) {
            return siblingColor;
         }
      }
      return 0;
   }

   private int findCerberusSphere() {
      if (mc.player == null)
         return -1;
      for (int i = 0; i < 36; i++) {
         ItemStack stack = mc.player.getInventory().getStack(i);
         if (!stack.isEmpty()) {
            String nameString = stack.getName().getString();
            if (nameString.contains("Цербер") || nameString.contains("Цербера") ||
                  nameString.contains("Cerberus Sphere") || nameString.contains("Sphere") ||
                  nameString.contains("Cerberus")) {
               return i;
            }
         }
      }
      return -1;
   }
}