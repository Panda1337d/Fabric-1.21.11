package ru.arizona.module.api.setting.impl;

import java.util.function.Supplier;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import ru.arizona.module.api.setting.Setting;
import ru.arizona.util.render.utils.KeyUtil;

@Environment(EnvType.CLIENT)
public class BindSettings extends Setting {
   public int key;
   public String description = "";
   public boolean active;

   public BindSettings(String name, int key) {
      this.name = name;
      this.key = key;
   }

   public int get() {
      return this.key;
   }

   public void set(int key) {
      this.key = key;
   }

   public boolean isBound() {
      return this.key > 0;
   }

   public BindSettings hidden(Supplier<Boolean> hidden) {
      this.hidden = hidden == null ? () -> false : hidden;
      return this;
   }

   public boolean isKeyDown(int keyCode) {
      return KeyUtil.isKeyDown(keyCode);
   }
}