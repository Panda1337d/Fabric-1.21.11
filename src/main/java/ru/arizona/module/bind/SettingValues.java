package ru.arizona.module.bind;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import ru.arizona.module.api.setting.Setting;
import ru.arizona.module.api.setting.impl.BooleanSetting;
import ru.arizona.module.api.setting.impl.HueSetting;
import ru.arizona.module.api.setting.impl.ListSetting;
import ru.arizona.module.api.setting.impl.ModeSetting;
import ru.arizona.module.api.setting.impl.SliderSetting;
import ru.arizona.ui.gui.widget.settings.HSBColor;

@Environment(EnvType.CLIENT)
public final class SettingValues {
   private SettingValues() {
   }

   public static Object read(Setting setting) {
      if (setting instanceof BooleanSetting booleanSetting) {
         return booleanSetting.get();
      } else if (setting instanceof ModeSetting modeSetting) {
         return modeSetting.get();
      } else if (setting instanceof SliderSetting sliderSetting) {
         return sliderSetting.current;
      } else if (setting instanceof ListSetting listSetting) {
         return new ArrayList<>(listSetting.selected);
      } else if (setting instanceof HueSetting hueSetting) {
         return hueSetting.current;
      } else {
         return null;
      }
   }

   @SuppressWarnings("unchecked")
   public static void write(Setting setting, Object value) {
      if (setting instanceof BooleanSetting booleanSetting && value instanceof Boolean state) {
         booleanSetting.set(state);
      } else if (setting instanceof ModeSetting modeSetting && value instanceof String mode) {
         modeSetting.set(mode);
      } else if (setting instanceof SliderSetting sliderSetting && value instanceof Number number) {
         sliderSetting.current = (float)Math.max(sliderSetting.minimum, Math.min(sliderSetting.maximum, number.doubleValue()));
      } else if (setting instanceof ListSetting listSetting && value instanceof Collection<?> collection) {
         listSetting.selected = new ArrayList<>((Collection<? extends String>)collection);
      } else if (setting instanceof HueSetting hueSetting) {
         if (value instanceof HSBColor hsb) {
            hueSetting.current = hsb.hue();
            hueSetting.saturation = hsb.saturation();
            hueSetting.brightness = hsb.brightness();
         } else if (value instanceof Number number) {
            hueSetting.current = number.floatValue();
         }
      }
   }

   public static JsonElement serialize(Object value) {
      if (value instanceof Boolean state) {
         return new JsonPrimitive(state);
      } else if (value instanceof Number number) {
         return new JsonPrimitive(number);
      } else if (value instanceof String text) {
         return new JsonPrimitive(text);
      } else if (value instanceof Collection<?> collection) {
         JsonArray array = new JsonArray();
         collection.forEach(element -> array.add(String.valueOf(element)));
         return array;
      } else if (value instanceof HSBColor hsb) {
         return new JsonPrimitive(hsb.hue());
      } else {
         return null;
      }
   }

   public static Object deserialize(Setting setting, JsonElement element) {
      if (element == null) {
         return null;
      } else if (setting instanceof BooleanSetting && element.isJsonPrimitive()) {
         return element.getAsBoolean();
      } else if (setting instanceof ModeSetting && element.isJsonPrimitive()) {
         return element.getAsString();
      } else if ((setting instanceof SliderSetting || setting instanceof HueSetting) && element.isJsonPrimitive()) {
         return element.getAsFloat();
      } else if (setting instanceof ListSetting && element.isJsonArray()) {
         List<String> selected = new ArrayList<>();
         element.getAsJsonArray().forEach(entry -> selected.add(entry.getAsString()));
         return selected;
      } else {
         return null;
      }
   }
}
