package ru.arizona.module.api.setting.impl;

import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import ru.arizona.module.api.setting.Setting;

@Environment(EnvType.CLIENT)
public class MultiBooleanSetting extends Setting {
   public List<BooleanSetting> settings;

   public MultiBooleanSetting(String name, BooleanSetting... settings) {
      this.name = name;
      this.settings = Arrays.asList(settings);
   }

   public boolean get(String name) {
      BooleanSetting setting = getSetting(name);
      return setting != null && setting.get();
   }

   public BooleanSetting getSetting(String name) {
      if (name == null) {
         return null;
      }

      for (BooleanSetting setting : this.settings) {
         if (setting != null && setting.name.equalsIgnoreCase(name)) {
            return setting;
         }
      }

      return null;
   }

   public void set(String name, boolean state) {
      BooleanSetting setting = getSetting(name);
      if (setting != null) {
         setting.set(state);
      }
   }

   public MultiBooleanSetting hidden(Supplier<Boolean> hidden) {
      this.hidden = hidden == null ? () -> false : hidden;
      return this;
   }
}