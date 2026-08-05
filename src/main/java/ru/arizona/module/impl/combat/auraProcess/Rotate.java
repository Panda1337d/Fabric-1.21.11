package ru.arizona.module.impl.combat.auraProcess;

import java.security.SecureRandom;
import java.util.concurrent.ThreadLocalRandom;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.MathHelper;
import ru.arizona.module.impl.combat.HitAura;
import ru.arizona.module.impl.combat.auraProcess.auraUtil.AuraUtil;
import ru.arizona.module.impl.combat.auraProcess.auraUtil.GCDUtil;
import ru.arizona.module.impl.combat.auraProcess.auraUtil.UBoxPoints;
import ru.arizona.module.impl.combat.auraProcess.rotationProcess.impl.FreeLookUtil;
import ru.arizona.module.impl.combat.auraProcess.rotationProcess.impl.Rotation;
import ru.arizona.module.impl.combat.auraProcess.rotationProcess.impl.RotationProcess;
import ru.arizona.util.other.IMinecraft;
import ru.arizona.util.other.Mathf;
import ru.arizona.util.other.TimerUtil;
import ru.arizona.util.render.math.animation.anim2.Interpolator;

@Environment(EnvType.CLIENT)
public final class Rotate implements IMinecraft {
   static int tick;
   static float tickF;
   static TimerUtil time1 = new TimerUtil();
   static TimerUtil time2 = new TimerUtil();

   public static void onFunTimeRotation(LivingEntity target, boolean isAttack, float attackDistance, boolean check) {
      long currentTime = System.currentTimeMillis();
      if (!HitAura.isLookingUp && currentTime - HitAura.lastLookUpTime >= HitAura.nextLookUpDelay) {
         HitAura.isLookingUp = true;
         HitAura.lookUpStartTime = currentTime;
         HitAura.lookUpDuration = ThreadLocalRandom.current().nextInt(270, 390);
         HitAura.lastLookUpTime = currentTime;
         HitAura.nextLookUpDelay = ThreadLocalRandom.current().nextLong(6500L, 7200L);
      }

      boolean fastspeed = false;
      if (HitAura.isLookingUp && currentTime - HitAura.lookUpStartTime >= HitAura.lookUpDuration) {
         HitAura.isLookingUp = false;
      }

      if (currentTime - HitAura.lookUpStartTime >= HitAura.lookUpDuration + 40L) {
         fastspeed = true;
      }

      Vec3d playerEyePos = mc.player.getEyePos();
      float oscillY = (float)Math.cos(System.currentTimeMillis() / 450.0);
      float offsetY = 0.06F * oscillY;
      float oscillZ = (float)Math.cos(System.currentTimeMillis() / 500.0);
      float offsetZ = 0.06F * oscillZ;
      float oscillX = (float)Math.cos(System.currentTimeMillis() / 14000.0);
      float oscillX3 = (float)Math.cos(System.currentTimeMillis() / 2500L);
      float offsetX = 0.5F * oscillX;
      Vec3d directionVec = AuraUtil.getVector3(target);
      float baseYaw = FreeLookUtil.freeYaw;
      if (isAttack && AuraUtil.getStrictDistance(target) < attackDistance && !check) {
         tickF = Mathf.randomValue(6.0F, 7.0F);
      }

      float yawChangeSpeed = Mathf.randomValue(22.0F, 28.0F);
      float randomAttackShift = 0.0F;
      float pitchChangeSpeed = Mathf.randomValue(0.0F, 3.5F);
      float waveA = (float)Math.cos(System.currentTimeMillis() / 40.0);
      float waveB = (float)Math.sin(System.currentTimeMillis() / 70.0);
      if (tickF > 0.0F) {
         yawChangeSpeed = Mathf.randomValue(70.0F, 120.0F);
         baseYaw = (float)Math.toDegrees(Math.atan2(-directionVec.x, directionVec.z));
         randomAttackShift = (waveA + waveB) * randomLerp(1.0F, 2.0F);
         tickF--;
      }

      float basePitch = (float)MathHelper.clamp(
         -Math.toDegrees(Math.atan2(directionVec.y, Math.hypot(directionVec.x, directionVec.z))), -90.0, 90.0
      );
      float yawJitter = waveA * randomLerp(13.0F, 15.0F) + randomAttackShift;
      float pitchJitter = waveB * randomLerp(5.0F, 7.0F) + randomAttackShift;
      float finalPitch = HitAura.isLookingUp ? -Mathf.randomValue(80.0F, 90.0F) : basePitch;
      Rotation newRotation = new Rotation(baseYaw + yawJitter, finalPitch + pitchJitter);
      RotationProcess.update(
         newRotation,
         yawChangeSpeed,
         HitAura.isLookingUp ? randomLerp(120.0F, 170.0F) : (fastspeed ? randomLerp(120.0F, 170.0F) : randomLerp(6.0F, 8.0F)),
         25.0F,
         25.0F,
         0,
         15,
         false
      );
   }

