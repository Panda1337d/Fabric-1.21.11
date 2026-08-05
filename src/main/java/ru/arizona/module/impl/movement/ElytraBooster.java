package ru.arizona.module.impl.movement;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.util.math.MathHelper;
import ru.arizona.event.EventInit;
import ru.arizona.event.impl.EventFirework;
import ru.arizona.module.api.Category;
import ru.arizona.module.api.IModule;
import ru.arizona.module.api.Module;
import ru.arizona.module.api.setting.Setting;
import ru.arizona.module.api.setting.impl.ModeSetting;
import ru.arizona.module.api.setting.impl.SliderSetting;

@IModule(name = "Elytra Booster", description = "Ускоряет полёт на элитрах", category = Category.Movement, bind = -1)
@Environment(EnvType.CLIENT)
public class ElytraBooster extends Module {
   private final ModeSetting mode = new ModeSetting("Режим", "Rage", "Rage", "Custom", "CustomPitch");
   private final SliderSetting customSpeed = new SliderSetting("Скорость", 1.61F, 0.1F, 2.5F, 0.01F, false)
      .hidden(() -> !this.mode.is("Custom"));
   private final SliderSetting[] customPitchBins = new SliderSetting[18];

   private static final float[] YAW_TABLE = new float[] {
      1.61F, 1.61F, 1.61F, 1.61F, 1.61F, 1.61F, 1.62F, 1.62F, 1.62F, 1.63F, 1.63F, 1.64F, 1.65F, 1.65F, 1.66F, 1.67F,
      1.68F, 1.69F, 1.7F, 1.71F, 1.72F, 1.73F, 1.73F, 1.75F, 1.76F, 1.78F, 1.79F, 1.81F, 1.83F, 1.85F, 1.87F, 1.89F,
      1.91F, 1.93F, 1.95F, 1.98F, 2.01F, 2.03F, 2.06F, 2.09F, 2.12F, 2.16F, 2.19F, 2.23F, 2.27F, 2.31F, 2.35F, 2.31F,
      2.27F, 2.23F, 2.19F, 2.16F, 2.12F, 2.09F, 2.06F, 2.03F, 2.01F, 1.98F, 1.95F, 1.93F, 1.89F, 1.87F, 1.85F, 1.83F,
      1.81F, 1.79F, 1.78F, 1.76F, 1.75F, 1.73F, 1.72F, 1.71F, 1.7F, 1.69F, 1.68F, 1.67F, 1.66F, 1.65F, 1.64F, 1.63F,
      1.63F, 1.63F, 1.62F, 1.62F, 1.62F, 1.61F, 1.61F, 1.61F, 1.61F, 1.61F, 1.61F
   };
   private static final float[] PITCH_TABLE = new float[] {
      1.61F, 1.61F, 1.61F, 1.62F, 1.62F, 1.62F, 1.63F, 1.63F, 1.64F, 1.65F, 1.65F, 1.66F, 1.67F, 1.68F, 1.69F, 1.7F,
      1.71F, 1.72F, 1.73F, 1.73F, 1.75F, 1.76F, 1.78F, 1.79F, 1.81F, 1.83F, 1.85F, 1.87F, 1.89F, 1.91F, 1.93F, 1.95F,
      1.98F, 2.01F, 2.03F, 2.06F, 2.09F, 2.12F, 2.16F, 2.19F, 2.23F, 2.24F, 2.21F, 2.21F, 2.21F, 2.23F, 2.23F, 2.19F,
      2.16F, 2.12F, 2.09F, 2.06F, 2.03F, 2.01F, 1.98F, 1.95F, 1.93F, 1.89F, 1.87F, 1.85F, 1.83F, 1.81F, 1.79F, 1.78F,
      1.76F, 1.75F, 1.73F, 1.72F, 1.71F, 1.7F, 1.69F, 1.68F, 1.67F, 1.66F, 1.65F, 1.64F, 1.63F, 1.63F, 1.63F, 1.62F,
      1.62F, 1.62F, 1.61F, 1.61F, 1.61F, 1.61F, 1.61F, 1.61F, 1.61F, 1.61F, 1.61F
   };

   public ElytraBooster() {
      for (int i = 0; i < 18; i++) {
         int minPitch = i * 10 - 90;
         int maxPitch = minPitch + 10;
         this.customPitchBins[i] = new SliderSetting("Pitch " + minPitch + "°→" + maxPitch + "°", 1.61F, 0.0F, 3.0F, 0.01F, false)
            .hidden(() -> !this.mode.is("CustomPitch"));
      }

      this.addSettings(new Setting[] { this.mode, this.customSpeed });
      this.addSettings((Setting[]) this.customPitchBins);
   }

