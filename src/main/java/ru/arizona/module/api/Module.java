package ru.arizona.module.api;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import ru.arizona.Arizona;
import ru.arizona.event.EventManager;
import ru.arizona.module.api.setting.Config;
import ru.arizona.module.api.setting.Setting;
import ru.arizona.module.api.setting.impl.BindSettings;
import ru.arizona.module.api.setting.impl.BooleanSetting;
import ru.arizona.module.api.setting.impl.HueSetting;
import ru.arizona.module.api.setting.impl.ListSetting;
import ru.arizona.module.api.setting.impl.ModeSetting;
import ru.arizona.module.api.setting.impl.MultiBooleanSetting;
import ru.arizona.module.api.setting.impl.SliderSetting;
import ru.arizona.module.api.setting.impl.StringSetting;
import ru.arizona.module.impl.visuals.Hud;
import ru.arizona.util.render.animation.util.Animation;
import ru.arizona.util.render.core.Renderer2D;
import ru.arizona.util.render.math.animation.Translate;
import ru.arizona.util.render.math.animation.anim.util.Animation2;
import ru.arizona.util.render.math.animation.anim.util.Easings;
import ru.arizona.util.render.math.animation.impl.EaseInOutQuad;
import ru.arizona.util.render.utils.SoundUtil;

@Environment(EnvType.CLIENT)
public class Module extends Config {
   public IModule module = this.getClass().getAnnotation(IModule.class);
   public static MinecraftClient mc = MinecraftClient.getInstance();
   public String name;
   public int bind;
   public boolean enable;
   public boolean open = false;
   public Category category;
   public String displayName;
   public String description;
   public boolean binding;
   public boolean isRender = true;
   public Translate a = new Translate(0.0F, 0.0F);
   public Animation animation = new Animation();
   public ru.arizona.util.render.math.animation.Animation animation1 = new EaseInOutQuad(300, 1.0);
   public ru.arizona.util.render.math.animation.Animation animation2 = new EaseInOutQuad(300, 1.0);
   public final Animation2 mAnim = new Animation2();
   public ru.arizona.util.render.math.animation.Animation animation3 = new EaseInOutQuad(300, 1.0);
   public ru.arizona.util.render.math.animation.Animation animation4 = new EaseInOutQuad(300, 1.0);

   public Module() {
      this.name = this.module.name();
      this.category = this.module.category();
      if (this.module.bind() == 0) {
         this.bind = -1;
      } else {
         this.bind = this.module.bind();
      }

      this.enable = false;
      this.description = this.module.description();
      this.displayName = this.name;
   }

   public void onEnable() {
      System.out.println("[Module] Enabling: " + this.name);

      try {
         EventManager.register(this);
      } catch (Exception e) {
         System.err.println("[Module] Failed to enable " + this.name + ": " + e.getMessage());
         e.printStackTrace();
         this.enable = false;
         return;
      }

      if (mc.player != null && Arizona.get != null && Arizona.get.manager != null) {
         Hud hud = Arizona.get.manager.get(Hud.class);
         if (hud != null) {
            hud.showNotification("on", ru.arizona.util.Lang.tr(this.name) + " включен", 2400L, Renderer2D.ColorUtil.getTextTwoColor(1, 1));
         }

         SoundUtil.playSound_wav("on", 0.35F);
      }

      this.mAnim.run(1.0, 0.32F, Easings.EXPO_OUT);
   }

   public void onDisable() {
      EventManager.unregister(this);
      if (mc.player != null && Arizona.get != null && Arizona.get.manager != null) {
         Hud hud = Arizona.get.manager.get(Hud.class);
         if (hud != null) {
            hud.showNotification("off", ru.arizona.util.Lang.tr(this.name) + " выключен", 2400L, Renderer2D.ColorUtil.getTextTwoColor(1, 1));
         }

         SoundUtil.playSound_wav("off", 0.35F);
      }

      this.mAnim.run(0.0, 0.32F, Easings.EXPO_OUT);
   }

   public String getDisplayName() {
      return this.displayName;
   }

   public void toggle() {
      this.enable = !this.enable;
      if (this.enable) {
         this.onEnable();
      } else {
         this.onDisable();
      }

      if (Arizona.get.configManager != null) {
         Arizona.get.configManager.autoSave();
      }
   }