   public static float randomLerp(float min, float max) {
      return Interpolator.lerp(max, min, new SecureRandom().nextFloat());
   }

   public static void onSpookyRotation(LivingEntity target, boolean attack) {
      float addyVacY = 0.02F * (float)Math.sin(System.currentTimeMillis() / 1200.0);
      float addyVacZ = 0.03F * (float)Math.sin(System.currentTimeMillis() / 900.0) + 0.02F * (float)Math.cos(System.currentTimeMillis() / 1200.0);
      float addyVacX = 0.4F * (float)Math.cos(System.currentTimeMillis() / 700L) + 0.04F * (float)Math.sin(System.currentTimeMillis() / 900.0);
      Vec3d vec = UBoxPoints.getBestVector3dOnEntityBox(target.getBoundingBox(), false).subtract(mc.player.getEyePos());
      boolean attackF = false;
      if (attack) {
         tick = 4;
      }

      if (tick > 0) {
         attackF = true;
         tick--;
      }

      float yaw = (float)Math.toDegrees(Math.atan2(-vec.x, vec.z));
      float pitch = (float)MathHelper.clamp(-Math.toDegrees(Math.atan2(vec.y, Math.hypot(vec.x, vec.z))), -90.0, 90.0);
      float randomToAttack = 0.0F;
      if (attackF) {
         randomToAttack = Mathf.random(-3.0F, 4.0F) + (float)(2.0 * Math.sin(System.currentTimeMillis() / 30.0));
      }

      float randomXY = Mathf.random(-3.0F, 3.0F) + (float)(3.0 * Math.cos(System.currentTimeMillis() / 40.0));
      float randomX = Mathf.random(-1.0F, 1.0F) + (float)(6.0 * Math.sin(System.currentTimeMillis() / 240.0));
      Rotation newRotation = new Rotation(yaw + randomXY + randomToAttack, pitch + randomX);
      RotationProcess.update(newRotation, Mathf.randomInt(90, 110), Mathf.randomValue(16.0F, 21.0F), 30.0F, 30.0F, 1, 15, false);
   }

   public static void onHolyRotation(LivingEntity target, boolean attack) {
      float addyVacY = 0.3F * (float)Math.cos(System.currentTimeMillis() / 2200.0);
      float addyVacZ = 0.03F * (float)Math.sin(System.currentTimeMillis() / 900.0) + 0.06F * (float)Math.cos(System.currentTimeMillis() / 1200.0);
      float addyVacX = 0.2F * (float)Math.cos(System.currentTimeMillis() / 700.0) + 0.04F * (float)Math.sin(System.currentTimeMillis() / 900.0);
      Vec3d playerEyePos = mc.player.getEyePos();
      Vec3d vec = new Vec3d(target.getX(), target.getY(), target.getZ()).add(addyVacX, target.getHeight() - 0.35F - addyVacY, addyVacZ).subtract(playerEyePos).normalize();
      boolean attackF = false;
      if (attack) {
         tick = 4;
      }

      if (tick > 0) {
         attackF = true;
         tick--;
      }

      float yaw = (float)Math.toDegrees(Math.atan2(-vec.x, vec.z));
      float pitch = (float)MathHelper.clamp(-Math.toDegrees(Math.atan2(vec.y, Math.hypot(vec.x, vec.z))), -90.0, 90.0);
      float randomToAttack = 0.0F;
      if (attackF) {
         randomToAttack = (float)(3.0 * Math.sin(System.currentTimeMillis() / 30.0))
            + (float)(Mathf.randomInt(3, 4) * Math.cos(System.currentTimeMillis() / 60.0));
      }

      Rotation newRotation = new Rotation(
         yaw + randomToAttack + ThreadLocalRandom.current().nextFloat(-2.0F, 2.0F), pitch + ThreadLocalRandom.current().nextFloat(-2.0F, 2.0F) + randomToAttack
      );
      RotationProcess.update(
         newRotation, (float)Mathf.randomWithUpdate(60.0, 80.0, 70L, time1), (float)Mathf.randomWithUpdate(10.0, 20.0, 240L, time2), 30.0F, 30.0F, 1, 15, false
      );
   }

