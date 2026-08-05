package ru.arizona.module.impl.combat;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ThreadLocalRandom;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.passive.AnimalEntity;
import net.minecraft.entity.passive.TameableEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import ru.arizona.Arizona;
import ru.arizona.event.EventInit;
import ru.arizona.event.impl.EventScreen;
import ru.arizona.event.impl.EventUpdate;
import ru.arizona.module.api.Category;
import ru.arizona.module.api.IModule;
import ru.arizona.module.api.Module;
import ru.arizona.module.api.setting.Setting;
import ru.arizona.module.api.setting.impl.BooleanSetting;
import ru.arizona.module.api.setting.impl.MultiBooleanSetting;
import ru.arizona.module.api.setting.impl.SliderSetting;
import ru.arizona.module.impl.combat.auraProcess.Attack;
import ru.arizona.module.impl.combat.auraProcess.auraUtil.GCDUtil;
import ru.arizona.util.other.Mathf;

@IModule(
   name = "Легит Аура",
   description = "Легитная аура помощи прицела с ротацией по кадрам",
   category = Category.Combat,
   bind = -1
)
@Environment(EnvType.CLIENT)
public class LegitAura extends Module {
   private static final Random RANDOM = new Random();
   public static LivingEntity target;
   public static SliderSetting shakeMultiplier = new SliderSetting("Тряска", 1.0F, 0.0F, 10.0F, 0.1F, false);
   public static SliderSetting yawAssist = new SliderSetting("Помощь по Yaw", 60.0F, 5.0F, 360.0F, 5.0F, false);
   public static SliderSetting pitchAssist = new SliderSetting("Помощь по Pitch", 40.0F, 5.0F, 360.0F, 5.0F, false);
   public static SliderSetting pitchOffset = new SliderSetting("Высота", 0.6F, 0.1F, 1.0F, 0.01F, false);
   public static SliderSetting attackRange = new SliderSetting("Дистанция атаки", 3.0F, 3.0F, 6.0F, 0.1F, false);
   public static SliderSetting rotationRange = new SliderSetting("Дистанция ротации", 3.0F, 3.0F, 12.0F, 0.1F, false);
   public static SliderSetting aimStrength = new SliderSetting("Сила прицеливания", 0.4F, 0.0F, 1.0F, 0.05F, false);
   public static SliderSetting springStiffness = new SliderSetting("Плавность", 8.0F, 1.0F, 30.0F, 0.5F, false);
   public static MultiBooleanSetting targetType = new MultiBooleanSetting(
      "Цель",
      new BooleanSetting("Игроки", true),
      new BooleanSetting("Голые", false),
      new BooleanSetting("Мобы", true),
      new BooleanSetting("Животные", false)
   );
   public static MultiBooleanSetting attackSettings = new MultiBooleanSetting(
      "Атака",
      new BooleanSetting("Сквозь стены", false),
      new BooleanSetting("Сквозь игроков", false),
      new BooleanSetting("Во время еды", false),
      new BooleanSetting("Только оружие", false),
      new BooleanSetting("Только криты", true),
      new BooleanSetting("Сброс спринта", true),
      new BooleanSetting("Авто слом щита", false),
      new BooleanSetting("Опускать щит при ударе", false)
   );
   public static BooleanSetting noAttackInGui = new BooleanSetting("Не бить в GUI", true);
   public static BooleanSetting focusOne = new BooleanSetting("Фокус на одном", true);
   public static BooleanSetting sortTargets = new BooleanSetting("Сортировать цели", true);
   public static MultiBooleanSetting sort = new MultiBooleanSetting(
      "Сортировать по",
      new BooleanSetting("Здоровье", true),
      new BooleanSetting("Броня", true),
      new BooleanSetting("Дистанция", true),
      new BooleanSetting("Зелья", false)
   );
   private Vec3d targetPos;
   private long lastShakeTime;
   private float targetVectorOffsetX;
   private float targetVectorOffsetZ;
   private float currentVectorOffsetX;
   private float currentVectorOffsetZ;
   private float assistYawVel;
   private float assistPitchVel;
   private long lastFrameNanos;

   public LegitAura() {
      this.addSettings(new Setting[]{
         shakeMultiplier,
         yawAssist,
         pitchAssist,
         pitchOffset,
         aimStrength,
         springStiffness,
         attackRange,
         rotationRange,
         targetType,
         attackSettings,
         noAttackInGui,
         focusOne,
         sortTargets,
         sort
      });
   }

   @EventInit
   public void onRender(EventScreen event) {
      if (mc.player == null || mc.world == null) {
         this.resetState();
         return;
      }

      if (!mc.player.isAlive()) {
         this.setState(false);
         return;
      }

      this.updateTarget();
      this.applyAssist();
   }