   @EventInit
   public void onFirework(EventFirework event) {
      if (mc.player == null || event.getBoostedEntity() != mc.player) {
         return;
      }

      float speed;
      if (this.mode.is("Custom")) {
         speed = Math.max(this.customSpeed.get(), 0.0F);
      } else if (this.mode.is("CustomPitch")) {
         speed = this.getCustomPitchSpeed();
      } else {
         speed = this.getRageSpeed();
      }

      event.setSpeed(speed);
   }

   private float activePitch() {
      return MathHelper.wrapDegrees(mc.player.getPitch());
   }

   private float activeYaw() {
      return MathHelper.wrapDegrees(mc.player.getYaw());
   }

   private static float foldYaw(float yawAbs) {
      float folded180 = yawAbs > 180.0F ? 360.0F - yawAbs : yawAbs;
      return folded180 > 90.0F ? 180.0F - folded180 : folded180;
   }

   private static float clampPitch(float pitch) {
      return Math.max(-90.0F, Math.min(90.0F, pitch));
   }

   private static int pitchBin(float pitch) {
      int idx = (int) ((pitch + 90.0F) / 10.0F);
      return Math.max(0, Math.min(17, idx));
   }

   private float getRageSpeed() {
      float yawAbs = Math.abs(MathHelper.wrapDegrees(this.activeYaw()));
      float yawFolded = foldYaw(yawAbs);
      float pitchAbs = Math.abs(clampPitch(this.activePitch()));
      if (pitchAbs >= 70.0F && pitchAbs <= 90.0F) {
         return 1.615F;
      }

      float yawSpeed = YAW_TABLE[Math.min((int) Math.ceil(yawFolded), 90)];
      int pitchIndex = Math.min((int) Math.ceil(pitchAbs), PITCH_TABLE.length - 1);
      float pitchSpeed = PITCH_TABLE[pitchIndex];
      float speed = pitchAbs >= 75.0F ? pitchSpeed : Math.max(yawSpeed, pitchSpeed);
      return Math.max(speed, pitchAbs >= 75.0F ? 1.5F : 1.61F);
   }

   private float getCustomPitchSpeed() {
      float pitch = clampPitch(this.activePitch());
      float pitchAbs = Math.abs(pitch);
      float binValue = Math.max(0.0F, this.customPitchBins[pitchBin(pitch)].get());
      float speed = Math.max(binValue, pitchAbs >= 75.0F ? 1.5F : 1.61F);
      float yawBased = this.computeLegitYawSpeed(this.activeYaw(), pitch);
      return Math.max(speed, yawBased);
   }