   public static void onAresRotation(LivingEntity target, boolean attack) {
      Vec3d playerEyePos = mc.player.getEyePos();
      Vec3d vec = new Vec3d(target.getX(), target.getY(), target.getZ()).add(0.0, target.getHeight() / 2.0F, 0.0).subtract(playerEyePos).normalize();
      float yaw = (float)Math.toDegrees(Math.atan2(-vec.x, vec.z));
      float pitch = (float)MathHelper.clamp(-Math.toDegrees(Math.atan2(vec.y, Math.hypot(vec.x, vec.z))), -90.0, 90.0);
      float spy = 180.0F;
      float spx = 45.0F;
      Rotation newRotation = new Rotation(yaw + ThreadLocalRandom.current().nextFloat(-2.0F, 2.0F), pitch + ThreadLocalRandom.current().nextFloat(-1.0F, 1.0F));
      RotationProcess.update(newRotation, spx, spy, spx, spy, 0, 15, false);
   }

   public static void onMatrixRotation(LivingEntity target, boolean attack) {
      float addyVacY = target.getHeight() / 2.0F * (float)Math.cos(System.currentTimeMillis() / 2200.0);
      float addyVacZ = 0.16F * (float)Math.cos(System.currentTimeMillis() / 1250.0);
      float addyVacX = 0.22F * (float)Math.sin(System.currentTimeMillis() / 1700.0);
      Vec3d vec = UBoxPoints.getBestVector3dOnEntityBox(target.getBoundingBox(), false)
         .add(addyVacX, addyVacY, addyVacZ)
         .subtract(mc.player.getEyePos());
      float yaw = (float)Math.toDegrees(Math.atan2(-vec.x, vec.z));
      float pitch = (float)MathHelper.clamp(-Math.toDegrees(Math.atan2(vec.y, Math.hypot(vec.x, vec.z))), -90.0, 90.0);
      float spy = Mathf.random(7.0F, 9.0F);
      float spx = Mathf.randomInt(60, 80);
      Rotation newRotation = new Rotation(yaw + Mathf.randomInt(-1, 2), pitch);
      RotationProcess.update(newRotation, spx, spy, Mathf.randomInt(20, 30), Mathf.randomInt(20, 30), 1, 15, false);
   }

   public static void onPolarRotation(LivingEntity target, boolean attack) {
   }

   /**
    * HvH-ротация: максимально быстрая и точная наводка для боёв много-на-много.
    *
    * Особенности:
    *  - Наводится мгновенно (очень высокие скорости yaw/pitch), чтобы успевать
    *    бить на максимальном APM и не отставать от резких перемещений.
    *  - Целится в лучшую достижимую точку хитбокса с упреждением по скорости
    *    цели, поэтому при нокбэке (когда отталкивает тебя или цель) прицел
    *    остаётся на враге, а не "соскальзывает".
    *  - Держит захват несколько тиков после удара (timeout), чтобы не терять
    *    цель между ударами.
    *  - Минимальный джиттер только в момент удара для естественности без потери
    *    точности.
    */
   public static void onHvHRotation(LivingEntity target, boolean attack) {
      // Упреждение: насколько цель сместилась за прошлый тик. Ведём прицел по
      // этому вектору, чтобы держать захват при нокбэке и стрейфах.
      double dx = target.getX() - target.lastX;
      double dy = target.getY() - target.lastY;
      double dz = target.getZ() - target.lastZ;

      net.minecraft.util.math.Box predictedBox = target.getBoundingBox().offset(dx, dy * 0.5, dz);
      Vec3d point = UBoxPoints.getBestVector3dOnEntityBox(predictedBox, false);
      Vec3d vec = point.subtract(mc.player.getEyePos());

      float yaw = (float) Math.toDegrees(Math.atan2(-vec.x, vec.z));
      float pitch = (float) MathHelper.clamp(-Math.toDegrees(Math.atan2(vec.y, Math.hypot(vec.x, vec.z))), -90.0, 90.0);

      boolean attackF = false;
      if (attack) {
         tick = 3;
      }

      if (tick > 0) {
         attackF = true;
         tick--;
      }

      // Лёгкий джиттер только при ударе — не вредит точности, но убирает
      // идеально-роботизированную линию наводки.
      float yawJitter = attackF ? Mathf.random(-1.5F, 1.5F) : 0.0F;
      float pitchJitter = attackF ? Mathf.random(-0.8F, 0.8F) : 0.0F;

      // Очень высокие скорости => фактически мгновенный снап на цель каждый тик.
      float yawSpeed = Mathf.randomInt(200, 260);
      float pitchSpeed = Mathf.randomInt(160, 220);

      Rotation newRotation = new Rotation(yaw + yawJitter, pitch + pitchJitter);
      // timeout=2 — держим захват между ударами, чтобы не терять цель.
      RotationProcess.update(newRotation, yawSpeed, pitchSpeed, 50.0F, 50.0F, 2, 15, false);
   }

