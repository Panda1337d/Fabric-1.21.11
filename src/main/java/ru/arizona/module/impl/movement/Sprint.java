package ru.arizona.module.impl.movement;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import ru.arizona.event.EventInit;
import ru.arizona.event.impl.EventUpdate;
import ru.arizona.event.input.KeepSprintEvent;
import ru.arizona.module.api.Category;
import ru.arizona.module.api.IModule;
import ru.arizona.module.api.Module;
import ru.arizona.module.api.setting.Setting;
import ru.arizona.module.api.setting.impl.BooleanSetting;
import ru.arizona.module.api.setting.impl.SliderSetting;
import ru.arizona.module.impl.combat.HitAura;
import ru.arizona.module.impl.combat.auraProcess.Attack;

@IModule(
   name = "Sprint",
   description = "",
   category = Category.Movement,
   bind = -1
)
@Environment(EnvType.CLIENT)
public class Sprint extends Module {
   public static BooleanSetting keepSprint = new BooleanSetting("Keep Sprint", false);
   public static SliderSetting keepSprintSpeed = new SliderSetting("Strength", 0.6F, 0.2F, 1.0F, 0.1F, false).hidden(() -> !keepSprint.get());
   public static int tick = 0;

   public Sprint() {
      this.addSettings(new Setting[]{keepSprint, keepSprintSpeed});
   }

   @EventInit
   public void onSprint(KeepSprintEvent e) {
      if (keepSprint.get()) {
         mc.player
            .setVelocity(
               mc.player.getVelocity().x / keepSprintSpeed.get(),
               mc.player.getVelocity().y,
               mc.player.getVelocity().z / keepSprintSpeed.get()
            );
         mc.player.setSprinting(true);
      }
   }

   @EventInit
   public void onUpdate(EventUpdate event) {
      if (mc.player != null && mc.world != null) {
         boolean horizontal = mc.player.horizontalCollision && !mc.player.collidedSoftly;
         ru.arizona.module.impl.misc.ServerHelper serverHelper = ru.arizona.Arizona.get.manager.get(ru.arizona.module.impl.misc.ServerHelper.class);
         ru.arizona.module.impl.player.MiddleClick middleClick = ru.arizona.Arizona.get.manager.get(ru.arizona.module.impl.player.MiddleClick.class);
         boolean isBypassing = (serverHelper != null && serverHelper.isBypassing()) || (middleClick != null && middleClick.isBypassing());

         if (tick != 0 || isBypassing) {
            mc.player.setSprinting(false);
            mc.options.sprintKey.setPressed(false);
            if (tick != 0) tick--;
         } else {
            if (Attack.resetSprintTick(HitAura.target, HitAura.getRanges())) {
               mc.player.setSprinting(false);
               mc.options.sprintKey.setPressed(false);
            }

            if (!mc.player.isSneaking() && !horizontal && mc.options.forwardKey.isPressed()) {
               mc.player.setSprinting(true);
               mc.options.sprintKey.setPressed(true);
            }
         }
      }
   }

   @Override
   public void onDisable() {
      super.onDisable();
      if (mc.player != null) {
         mc.player.setSprinting(false);
      }
   }
   /**
    * Используется Sprint-модулем. Ассист не требует байпаса спринта.
    * Не удалять: внешняя точка совместимости.
    */
   public boolean isBypassing() {
      return false;
   }
}
