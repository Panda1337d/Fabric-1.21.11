package ru.arizona.module.api.setting.impl;

import java.util.function.Supplier;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import ru.arizona.module.api.setting.Setting;
import ru.arizona.util.render.animation.util.Animation;

@Environment(EnvType.CLIENT)
public class BooleanSetting extends Setting {
   private boolean state;
   public String description = "";
   public Animation anim = new Animation();

   public BooleanSetting(String name, boolean state) {
      this.name = name;
      this.state = state;
   }

   public boolean get() {
      return this.state;
   }

   public void set(boolean state) {
      this.state = state;
   }

   public void toggle() {
      this.state = !this.state;
   }

   public BooleanSetting hidden(Supplier<Boolean> hidden) {
      this.hidden = hidden == null ? () -> false : hidden;
      return this;
   }
}