   public static void onMaceRotation(LivingEntity target, boolean attack) {
      // Идеально точная, но хуманизированная ротация для Mace Helper
      Vec3d point = UBoxPoints.getBestVector3dOnEntityBox(target.getBoundingBox(), false);
      Vec3d vec = point.subtract(mc.player.getEyePos());
      float yaw = (float) Math.toDegrees(Math.atan2(-vec.x, vec.z));
      float pitch = (float) MathHelper.clamp(-Math.toDegrees(Math.atan2(vec.y, Math.hypot(vec.x, vec.z))), -90.0, 90.0);
      
      // Имитация микро-рывков мыши, чтобы не триггерить AI античиты
      float tickCounter = mc.player.age;
      float humanYawOffset = (float) (Math.sin(tickCounter * 0.08) * 0.04) + Mathf.random(-0.5F, 0.5F);
      float humanPitchOffset = (float) (Math.cos(tickCounter * 0.11) * 0.025) + Mathf.random(-0.5F, 0.5F);
      
      yaw += humanYawOffset;
      pitch += humanPitchOffset;
      
      // Привязка к сетке мыши (GCD) для обхода проверок на плавность
      float gcd = GCDUtil.getGCDValue();
      if (gcd > 0.0F) {
         yaw -= (yaw - mc.player.getYaw()) % gcd;
         pitch -= (pitch - mc.player.getPitch()) % gcd;
      }
      
      Rotation newRotation = new Rotation(yaw, pitch);
      // Очень высокая скорость, но с привязкой к сетке
      RotationProcess.update(newRotation, 360.0F, 360.0F, 360.0F, 360.0F, 2, 15, false);
   }

