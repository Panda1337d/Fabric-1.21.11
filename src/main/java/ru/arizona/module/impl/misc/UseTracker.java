package ru.arizona.module.impl.misc;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.thrown.PotionEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.consume.UseAction;
import net.minecraft.network.packet.s2c.play.EntityStatusS2CPacket;
import net.minecraft.network.packet.s2c.play.ItemPickupAnimationS2CPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Box;
import ru.arizona.Arizona;
import ru.arizona.event.EventInit;
import ru.arizona.event.impl.EventPacket;
import ru.arizona.event.lifecycle.ClientTickEvent;
import ru.arizona.module.api.Category;
import ru.arizona.module.api.IModule;
import ru.arizona.module.api.Module;
import ru.arizona.module.api.setting.Setting;
import ru.arizona.module.api.setting.impl.BooleanSetting;
import ru.arizona.module.api.setting.impl.SliderSetting;
import ru.arizona.module.impl.visuals.Hud;

@IModule(name = "Трекер использования", description = "Tracks and alerts when other players use, pop, or pick up items", category = Category.Misc, bind = -1)
@Environment(EnvType.CLIENT)
public class UseTracker extends Module {
   private final BooleanSetting trackPickup = new BooleanSetting("Подбор предметов", true);
   private final BooleanSetting trackUse = new BooleanSetting("Использование предметов", true);
   private final BooleanSetting trackTotem = new BooleanSetting("Cнесение тотемы", true);
   private final BooleanSetting trackPotions = new BooleanSetting("Взрывных зелий", true);
   private final SliderSetting potionRadius = new SliderSetting("Радиус зельев", 100.0F, 10.0F, 100.0F, 1.0F, false)
         .hidden(() -> !trackPotions.get());

   private final Map<UUID, TrackedUse> trackedUses = new ConcurrentHashMap<>();
   private final Map<UUID, Long> recentUseLogs = new ConcurrentHashMap<>();
   private final Map<Integer, PotionData> trackedPotions = new HashMap<>();

   private static final String[] ALLOWED_PICKUP_KEYWORDS = {
      "netherite", "kit", "sphere", "charm", "potion", "crossbow", "elytra", "firework", "apple", "gapple", "trident"
   };

   public UseTracker() {
      this.addSettings(new Setting[] { trackPickup, trackUse, trackTotem, trackPotions, potionRadius });
   }

   @Override
   public void onDisable() {
      trackedUses.clear();
      recentUseLogs.clear();
      trackedPotions.clear();
      super.onDisable();
   }

   @EventInit
   public void onTick(ClientTickEvent event) {
      if (mc.world == null || mc.player == null) {
         return;
      }
      long now = System.currentTimeMillis();

      if (trackUse.get()) {
         for (PlayerEntity player : mc.world.getPlayers()) {
            if (player == mc.player) {
               continue;
            }
            UUID playerId = player.getUuid();
            if (player.isUsingItem()) {
               ItemStack activeStack = player.getActiveItem();
               if (!activeStack.isEmpty()) {
                  TrackedUse trackedUse = trackedUses.get(playerId);
                  boolean offHand = player.getActiveHand() == Hand.OFF_HAND;
                  if (trackedUse == null
                        || !ItemStack.areItemsAndComponentsEqual(trackedUse.stack(), activeStack)
                        || trackedUse.offHand() != offHand) {
                     trackedUses.put(playerId, new TrackedUse(activeStack.copy(), now, now, 1, offHand));
                  } else {
                     trackedUses.put(playerId, trackedUse.advance(now));
                  }
               }
            }
         }

         Set<UUID> completedUses = new HashSet<>();
         for (Map.Entry<UUID, TrackedUse> entry : trackedUses.entrySet()) {
            PlayerEntity player = mc.world.getPlayerByUuid(entry.getKey());
            if (player == null) {
               completedUses.add(entry.getKey());
               continue;
            }
            if (player.isUsingItem()) {
               continue;
            }
            TrackedUse trackedUse = entry.getValue();
            if (isConfirmedUseCompletion(player, trackedUse)) {
               addUseLog(player, trackedUse.stack());
            }
            completedUses.add(entry.getKey());
         }
         for (UUID playerId : completedUses) {
            trackedUses.remove(playerId);
         }
      } else {
         trackedUses.clear();
      }

      trackedUses.entrySet().removeIf(entry -> mc.world.getPlayerByUuid(entry.getKey()) == null || now - entry.getValue().lastSeenTime() > 1500L);
      recentUseLogs.entrySet().removeIf(entry -> now - entry.getValue() > 1500L);

      if (!trackPotions.get()) {
         trackedPotions.clear();
         return;
      }

      Set<Integer> currentPotions = new HashSet<>();
      float radius = potionRadius.get();
      for (Entity entity : mc.world.getEntities()) {
         if (!(entity instanceof PotionEntity potion)) {
            continue;
         }
         if (mc.player.distanceTo(potion) > radius) {
            continue;
         }
         int entityId = potion.getId();
         currentPotions.add(entityId);
         PotionData data = trackedPotions.get(entityId);
         if (data == null) {
            trackedPotions.put(entityId, new PotionData(potion.getStack().copy(), potion.getX(), potion.getY(), potion.getZ()));
         } else {
            data.lastX = potion.getX();
            data.lastY = potion.getY();
            data.lastZ = potion.getZ();
         }
      }

      Set<Integer> removedPotions = new HashSet<>(trackedPotions.keySet());
      removedPotions.removeAll(currentPotions);
      for (int entityId : removedPotions) {
         PotionData data = trackedPotions.remove(entityId);
         if (data == null || data.stack.isEmpty()) {
            continue;
         }
         Box hitBox = new Box(data.lastX - 4.0, data.lastY - 2.0, data.lastZ - 4.0, data.lastX + 4.0, data.lastY + 2.0, data.lastZ + 4.0);
         for (LivingEntity living : mc.world.getEntitiesByClass(LivingEntity.class, hitBox, e -> e instanceof PlayerEntity)) {
            if (!(living instanceof PlayerEntity player) || player == mc.player) {
               continue;
            }
            double dx = player.getX() - data.lastX;
            double dz = player.getZ() - data.lastZ;
            double distance = Math.sqrt(dx * dx + dz * dz);
            if (distance > 4.0) {
               continue;
            }
            int chance = (int) Math.round(Math.max(0.0, 1.0 - distance / 4.0) * 100.0);
            postItemNotification(player.getName().getString(), "received", 0x55C1FF, data.stack, " (" + chance + "%)");
         }
      }
   }