   @EventInit
   public void onUpdate(EventUpdate event) {
      if (mc.player == null || mc.world == null) {
         this.resetState();
         return;
      }

      if (!mc.player.isAlive()) {
         this.setState(false);
         return;
      }

      this.updateTarget();

      if (attackSettings.get("Сброс спринта") && Attack.resetSprintTick(target, getRanges())) {
         mc.player.setSprinting(false);
         mc.options.sprintKey.setPressed(false);
      }

      if (this.shouldTryAttack()) {
         this.attackEntity();
      }
   }

   public static float[] getRanges() {
      return new float[]{attackRange.get(), rotationRange.get() - attackRange.get()};
   }

   public static LivingEntity getVisualTarget() {
      return HitAura.target != null ? HitAura.target : target;
   }

   @Override
   public void onEnable() {
      this.resetState();
      super.onEnable();
   }

   @Override
   public void onDisable() {
      this.resetState();
      super.onDisable();
   }

   private void resetState() {
      target = null;
      this.targetPos = null;
      this.lastShakeTime = 0L;
      this.lastFrameNanos = 0L;
      this.targetVectorOffsetX = 0.0F;
      this.targetVectorOffsetZ = 0.0F;
      this.currentVectorOffsetX = 0.0F;
      this.currentVectorOffsetZ = 0.0F;
      this.assistYawVel = 0.0F;
      this.assistPitchVel = 0.0F;
   }

   private void updateTarget() {
      if (noAttackInGui.get() && this.isBlockedScreen()) {
         target = null;
         return;
      }

      if (focusOne.get() && this.isValidTarget(target)) {
         return;
      }

      List<LivingEntity> targets = this.collectTargets();
      if (targets.isEmpty()) {
         target = null;
         return;
      }

      if (sortTargets.get()) {
         targets.sort(Comparator.comparingDouble(this::getTargetScore));
      } else {
         targets.sort(Comparator.comparingDouble(entity -> entity.distanceTo(mc.player)));
      }

      target = targets.get(0);
   }

   private List<LivingEntity> collectTargets() {
      List<LivingEntity> targets = new ArrayList<>();
      double range = rotationRange.get() + 0.1F;
      Box searchBox = mc.player.getBoundingBox().expand(range);

      for (LivingEntity entity : mc.world.getEntitiesByClass(LivingEntity.class, searchBox, this::isValidTarget)) {
         targets.add(entity);
      }

      return targets;
   }

   private boolean isValidTarget(LivingEntity entity) {
      if (entity == null || entity == mc.player || !entity.isAlive() || entity.age < 3 || entity.isInvulnerable()) {
         return false;
      }

      if (entity.distanceTo(mc.player) > rotationRange.get()) {
         return false;
      }

      if (!attackSettings.get("Сквозь стены") && !this.canSee(entity)) {
         return false;
      }

      if (entity instanceof TameableEntity tameable && tameable.isTamed() && tameable.getOwner() == mc.player) {
         return false;
      }

      if (entity instanceof PlayerEntity player) {
         if (!targetType.get("Игроки") || Arizona.get.friendManager.isFriend(player.getName().getString())) {
            return false;
         }

         if (!targetType.get("Голые") && this.isNakedPlayer(player)) {
            return false;
         }

         return !player.isCreative();
      }

      if (entity instanceof AnimalEntity) {
         return targetType.get("Животные");
      }

      if (entity instanceof MobEntity) {
         return targetType.get("Мобы");
      }

      return false;
   }

   private double getTargetScore(LivingEntity entity) {
      double score = 1.0D;

      if (sort.get("Здоровье")) {
         score += entity.getHealth() + entity.getAbsorptionAmount();
      }

      if (sort.get("Броня") && entity instanceof PlayerEntity player) {
         score += player.getArmor();
      }

      if (sort.get("Дистанция")) {
         score += entity.distanceTo(mc.player) / Math.max(rotationRange.get(), 1.0D);
      }

      if (sort.get("Зелья")) {
         score += entity.getStatusEffects().size() * 0.1D;
      }

      return score;
   }

   private boolean isNakedPlayer(PlayerEntity player) {
      for (EquipmentSlot slot : EquipmentSlot.values()) {
         if (!slot.isArmorSlot()) {
            continue;
         }

         ItemStack stack = player.getEquippedStack(slot);
         if (!stack.isEmpty() && stack.getItem() != Items.ELYTRA) {
            return false;
         }
      }

      return true;
   }

   private boolean canSee(LivingEntity entity) {
      return mc.world.raycast(new RaycastContext(
         mc.player.getEyePos(),
         entity.getEyePos(),
         RaycastContext.ShapeType.COLLIDER,
         RaycastContext.FluidHandling.NONE,
         mc.player
      )).getType() == HitResult.Type.MISS;
   }