   public static void onSnapRotation(LivingEntity target, boolean attack, String type) {
      float addyVacY = 0.25F * (float)Math.cos(System.currentTimeMillis() / 1500L);
      float addyVacZ = 0.2F * (float)Math.cos(System.currentTimeMillis() / 700L);
      float addyVacX = 0.2F * (float)Math.cos(System.currentTimeMillis() / 900L);
      Vec3d playerEyePos = mc.player.getEyePos();
      Vec3d vec = new Vec3d(target.getX(), target.getY(), target.getZ())
         .add(addyVacX, MathHelper.clamp(playerEyePos.y - target.getY(), 0.0, 0.8) - addyVacY, addyVacZ)
         .subtract(playerEyePos)
         .normalize();
      if (type.contains("Fast")) {
         float yaw = FreeLookUtil.freeYaw;
         float pitch = FreeLookUtil.freePitch;
         float speed = Mathf.random(190.0F, 245.0F);
         if (attack) {
            yaw = (float)Math.toDegrees(Math.atan2(-vec.x, vec.z));
            pitch = (float)MathHelper.clamp(-Math.toDegrees(Math.atan2(vec.y, Math.hypot(vec.x, vec.z))), -90.0, 90.0);
         }

         float rx = 0.0F;
         float ry = 0.0F;
         RotationProcess.update(new Rotation(yaw + rx, pitch + ry), speed, speed, 40.0F, 40.0F, 1, 7, false);
      } else if (type.contains("Smooth")) {
         float yaw = FreeLookUtil.freeYaw;
         float pitch = FreeLookUtil.freePitch;
         float speed = 24.0F;
         if (attack) {
            tick = 3;
            speed = 88.0F;
         }

         if (tick > 0) {
            yaw = (float)Math.toDegrees(Math.atan2(-vec.x, vec.z));
            pitch = (float)MathHelper.clamp(-Math.toDegrees(Math.atan2(vec.y, Math.hypot(vec.x, vec.z))), -90.0, 90.0);
            tick--;
         }

         float rx = 0.0F;
         float ry = 0.0F;
         RotationProcess.update(new Rotation(yaw + rx, pitch + ry), speed, speed, 40.0F, 40.0F, 1, 7, false);
      } else if (type.contains("Random")) {
         float aimYaw = FreeLookUtil.freeYaw;
         float aimPitch = FreeLookUtil.freePitch;
         float aimSpeed = Mathf.random(30.0F, 35.0F);
         if (attack) {
            tick = Mathf.randomInt(2, 4);
         }

         if (tick > 0) {
            aimSpeed = Mathf.random(140.0F, 220.0F);
            aimYaw = (float)Math.toDegrees(Math.atan2(-vec.x, vec.z));
            aimPitch = (float)MathHelper.clamp(-Math.toDegrees(Math.atan2(vec.y, Math.hypot(vec.x, vec.z))), -90.0, 90.0);
            tick--;
         }

         float randomXY = ThreadLocalRandom.current().nextFloat(-3.0F, 3.0F)
            + (float)(Mathf.random(4.0F, 5.0F) * Math.cos(System.currentTimeMillis() / 150.0))
            + (float)(Mathf.random(4.0F, 5.0F) * Math.sin(System.currentTimeMillis() / 50.0))
            + (float)(Mathf.random(5.0F, 8.0F) * Math.sin(System.currentTimeMillis() / 130.0))
               * (float)(Mathf.random(4.0F, 7.0F) * Math.cos(System.currentTimeMillis() / 650.0))
            + (float)(Mathf.random(12.0F, 18.0F) * Math.sin(System.currentTimeMillis() / 80.0))
               * (float)(Mathf.random(2.0F, 3.0F) * Math.cos(System.currentTimeMillis() / 2650.0));
         float randomX = ThreadLocalRandom.current().nextFloat(-1.0F, 1.0F)
            + (float)(Mathf.random(2.0F, 3.0F) * Math.cos(System.currentTimeMillis() / 170.0))
            + (float)(Mathf.random(3.0F, 4.0F) * Math.sin(System.currentTimeMillis() / 70.0))
            + (float)(Mathf.random(1.0F, 2.0F) * Math.sin(System.currentTimeMillis() / 110.0))
               * (float)(Mathf.random(1.0F, 2.0F) * Math.cos(System.currentTimeMillis() / 350.0));
         RotationProcess.update(new Rotation(aimYaw + randomXY / 4.0F, aimPitch + randomX), aimSpeed, aimSpeed, 40.0F, 40.0F, 1, 7, false);
      }
   }

   private static float neuralPrevSignedYaw = 0.0F;
   private static float neuralPrevSignedPitch = 0.0F;
   private static int neuralYawAccelStreak = 0;
   private static int neuralPitchAccelStreak = 0;
   private static float neuralPrevYawAccel = 0.0F;
   private static float neuralPrevPitchAccel = 0.0F;
   private static int neuralYawJitterStreak = 0;
   private static int neuralPitchJitterStreak = 0;
   private static float neuralLastYawJitter = 0.0F;
   private static float neuralLastPitchJitter = 0.0F;
   private static int neuralTicksSinceFlick = 99;