   private float computeLegitYawSpeed(float yaw, float pitch) {
      float result = 1.615F;
      if (isYawInRange(yaw, 45.0F, 13.0F) || isYawInRange(yaw, 135.0F, 13.0F) || isYawInRange(yaw, 225.0F, 13.0F) || isYawInRange(yaw, 315.0F, 13.0F)) {
         result = pitch >= 1.0F && pitch <= 90.0F ? 1.86F : 1.965F;
      }

      if (isYawInRange(yaw, 45.0F, 14.0F) && !isYawInRange(yaw, 45.0F, 13.0F)) {
         result = 1.91F;
      }
      if (isYawInRange(yaw, 45.0F, 18.0F) && !isYawInRange(yaw, 45.0F, 14.0F)) {
         result = 1.85F;
      }
      if (isYawInRange(yaw, 45.0F, 19.0F) && !isYawInRange(yaw, 45.0F, 18.0F)) {
         result = 1.83F;
      }
      if (isYawInRange(yaw, 45.0F, 20.0F) && !isYawInRange(yaw, 45.0F, 19.0F)) {
         result = 1.8F;
      }
      if (isYawInRange(yaw, 45.0F, 22.0F) && !isYawInRange(yaw, 45.0F, 20.0F)) {
         result = 1.78F;
      }
      if (isYawInRange(yaw, 45.0F, 23.0F) && !isYawInRange(yaw, 45.0F, 22.0F)) {
         result = 1.76F;
      }
      if (isYawInRange(yaw, 45.0F, 25.0F) && !isYawInRange(yaw, 45.0F, 24.0F)) {
         result = 1.73F;
      }
      if (isYawInRange(yaw, 45.0F, 26.0F) && !isYawInRange(yaw, 45.0F, 25.0F)) {
         result = 1.72F;
      }
      if (isYawInRange(yaw, 45.0F, 29.0F) && !isYawInRange(yaw, 45.0F, 26.0F)) {
         result = 1.7F;
      }

      if (isYawInRange(yaw, 135.0F, 14.0F) && !isYawInRange(yaw, 135.0F, 13.0F)) {
         result = 1.91F;
      }
      if (isYawInRange(yaw, 135.0F, 17.0F) && !isYawInRange(yaw, 135.0F, 14.0F)) {
         result = 1.85F;
      }
      if (isYawInRange(yaw, 135.0F, 18.0F) && !isYawInRange(yaw, 135.0F, 17.0F)) {
         result = 1.82F;
      }
      if (isYawInRange(yaw, 135.0F, 19.0F) && !isYawInRange(yaw, 135.0F, 18.0F)) {
         result = 1.8F;
      }
      if (isYawInRange(yaw, 135.0F, 23.0F) && !isYawInRange(yaw, 135.0F, 19.0F)) {
         result = 1.77F;
      }
      if (isYawInRange(yaw, 135.0F, 24.0F) && !isYawInRange(yaw, 135.0F, 23.0F)) {
         result = 1.75F;
      }
      if (isYawInRange(yaw, 135.0F, 28.0F) && !isYawInRange(yaw, 135.0F, 24.0F)) {
         result = 1.7F;
      }

      if (isYawInRange(yaw, 225.0F, 14.0F) && !isYawInRange(yaw, 225.0F, 13.0F)) {
         result = 1.91F;
      }
      if (isYawInRange(yaw, 225.0F, 17.0F) && !isYawInRange(yaw, 225.0F, 14.0F)) {
         result = 1.85F;
      }
      if (isYawInRange(yaw, 225.0F, 18.0F) && !isYawInRange(yaw, 225.0F, 17.0F)) {
         result = 1.82F;
      }
      if (isYawInRange(yaw, 225.0F, 19.0F) && !isYawInRange(yaw, 225.0F, 18.0F)) {
         result = 1.8F;
      }
      if (isYawInRange(yaw, 225.0F, 23.0F) && !isYawInRange(yaw, 225.0F, 19.0F)) {
         result = 1.77F;
      }
      if (isYawInRange(yaw, 225.0F, 24.0F) && !isYawInRange(yaw, 225.0F, 23.0F)) {
         result = 1.75F;
      }
      if (isYawInRange(yaw, 225.0F, 28.0F) && !isYawInRange(yaw, 225.0F, 24.0F)) {
         result = 1.7F;
      }

      if (isYawInRange(yaw, 315.0F, 14.0F) && !isYawInRange(yaw, 315.0F, 13.0F)) {
         result = 1.91F;
      }
      if (isYawInRange(yaw, 315.0F, 17.0F) && !isYawInRange(yaw, 315.0F, 14.0F)) {
         result = 1.85F;
      }
      if (isYawInRange(yaw, 315.0F, 18.0F) && !isYawInRange(yaw, 315.0F, 17.0F)) {
         result = 1.82F;
      }
      if (isYawInRange(yaw, 315.0F, 19.0F) && !isYawInRange(yaw, 315.0F, 18.0F)) {
         result = 1.8F;
      }
      if (isYawInRange(yaw, 315.0F, 23.0F) && !isYawInRange(yaw, 315.0F, 19.0F)) {
         result = 1.77F;
      }
      if (isYawInRange(yaw, 315.0F, 24.0F) && !isYawInRange(yaw, 315.0F, 23.0F)) {
         result = 1.75F;
      }
      if (isYawInRange(yaw, 315.0F, 28.0F) && !isYawInRange(yaw, 315.0F, 24.0F)) {
         result = 1.7F;
      }

      if (pitch <= -30.0F || pitch >= 30.0F) {
         result = 1.615F;
      }

      return result;
   }

   public static boolean isYawInRange(float yaw, float firstValue, float radiusValue) {
      yaw = (yaw % 360.0F + 360.0F) % 360.0F;
      firstValue = (firstValue % 360.0F + 360.0F) % 360.0F;
      float minValue = (firstValue - radiusValue + 360.0F) % 360.0F;
      float maxValue = (firstValue + radiusValue) % 360.0F;
      if (minValue < maxValue) {
         return yaw >= minValue && yaw <= maxValue;
      }

      return yaw >= minValue || yaw <= maxValue;
   }
}
