package ru.arizona.module.impl.movement;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.util.PlayerInput;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import ru.arizona.event.EventInit;
import ru.arizona.event.impl.EventUpdate;
import ru.arizona.module.api.Category;
import ru.arizona.module.api.IModule;
import ru.arizona.module.api.Module;
import ru.arizona.module.api.setting.Setting;
import ru.arizona.module.api.setting.impl.SliderSetting;
import ru.arizona.util.player.PlayerUtil;

@IModule(
   name = "No Web",
   description = "",
   category = Category.Movement,
   bind = -1
)
@Environment(EnvType.CLIENT)
public class NoWeb extends Module {
   private final SliderSetting strength = new SliderSetting("Strength", 0.8F, 0.3F, 1.05F, 0.05F, false);

   public NoWeb() {
      this.addSettings(new Setting[] { this.strength });
   }

   @EventInit
   public void onEvent(EventUpdate e) {
      if (PlayerUtil.nullCheck()) {
         return;
      }

      if (mc.player.isSpectator() || mc.player.getAbilities().flying) {
         return;
      }

      if (!PlayerUtil.isPlayerInWeb()) {
         return;
      }

      PlayerInput input = mc.player.input.playerInput;
      float forward = (input.forward() ? 1.0F : 0.0F) - (input.backward() ? 1.0F : 0.0F);
      float strafe = (input.left() ? 1.0F : 0.0F) - (input.right() ? 1.0F : 0.0F);
      if (forward == 0.0F && strafe == 0.0F) {
         return;
      }

      Vec3d dir = this.inputDirection(forward, strafe);
      double inject = this.strength.get() * 0.15 / 0.25;
      Vec3d v = mc.player.getVelocity();
      mc.player.setVelocity(v.x + dir.x * inject, v.y, v.z + dir.z * inject);
   }

   private Vec3d inputDirection(float forward, float strafe) {
      float f = MathHelper.clamp(forward, -1.0F, 1.0F);
      float s = MathHelper.clamp(strafe, -1.0F, 1.0F);
      double rad = Math.toRadians(mc.player.getYaw());
      double sin = Math.sin(rad);
      double cos = Math.cos(rad);
      double x = s * cos - f * sin;
      double z = s * sin + f * cos;
      double len = Math.sqrt(x * x + z * z);
      if (len < 1.0E-6) {
         return Vec3d.ZERO;
      }

      return new Vec3d(x / len, 0.0, z / len);
   }
}