   @EventInit
   public void onPacketReceive(EventPacket event) {
      if (mc.world == null || mc.player == null || event.isSend()) {
         return;
      }

      if (trackPickup.get() && event.getPacket() instanceof ItemPickupAnimationS2CPacket packet) {
         Entity itemEntity = mc.world.getEntityById(packet.getEntityId());
         Entity collectorEntity = mc.world.getEntityById(packet.getCollectorEntityId());
         if (itemEntity instanceof ItemEntity item && collectorEntity instanceof PlayerEntity player) {
            if (player == mc.player) {
               return;
            }
            ItemStack stack = item.getStack().copy();
            String rawName = stack.getName().getString();
            String cleanName = rawName.replaceAll("(?i)\u00a7[0-9a-fk-orx]", "");
            String itemName = cleanName.toLowerCase(Locale.ROOT);
            boolean shouldLog = false;
            for (String keyword : ALLOWED_PICKUP_KEYWORDS) {
               if (itemName.contains(keyword)) {
                  shouldLog = true;
                  break;
               }
            }
            if (shouldLog) {
               stack.setCount(packet.getStackAmount());
               postItemNotification(player.getName().getString(), "picked up", 0xFFD36A, stack, null);
            }
         }
      }

      if (!(event.getPacket() instanceof EntityStatusS2CPacket statusPacket)) {
         return;
      }
      if (statusPacket.getStatus() != 35) {
         return;
      }
      Entity entity = statusPacket.getEntity(mc.world);
      if (!(entity instanceof PlayerEntity player)) {
         return;
      }
      trackedUses.remove(player.getUuid());
      if (player == mc.player || !trackTotem.get()) {
         return;
      }
      boolean enchanted = !player.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING)
            ? !player.getMainHandStack().isOf(Items.TOTEM_OF_UNDYING) || !player.getMainHandStack().getEnchantments().isEmpty()
            : !player.getOffHandStack().getEnchantments().isEmpty();
      Hud hud = Arizona.get.manager.get(Hud.class);
      if (hud != null) {
         String highlight = "totem" + (enchanted ? " (ench.)" : "");
         hud.showItemNotification(new ItemStack(Items.TOTEM_OF_UNDYING), player.getName().getString() + " popped", highlight, 3000L, 0xFFFF5555);
      }
   }

   private void addUseLog(PlayerEntity player, ItemStack stack) {
      if (stack.isEmpty()) {
         return;
      }
      long now = System.currentTimeMillis();
      Long lastLogTime = recentUseLogs.get(player.getUuid());
      if (lastLogTime != null && now - lastLogTime < 350L) {
         return;
      }
      ActionPresentation presentation = getActionPresentation(stack);
      if (presentation == null) {
         return;
      }
      recentUseLogs.put(player.getUuid(), now);
      postItemNotification(player.getName().getString(), presentation.text(), presentation.color(), stack.copy(), null);
   }

   private ActionPresentation getActionPresentation(ItemStack stack) {
      UseAction useAction = stack.getUseAction();
      if (useAction == UseAction.DRINK || stack.getItem() == Items.POTION) {
         return new ActionPresentation("drank", 0x55C1FF);
      }
      if (useAction == UseAction.EAT || stack.contains(DataComponentTypes.FOOD)) {
         return new ActionPresentation("ate", 0x7DFF7A);
      }
      if (isSupportedUtilityUseItem(stack)) {
         return new ActionPresentation("used", 0xFFFFFF);
      }
      return null;
   }

   private boolean isTrackableUseItem(ItemStack stack) {
      if (stack.isEmpty()) {
         return false;
      }
      UseAction useAction = stack.getUseAction();
      if (useAction == UseAction.EAT || useAction == UseAction.DRINK) {
         return true;
      }
      if (stack.contains(DataComponentTypes.FOOD) || stack.getItem() == Items.POTION) {
         return true;
      }
      return isSupportedUtilityUseItem(stack);
   }

   private boolean isConfirmedUseCompletion(PlayerEntity player, TrackedUse trackedUse) {
      ItemStack trackedStack = trackedUse.stack();
      if (!isTrackableUseItem(trackedStack)) {
         return false;
      }
      int maxUseTicks = trackedStack.getMaxUseTime(player);
      if (maxUseTicks <= 0) {
         return false;
      }
      int requiredTicks = Math.max(3, maxUseTicks - 4);
      if (trackedUse.seenTicks() < requiredTicks) {
         return false;
      }
      ItemStack currentStack = trackedUse.offHand() ? player.getOffHandStack() : player.getMainHandStack();
      return !(isConsumableUseItem(trackedStack)
            && ItemStack.areItemsAndComponentsEqual(currentStack, trackedStack)
            && currentStack.getCount() >= trackedStack.getCount());
   }

   private boolean isConsumableUseItem(ItemStack stack) {
      UseAction useAction = stack.getUseAction();
      return useAction == UseAction.EAT
            || useAction == UseAction.DRINK
            || stack.contains(DataComponentTypes.FOOD)
            || stack.isOf(Items.POTION)
            || stack.isOf(Items.MILK_BUCKET)
            || stack.isOf(Items.HONEY_BOTTLE)
            || stack.isOf(Items.CHORUS_FRUIT);
   }

   private boolean isSupportedUtilityUseItem(ItemStack stack) {
      return stack.isOf(Items.BOW)
            || stack.isOf(Items.CROSSBOW)
            || stack.isOf(Items.TRIDENT)
            || stack.isOf(Items.GOAT_HORN)
            || stack.isOf(Items.SPYGLASS)
            || stack.isOf(Items.FIREWORK_ROCKET)
            || stack.isOf(Items.CHORUS_FRUIT)
            || stack.isOf(Items.MILK_BUCKET)
            || stack.isOf(Items.HONEY_BOTTLE);
   }

   private void postItemNotification(String playerName, String actionText, int color, ItemStack stack, String extraSuffix) {
      if (stack == null || stack.isEmpty()) {
         return;
      }
      Hud hud = Arizona.get.manager.get(Hud.class);
      if (hud == null) {
         return;
      }
      net.minecraft.text.Text name = stack.getName();
      String prefix = playerName + " " + actionText;
      String highlight = name.getString();
      if (extraSuffix != null) {
         highlight = highlight + extraSuffix;
      }
      hud.showItemNotification(stack, prefix, highlight, 3000L, resolveNameColor(name));
   }

   private static int resolveNameColor(net.minecraft.text.Text text) {
      int c = findColor(text);
      return c != 0 ? c : 0xFFFFFFFF;
   }

   private static int findColor(net.minecraft.text.Text text) {
      net.minecraft.text.TextColor color = text.getStyle().getColor();
      if (color != null) {
         return 0xFF000000 | color.getRgb();
      }
      for (net.minecraft.text.Text sibling : text.getSiblings()) {
         int c = findColor(sibling);
         if (c != 0) {
            return c;
         }
      }
      return 0;
   }

   private static final class PotionData {
      private final ItemStack stack;
      private double lastX;
      private double lastY;
      private double lastZ;

      private PotionData(ItemStack stack, double lastX, double lastY, double lastZ) {
         this.stack = stack;
         this.lastX = lastX;
         this.lastY = lastY;
         this.lastZ = lastZ;
      }
   }

   private record TrackedUse(ItemStack stack, long captureTime, long lastSeenTime, int seenTicks, boolean offHand) {
      private TrackedUse advance(long lastSeenTime) {
         return new TrackedUse(stack, captureTime, lastSeenTime, seenTicks + 1, offHand);
      }
   }

   private record ActionPresentation(String text, int color) {
   }
}