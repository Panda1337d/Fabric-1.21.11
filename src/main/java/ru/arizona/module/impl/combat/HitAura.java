package ru.arizona.module.impl.combat;

import java.util.concurrent.ThreadLocalRandom;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.util.Hand;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.passive.AnimalEntity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.mob.SlimeEntity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.item.ShieldItem;
import net.minecraft.util.math.Vec3d;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.util.math.MathHelper;
import net.minecraft.client.network.ClientPlayerEntity;
import ru.arizona.Arizona;
import ru.arizona.event.EventInit;
import ru.arizona.event.impl.EventUpdate;
import ru.arizona.event.lifecycle.ClientTickEvent;
import ru.arizona.module.api.Category;
import ru.arizona.module.api.IModule;
import ru.arizona.module.api.Module;
import ru.arizona.module.api.setting.Setting;
import ru.arizona.module.api.setting.impl.BooleanSetting;
import ru.arizona.module.api.setting.impl.ModeSetting;
import ru.arizona.module.api.setting.impl.MultiBooleanSetting;
import ru.arizona.module.api.setting.impl.SliderSetting;
import ru.arizona.module.impl.combat.auraProcess.Attack;
import ru.arizona.module.impl.combat.auraProcess.Rotate;
import ru.arizona.module.impl.combat.auraProcess.UFunTimeRotations;
import ru.arizona.module.impl.combat.auraProcess.auraUtil.AuraUtil;
import ru.arizona.module.impl.combat.auraProcess.rotationProcess.impl.RotationProcess;
import ru.arizona.util.player.MoveUtil;
import ru.arizona.util.player.MovementManager;
import ru.arizona.util.player.PlayerUtil;

@IModule(
   name = "Аура",
   description = "Автоматическая атака с обходом античитов Polar / FunTime / PokiTime",
   category = Category.Combat,
   bind = 82
)
@Environment(EnvType.CLIENT)
public class HitAura extends Module {
   public static SliderSetting attackRange = new SliderSetting("Дистанция атаки", 3.0F, 3.0F, 6.0F, 0.1F, false);
   public static SliderSetting preRange = new SliderSetting("Дистанция предаима", 1.0F, 0.0F, 5.0F, 0.1F, false);
   public static ModeSetting rotationType = new ModeSetting("Режим ротации", "HvH", "HvH", "Адаптивный", "TriggerBot", "Нейросеть");
   public static MultiBooleanSetting targets = new MultiBooleanSetting(
      "Цели", new BooleanSetting("Игроки", true), new BooleanSetting("Без брони", true), new BooleanSetting("Мобы", true)
   );
   public static ModeSetting attackDelay = new ModeSetting("Тайминг атаки", "Быстрый", "Быстрый", "Динамичный");
   public static MultiBooleanSetting misc = new MultiBooleanSetting(
      "Проверки перед атакой",
      new BooleanSetting("Сквозь блоки", false),
      new BooleanSetting("Только с оружием", false),
      new BooleanSetting("Не бить во время еды", true),
      new BooleanSetting("Не бить в инвентаре", false),
      new BooleanSetting("Слом щита", false),
      new BooleanSetting("Опускать щит при ударе", false)
   );
   public static MultiBooleanSetting extraSettings = new MultiBooleanSetting(
      "Дополнительно", new BooleanSetting("Легит спринт", false), new BooleanSetting("Умные криты", false), new BooleanSetting("Помощник булавы", false)
   );
   public static ModeSetting motion = new ModeSetting("Режим движения", "Обычный", "Обычный", "Свободный", "К цели");
   public static LivingEntity target;
   public static boolean canSwap = false;
   public static long lastLookUpTime = 0L;
   public static long nextLookUpDelay = ThreadLocalRandom.current().nextLong(90000L, 180000L);
   public static boolean isLookingUp = false;
   public static long lookUpStartTime = 0L;
   public static int returnSlot = -1;
   public static int returnTicks = 0;
   public static int lookUpDuration = 0;

   public HitAura() {
      this.addSettings(new Setting[]{attackRange, preRange, rotationType, targets, attackDelay, misc, extraSettings, motion});
   }

   @EventInit
   public void onEvent(ClientTickEvent e) {
      if (this.shouldUpdateRotation()) {
         this.updateRotation();
      } else {
         this.stopAuraRotation();
      }
   }