   private void applyAssist() {
      long now = System.nanoTime();
      float dt;

      if (this.lastFrameNanos == 0L) {
         dt = 1.0F / 60.0F;
      } else {
         dt = (float)((now - this.lastFrameNanos) / 1_000_000_000.0D);
         dt = Math.min(dt, 0.05F);
      }

      this.lastFrameNanos = now;
      float currentYaw = mc.player.getYaw();
      float currentPitch = mc.player.getPitch();

      if (target == null) {
         this.assistYawVel = expDecay(this.assistYawVel, 0.0F, 8.0F, dt);
         this.assistPitchVel = expDecay(this.assistPitchVel, 0.0F, 8.0F, dt);
         float finalYaw = currentYaw + this.assistYawVel * dt;
         float finalPitch = currentPitch + this.assistPitchVel * dt;
         this.applyGcd(currentYaw, currentPitch, finalYaw, MathHelper.clamp(finalPitch, -90.0F, 90.0F));
         return;
      }

      this.updateShakeOffsets();
      this.targetPos = target.getEyePos();

      if (target.isGliding()) {
         this.targetPos = this.targetPos.add(calcGlidingVelocity(target, target.getVelocity()));
      }

      Vec3d eye = mc.player.getEyePos();
      double distanceToPoint = Math.sqrt(mc.player.squaredDistanceTo(this.targetPos));
      Vec3d vec = this.targetPos.subtract(eye).add(
         this.currentVectorOffsetX,
         MathHelper.clamp(eye.y - this.targetPos.y, 0.0D, target.getHeight() * (distanceToPoint / attackRange.get())) - 1.5F * pitchOffset.get(),
         this.currentVectorOffsetZ
      );
      float yawTarget = (float)MathHelper.wrapDegrees(Math.toDegrees(Math.atan2(vec.z, vec.x)) - 90.0D);
      float pitchTarget = (float)(-Math.toDegrees(Math.atan2(vec.y, Math.sqrt(vec.x * vec.x + vec.z * vec.z))));
      Box hitbox = target.getBoundingBox();
      double d2 = Math.sqrt(vec.x * vec.x + vec.z * vec.z);
      float minPitch = (float)(-Math.toDegrees(Math.atan2(hitbox.getMax(Direction.Axis.Y) - eye.y - 0.2D, d2)));
      float maxPitch = (float)(-Math.toDegrees(Math.atan2(hitbox.getMin(Direction.Axis.Y) - eye.y - 0.2D, d2)));
      pitchTarget = MathHelper.clamp(pitchTarget, minPitch, maxPitch);
      float errYaw = MathHelper.wrapDegrees(yawTarget - currentYaw);
      float errPitch = MathHelper.wrapDegrees(pitchTarget - currentPitch);
      float k = springStiffness.get();
      float targetYawVel = MathHelper.clamp(errYaw * k, -yawAssist.get(), yawAssist.get());
      float targetPitchVel = MathHelper.clamp(errPitch * k, -pitchAssist.get(), pitchAssist.get());
      this.assistYawVel = expDecay(this.assistYawVel, targetYawVel, k, dt);
      this.assistPitchVel = expDecay(this.assistPitchVel, targetPitchVel, k, dt);
      float strength = aimStrength.get();
      float finalYaw = currentYaw + this.assistYawVel * dt * strength;
      float finalPitch = currentPitch + this.assistPitchVel * dt * strength;
      float time = mc.player.age + mc.getRenderTickCounter().getTickProgress(true);
      finalYaw += (float)Math.sin(time * 0.5F) * shakeMultiplier.get() * 0.15F * strength;
      finalPitch += (float)Math.sin(time * 0.4F) * shakeMultiplier.get() * 0.08F * strength;
      this.applyGcd(currentYaw, currentPitch, finalYaw, MathHelper.clamp(finalPitch, -90.0F, 90.0F));
   }

   private void applyGcd(float lastYaw, float lastPitch, float newYaw, float newPitch) {
      float gcd = GCDUtil.getGCDValue();
      if (gcd > 0.0F) {
         newYaw -= (newYaw - lastYaw) % gcd;
         newPitch -= (newPitch - lastPitch) % gcd;
      }

      mc.player.setYaw(newYaw);
      mc.player.setPitch(MathHelper.clamp(newPitch, -90.0F, 90.0F));
   }

   private static float expDecay(float current, float target, float lambda, float dt) {
      return target + (current - target) * (float)Math.exp(-lambda * dt);
   }

