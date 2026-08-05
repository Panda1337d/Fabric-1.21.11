package ru.arizona.module.api;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import ru.arizona.util.render.animation.util.Animation;

@Environment(EnvType.CLIENT)
public enum Category {
   Combat("Бой", "a"),
   Movement("Передвижение", "c"),
   Visuals("Визуал", "e"),
   Player("Игрок", "g"),
   Misc("Разное", "h");

   private final String name;
   private final String icon;
   public Animation anim33 = new Animation();
   public Animation anim44 = new Animation();

   private Category(String name, String icon) {
      this.name = name;
      this.icon = icon;
   }

   public String getIcon() {
      return this.icon;
   }

   public String getName() {
      return this.name;
   }
}