   @EventInit
   public void onEvent(EventUpdate e) {
      if (!mc.player.isAlive()) {
         this.toggle();
      } else {
         if (target == null || !this.isValidTarget(target)) {
            this.updateTarget();
         }

         if (target != null && mc.player != null && mc.world != null) {
            if (motion.is("Свободный") && !canSwap && mc.currentScreen == null && MoveUtil.isMoving()) {
               MoveUtil.fixMovement(mc.gameRenderer.getCamera().getYaw());
            }

            if (motion.is("К цели") && !canSwap && mc.currentScreen == null && MoveUtil.isMoving()) {
               MoveUtil.targetMovement(mc.player.getYaw(), new Vec3d(target.getX(), target.getY(), target.getZ()));
            }

            if (Attack.resetSprintTick(target, getRanges())) {
               mc.player.setSprinting(false);
               mc.options.sprintKey.setPressed(false);
            }

            if (this.shouldAttackNow()) {
               this.attackEntity();
            } else if (motion.is("Свободный")) {
               this.stopAuraRotation();
            }
         } else {
            this.reset();
         }
         
         if (returnTicks > 0) {
            returnTicks--;
            if (returnTicks == 0 && returnSlot != -1 && mc.player != null) {
               mc.player.networkHandler.sendPacket(new net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket(returnSlot));
               returnSlot = -1;
            }
         }
      }
   }

   public static float[] getRanges() {
      return new float[]{attackRange.get(), preRange.get()};
   }

   public boolean isRayCastRuleToAttack() {
      return true;
   }

   public void attackEntity() {
      if (!(AuraUtil.getStrictDistance(target) >= attackRange.get())) {
         float[] ranges = getRanges();
         ranges = new float[]{ranges[0], ranges[1], ranges[0] + ranges[1]};
         boolean canPacket = !mc.player.hasStatusEffect(StatusEffects.BLINDNESS) && !mc.player.isFlyingVehicle() && !extraSettings.get("Легит спринт");
         if (target != null) {
            Attack.antiMissesHittingUpdate(target, true, this.isRayCastRuleToAttack(), false);
            boolean canAttack = Attack.shouldAttack(target, this.isRayCastRuleToAttack(), true, true, 0L, ranges);
            if (canAttack) {
               Runnable[] shieldBreak = Attack.hitShieldBreakTaskForUse(target, misc.get("Слом щита"));
               Runnable[] shieldPressBypass = Attack.resetShieldSilentTaskForUse(true);
               Runnable[] skipSilentSprint = Attack.skipSilentSprintingTaskForUse(canPacket);
               int maceSlot = -1;
               int oldSlot = mc.player.getInventory().getSelectedSlot();
               if (this.isMaceCondition(target)) {
                  maceSlot = findMaceSlot();
               }
               final int finalMaceSlot = maceSlot;
               final int finalOldSlot = oldSlot;

               Runnable preHitSendCodeSingleTick = () -> {
                  if (finalMaceSlot != -1 && finalMaceSlot != finalOldSlot) {
                     mc.player.networkHandler.sendPacket(new net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket(finalMaceSlot));
                  } else {
                     skipSilentSprint[0].run();
                     shieldPressBypass[0].run();
                     shieldBreak[0].run();
                  }
               };
               Runnable postHitSendCodeSingleTick = () -> {
                  if (finalMaceSlot != -1 && finalMaceSlot != finalOldSlot) {
                     HitAura.returnSlot = finalOldSlot;
                     HitAura.returnTicks = 1;
                  } else {
                     shieldBreak[1].run();
                     shieldPressBypass[1].run();
                     skipSilentSprint[1].run();
                  }
               };
               if (misc.get("Опускать щит при ударе") && mc.player.getActiveItem().getItem().equals(Items.SHIELD) && mc.player.isUsingItem()) {
                  mc.interactionManager.stopUsingItem(mc.player);
               }

               mc.player.setSprinting(false);
               mc.options.sprintKey.setPressed(false);
               Attack.useEntity(target, preHitSendCodeSingleTick, postHitSendCodeSingleTick, Hand.MAIN_HAND, true);
            }
         }
      }
   }

   private void updateRotation() {
      float[] ranges = getRanges();
      ranges = new float[]{ranges[0], ranges[1], ranges[0] + ranges[1]};
      boolean canAttack = Attack.shouldAttack(target, false, true, true, 0L, ranges);
      if (this.isMaceCondition(target)) {
         Rotate.onMaceRotation(target, canAttack);
         return;
      }
      switch (rotationType.get()) {
         case "Нейросеть":
            Rotate.onNeuralRotation(target, canAttack);
            break;
         case "HvH":
            Rotate.onHvHRotation(target, canAttack);
            break;
         case "Адаптивный":
         case "Adapted":
            if (PlayerUtil.isServerContains("spookytime")) {
               Rotate.onSpookyRotation(target, canAttack);
            } else if (PlayerUtil.isServerContains("holy")) {
               Rotate.onHolyRotation(target, canAttack);
            } else if (PlayerUtil.isServerContains("ares")) {
               Rotate.onAresRotation(target, canAttack);
            } else {
               Rotate.onMatrixRotation(target, canAttack);
            }
            break;
      }
   }

