package ru.arizona.module.api.setting.impl;

import java.util.function.Supplier;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import ru.arizona.module.api.setting.Setting;

@Environment(EnvType.CLIENT)
public class SliderSetting extends Setting {
   public float current;
   public float minimum;
   public float maximum;
   public float increment;
   public float sliderWidth;
   public boolean sliding;
   public boolean percent;
   public String description = "";

   public SliderSetting(String name, float current, float minimum, float maximum, float increment, boolean percent) {
      this.name = name;
      this.minimum = minimum;
      this.maximum = Math.max(minimum, maximum);
      this.increment = Math.max(0.0F, increment);
      this.percent = percent;
      this.current = normalize(current);
   }

   public float get() {
      return this.current;
   }

   public void set(float value) {
      this.current = normalize(value);
   }

   private float normalize(float value) {
      if (!Float.isFinite(value)) {
         value = this.minimum;
      }

      value = Math.max(this.minimum, Math.min(this.maximum, value));

      if (this.increment > 0.0F) {
         value = Math.round(value / this.increment) * this.increment;
         value = Math.max(this.minimum, Math.min(this.maximum, value));
      }

      return value;
   }

   public SliderSetting hidden(Supplier<Boolean> hidden) {
      this.hidden = hidden == null ? () -> false : hidden;
      return this;
   }
}