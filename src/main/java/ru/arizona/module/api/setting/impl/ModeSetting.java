package ru.arizona.module.api.setting.impl;

import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import ru.arizona.module.api.setting.Setting;
import ru.arizona.util.render.math.animation.Animation;
import ru.arizona.util.render.math.animation.impl.EaseInOutQuad;

@Environment(EnvType.CLIENT)
public class ModeSetting extends Setting {
   public final List<String> modes;
   public String currentMode;
   public String description = "";
   public Animation animation = new EaseInOutQuad(300, 1.0);
   public int index;
   public boolean opened;

   public ModeSetting(String name, String currentMode, String... options) {
      this.name = name;
      this.modes = Arrays.asList(options);

      if (this.modes.isEmpty()) {
         this.currentMode = "";
         this.index = -1;
      } else {
         int foundIndex = this.modes.indexOf(currentMode);
         this.index = foundIndex >= 0 ? foundIndex : 0;
         this.currentMode = this.modes.get(this.index);
      }
   }

   public String get() {
      return this.currentMode;
   }

   public void set(String mode) {
      int foundIndex = this.modes.indexOf(mode);
      if (foundIndex >= 0) {
         this.index = foundIndex;
         this.currentMode = this.modes.get(this.index);
      }
   }

   public void next() {
      if (this.modes.isEmpty()) {
         return;
      }

      this.index++;
      if (this.index >= this.modes.size()) {
         this.index = 0;
      }

      this.currentMode = this.modes.get(this.index);
   }

   public boolean is(String mode) {
      return this.currentMode != null && this.currentMode.equalsIgnoreCase(mode);
   }

   public ModeSetting hidden(Supplier<Boolean> hidden) {
      this.hidden = hidden == null ? () -> false : hidden;
      return this;
   }
}