   private void updateTarget() {
      LivingEntity bestTarget = null;
      double bestAngle = Double.MAX_VALUE;
      Vec3d eyePos = mc.player.getEyePos();
      Vec3d lookVec = mc.player.getRotationVec(1.0F).normalize();

      for (Entity entity : mc.world.getEntities()) {
         if (entity instanceof LivingEntity living && this.isValidTarget(living)) {
            Vec3d targetPos = new Vec3d(living.getX(), living.getY(), living.getZ()).add(0.0, living.getHeight() * 0.5, 0.0);
            Vec3d toTarget = targetPos.subtract(eyePos).normalize();
            double angle = Math.acos(MathHelper.clamp(lookVec.dotProduct(toTarget), -1.0, 1.0));
            if (angle < bestAngle) {
               bestAngle = angle;
               bestTarget = living;
            }
         }
      }

      target = bestTarget;
   }

   private float auraDist() {
      return attackRange.get() + preRange.get();
   }

   private boolean isValidTarget(LivingEntity entity) {
      if (entity instanceof ClientPlayerEntity) {
         return false;
      } else if (mc.player.distanceTo(entity) > this.auraDist()) {
         return false;
      } else if (!misc.get("Сквозь блоки") && !mc.player.canSee(entity)) {
         return false;
      } else if (entity instanceof PlayerEntity p && Arizona.get.friendManager.isFriend(p.getName().getString())) {
         return false;
      } else if (entity instanceof PlayerEntity && !targets.get("Игроки")) {
         return false;
      } else if (entity instanceof PlayerEntity && entity.getArmor() == 0 && !targets.get("Без брони")) {
         return false;
      } else if (entity instanceof PlayerEntity && ((PlayerEntity)entity).isCreative()) {
         return false;
      } else {
         return (entity instanceof Monster || entity instanceof SlimeEntity || entity instanceof VillagerEntity || entity instanceof AnimalEntity)
               && !targets.get("Мобы")
            ? false
            : !entity.isInvulnerable() && entity.isAlive() && !(entity instanceof ArmorStandEntity);
      }
   }

   @Override
   public void toggle() {
      super.toggle();
      this.reset();
   }

   private void reset() {
      target = null;
      MovementManager.getInstance().unlockMovement("Aura");
      if (mc.player != null) {
         isLookingUp = false;
         lookUpStartTime = 0L;
      }
   }

   private boolean checkToAttack() {
      return mc.player.isUsingItem() && misc.get("Не бить во время еды") && !(mc.player.getActiveItem().getItem() instanceof ShieldItem)
         || mc.currentScreen != null && misc.get("Не бить в инвентаре")
         || !mc.player.getMainHandStack().isIn(ItemTags.SWORDS)
            && !mc.player.getMainHandStack().isIn(ItemTags.AXES)
            && mc.player.getMainHandStack().getItem() != Items.MACE
            && misc.get("Только с оружием");
   }

   private boolean shouldUpdateRotation() {
      return target != null
         && mc.player != null
         && mc.world != null
         && this.isValidTarget(target)
         && mc.currentScreen == null
         && (!this.checkToAttack() || this.isMaceCondition(target))
         && (!motion.is("Свободный") || MoveUtil.isMoving());
   }

   private boolean isMaceCondition(LivingEntity target) {
      if (!extraSettings.get("Помощник булавы") || mc.player == null) return false;
      return mc.player.fallDistance > 2.0F && mc.player.getVelocity().y < -0.1;
   }

   private int findMaceSlot() {
      if (mc.player == null) return -1;
      for (int i = 0; i < 9; i++) {
         if (mc.player.getInventory().getStack(i).getItem() == Items.MACE) {
            return i;
         }
      }
      return -1;
   }

   private boolean shouldAttackNow() {
      return target != null && mc.player != null && mc.world != null && mc.currentScreen == null && (!this.checkToAttack() || this.isMaceCondition(target));
   }

   private void stopAuraRotation() {
      RotationProcess.stopRotationProcess();
   }

   @Override
   public void onDisable() {
      super.onDisable();
   }
}