   public static void onNeuralRotation(LivingEntity target, boolean attack) {
      ru.arizona.module.impl.combat.auraProcess.rotationProcess.neural.NeuralAimEngine engine = ru.arizona.module.impl.combat.auraProcess.rotationProcess.neural.NeuralAimEngine.get();
      engine.tryLoad();
      float currentYaw = mc.player.getYaw();
      float currentPitch = mc.player.getPitch();
      engine.tick(target, attack, currentYaw, currentPitch);

      if (!engine.isReady() || !engine.hasPrediction()) {
         return;
      }

      float dyaw = engine.predictedDyaw(1);
      float dpitch = engine.predictedDpitch(1);
      dyaw = MathHelper.clamp(dyaw, -60.0F, 60.0F);
      dpitch = MathHelper.clamp(dpitch, -40.0F, 40.0F);

      float rawDyaw = dyaw;
      float rawDpitch = dpitch;

      float absYaw = Math.abs(dyaw);
      float absPitch = Math.abs(dpitch);
      boolean yawPulse = ThreadLocalRandom.current().nextFloat() < 0.12F;
      boolean pitchPulse = ThreadLocalRandom.current().nextFloat() < 0.12F;

      float appliedYawJitter = 0.0F;
      float appliedPitchJitter = 0.0F;
      float yawSigmaLog = 0.0F;
      float pitchSigmaLog = 0.0F;

      float yawAccel = dyaw - neuralPrevSignedYaw;
      boolean yawAccelSameSign = Math.signum(yawAccel) != 0.0F && Math.signum(yawAccel) == Math.signum(neuralPrevYawAccel);
      if (yawAccelSameSign) {
         neuralYawAccelStreak++;
      } else {
         neuralYawAccelStreak = 0;
      }

      if (absYaw > 0.05F && absYaw < 32.0F) {
         float yawSigma = Math.max(0.45F, 0.12F * absYaw);
         if (yawPulse) yawSigma *= 2.0F;
         yawSigmaLog = yawSigma;
         float yawJitter = (ThreadLocalRandom.current().nextFloat() - ThreadLocalRandom.current().nextFloat()) * yawSigma;

         if (neuralYawAccelStreak >= 2) {
            float counter = -Math.signum(yawAccel) * Math.abs(yawJitter) * 0.65F;
            yawJitter = yawJitter * 0.5F + counter;
            neuralYawAccelStreak = 0;
         }

         if (Math.signum(yawJitter) == Math.signum(neuralLastYawJitter) && neuralYawJitterStreak >= 3) {
            yawJitter = -yawJitter;
            neuralYawJitterStreak = 0;
         } else if (Math.signum(yawJitter) == Math.signum(neuralLastYawJitter)) {
            neuralYawJitterStreak++;
         } else {
            neuralYawJitterStreak = 0;
         }
         neuralLastYawJitter = yawJitter;
         appliedYawJitter = yawJitter;
         dyaw += yawJitter;
      } else {
         neuralYawJitterStreak = 0;
      }

      float pitchAccel = dpitch - neuralPrevSignedPitch;
      boolean pitchAccelSameSign = Math.signum(pitchAccel) != 0.0F && Math.signum(pitchAccel) == Math.signum(neuralPrevPitchAccel);
      if (pitchAccelSameSign) {
         neuralPitchAccelStreak++;
      } else {
         neuralPitchAccelStreak = 0;
      }

      if (absPitch > 0.05F && absPitch < 22.0F) {
         float pitchSigma = Math.max(0.30F, 0.12F * absPitch);
         if (pitchPulse) pitchSigma *= 2.0F;
         pitchSigmaLog = pitchSigma;
         float pitchJitter = (ThreadLocalRandom.current().nextFloat() - ThreadLocalRandom.current().nextFloat()) * pitchSigma;

         if (neuralPitchAccelStreak >= 2) {
            float counter = -Math.signum(pitchAccel) * Math.abs(pitchJitter) * 0.65F;
            pitchJitter = pitchJitter * 0.5F + counter;
            neuralPitchAccelStreak = 0;
         }

         if (Math.signum(pitchJitter) == Math.signum(neuralLastPitchJitter) && neuralPitchJitterStreak >= 3) {
            pitchJitter = -pitchJitter;
            neuralPitchJitterStreak = 0;
         } else if (Math.signum(pitchJitter) == Math.signum(neuralLastPitchJitter)) {
            neuralPitchJitterStreak++;
         } else {
            neuralPitchJitterStreak = 0;
         }
         neuralLastPitchJitter = pitchJitter;
         appliedPitchJitter = pitchJitter;
         dpitch += pitchJitter;
      } else {
         neuralPitchJitterStreak = 0;
      }

      neuralPrevYawAccel = dyaw - neuralPrevSignedYaw;
      neuralPrevPitchAccel = dpitch - neuralPrevSignedPitch;
      neuralPrevSignedYaw = dyaw;
      neuralPrevSignedPitch = dpitch;

      boolean isFlicking = Math.abs(dyaw) > 16.0F || Math.abs(dpitch) > 11.0F;
      if (isFlicking) {
         neuralTicksSinceFlick = 0;
      } else if (neuralTicksSinceFlick < 99) {
         neuralTicksSinceFlick++;
      }      RotationProcess.update(new Rotation(currentYaw + dyaw, currentPitch + dpitch), 360.0F, 360.0F, 360.0F, 360.0F, 1, 15, false);
   }

   private Rotate() {
      throw new UnsupportedOperationException("This is a utility class and cannot be instantiated");
   }
}