   private void updateShakeOffsets() {
      float maxOffset = 0.0F;
      float lerpSpeed = 0.33F;
      long shakeInterval = ThreadLocalRandom.current().nextLong(60L, 180L);
      long currentTime = System.currentTimeMillis();

      if (currentTime - this.lastShakeTime >= shakeInterval + RANDOM.nextFloat() * 2.0F - 1.0F) {
         this.targetVectorOffsetX = generateRandomOffset(maxOffset);
         this.targetVectorOffsetZ = generateRandomOffset(maxOffset);
         this.lastShakeTime = currentTime;
      }

      this.currentVectorOffsetX = MathHelper.lerp(lerpSpeed, this.currentVectorOffsetX, this.targetVectorOffsetX);
      this.currentVectorOffsetZ = MathHelper.lerp(lerpSpeed, this.currentVectorOffsetZ, this.targetVectorOffsetZ);
   }

   private boolean shouldTryAttack() {
      if (target == null || !this.isValidTarget(target)) {
         return false;
      }

      if (noAttackInGui.get() && this.isBlockedScreen()) {
         return false;
      }

      if (mc.player.distanceTo(target) > attackRange.get()) {
         return false;
      }

      if (attackSettings.get("Только оружие") && !this.isHoldingWeapon()) {
         return false;
      }

      if (attackSettings.get("Только криты") && !this.isCriticalReady()) {
         return false;
      }

      return attackSettings.get("Во время еды") || !mc.player.isUsingItem() || mc.player.getActiveItem().getItem() == Items.SHIELD;
   }

   private void attackEntity() {
      float[] ranges = getRanges();
      ranges = new float[]{ranges[0], Math.max(ranges[1], 0.0F), rotationRange.get()};
      boolean canAttack = Attack.shouldAttack(target, !attackSettings.get("Сквозь игроков"), true, true, 0L, ranges);

      if (!canAttack) {
         return;
      }

      Runnable[] shieldBreak = Attack.hitShieldBreakTaskForUse(target, attackSettings.get("Авто слом щита"));
      Runnable[] shieldPressBypass = Attack.resetShieldSilentTaskForUse(true);
      Runnable[] skipSilentSprint = Attack.skipSilentSprintingTaskForUse(true);
      Runnable preHit = () -> {
         skipSilentSprint[0].run();
         shieldPressBypass[0].run();
         shieldBreak[0].run();
      };
      Runnable postHit = () -> {
         shieldBreak[1].run();
         shieldPressBypass[1].run();
         skipSilentSprint[1].run();
      };

      if (attackSettings.get("Опускать щит при ударе") && mc.player.getActiveItem().getItem() == Items.SHIELD && mc.player.isUsingItem()) {
         mc.interactionManager.stopUsingItem(mc.player);
      }

      mc.player.setSprinting(false);
      mc.options.sprintKey.setPressed(false);
      Attack.useEntity(target, preHit, postHit, Hand.MAIN_HAND, true);
   }

   private boolean isCriticalReady() {
      return Attack.isBestMomentToHit(true);
   }

   private boolean isHoldingWeapon() {
      ItemStack stack = mc.player.getMainHandStack();
      return stack.isIn(ItemTags.SWORDS) || stack.isIn(ItemTags.AXES) || stack.getItem() == Items.MACE;
   }

   private boolean isBlockedScreen() {
      return mc.currentScreen != null;
   }

   private static Vec3d calcGlidingVelocity(LivingEntity entity, Vec3d velocity) {
      Vec3d dir = entity.getRotationVector();
      float pitch = entity.getPitch() * ((float)Math.PI / 180.0F);
      double horiz = Math.sqrt(dir.x * dir.x + dir.z * dir.z);
      double horizVel = velocity.horizontalLength();
      double cos2 = MathHelper.square(Math.cos(pitch));
      velocity = velocity.add(0.0D, 0.08D * (-1.0D + cos2 * 0.75D), 0.0D);

      if (velocity.y < 0.0D && horiz > 0.0D) {
         double pull = velocity.y * -0.1D * cos2;
         velocity = velocity.add(dir.x * pull / horiz, pull, dir.z * pull / horiz);
      }

      if (pitch < 0.0F && horiz > 0.0D) {
         double lift = horizVel * -MathHelper.sin(pitch) * 0.04D;
         velocity = velocity.add(-dir.x * lift / horiz, lift * 3.2D, -dir.z * lift / horiz);
      }

      if (horiz > 0.0D) {
         velocity = velocity.add((dir.x / horiz * horizVel - velocity.x) * 0.1D, 0.0D, (dir.z / horiz * horizVel - velocity.z) * 0.1D);
      }

      return velocity.multiply(0.99F, 0.98F, 0.99F);
   }

   private static float generateRandomOffset(float max) {
      return (RANDOM.nextFloat() * 2.0F - 1.0F) * max;
   }
}