   public JsonObject save() {
      JsonObject object = new JsonObject();
      if (this.enable) {
         object.addProperty("enable", this.enable);
      }

      if (this.bind > 0) {
         object.addProperty("keyIndex", this.bind);
      }

      JsonObject propertiesObject = new JsonObject();

      for (Setting set : this.getSettings()) {
         if (set instanceof BooleanSetting) {
            propertiesObject.addProperty(set.name, ((BooleanSetting)set).get());
         } else if (set instanceof ModeSetting) {
            propertiesObject.addProperty(set.name, ((ModeSetting)set).currentMode);
         } else if (set instanceof SliderSetting) {
            propertiesObject.addProperty(set.name, ((SliderSetting)set).current);
         } else if (set instanceof BindSettings) {
            propertiesObject.addProperty(set.name, ((BindSettings)set).key);
         } else if (set instanceof StringSetting) {
            propertiesObject.addProperty(set.name, ((StringSetting)set).input);
         } else if (set instanceof HueSetting) {
            propertiesObject.addProperty(set.name, ((HueSetting)set).current);
         } else if (set instanceof MultiBooleanSetting) {
            JsonObject multiBoolObject = new JsonObject();

            for (BooleanSetting boolSetting : ((MultiBooleanSetting)set).settings) {
               multiBoolObject.addProperty(boolSetting.name, boolSetting.get());
            }

            propertiesObject.add(set.name, multiBoolObject);
         } else if (set instanceof ListSetting) {
            propertiesObject.addProperty(set.name, String.join(",", ((ListSetting)set).selected));
         }
      }

      object.add("Settings", propertiesObject);
      return object;
   }

   public void load(JsonObject object) {
      if (object != null) {
         if (object.has("enable")) {
            this.setState(object.get("enable").getAsBoolean());
         }

         if (object.has("keyIndex")) {
            this.bind = object.get("keyIndex").getAsInt();
         }

         for (Setting set : this.getSettings()) {
            JsonObject propertiesObject = object.getAsJsonObject("Settings");
            if (set != null && propertiesObject != null && propertiesObject.has(set.name)) {
               if (set instanceof BooleanSetting) {
                  ((BooleanSetting)set).set(propertiesObject.get(set.name).getAsBoolean());
               }else if (set instanceof ModeSetting) {
               ((ModeSetting)set).set(propertiesObject.get(set.name).getAsString());
               } else if (set instanceof SliderSetting) {
                  ((SliderSetting)set).set(propertiesObject.get(set.name).getAsFloat());
               } else if (set instanceof BindSettings) {
                  ((BindSettings)set).key = propertiesObject.get(set.name).getAsInt();
               } else if (set instanceof StringSetting) {
                  ((StringSetting)set).input = propertiesObject.get(set.name).getAsString();
               } else if (set instanceof HueSetting) {
                  ((HueSetting)set).current = propertiesObject.get(set.name).getAsFloat();
               } else if (set instanceof MultiBooleanSetting) {
                  if (propertiesObject.get(set.name).isJsonObject()) {
                     JsonObject multiBoolObject = propertiesObject.getAsJsonObject(set.name);

                     for (BooleanSetting boolSetting : ((MultiBooleanSetting)set).settings) {
                        if (multiBoolObject.has(boolSetting.name)) {
                           boolSetting.set(multiBoolObject.get(boolSetting.name).getAsBoolean());
                        }
                     }
                  }
               } else if (set instanceof ListSetting) {
                  ListSetting listSetting = (ListSetting)set;
                  listSetting.selected = new ArrayList<>();

                  String raw = propertiesObject.get(set.name).getAsString();
                  if (!raw.isEmpty()) {
                     String[] split = raw.split(",");

                     for (String s : split) {
                        String value = s.trim();
                        if (listSetting.list.contains(value) && !listSetting.selected.contains(value)) {
                           listSetting.selected.add(value);
                        }
                     }
                  }
               }
            }
         }
      }
   }

   public int getBind() {
      return this.bind;
   }

   public void setState(boolean enable) {
      if (this.enable == enable) {
         return;
      }

      this.enable = enable;

      if (enable) {
         this.onEnable();
      } else {
         this.onDisable();
      }
   }

   public void setEnable(boolean enable) {
      this.enable = !enable;
      if (enable) {
         this.onEnable();
      } else {
         this.onDisable();
      }
   }
}
