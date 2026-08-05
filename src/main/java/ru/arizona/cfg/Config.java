package ru.arizona.cfg;

import com.google.gson.JsonObject;
import java.io.File;
import java.util.HashMap;
import java.util.Map;
import java.util.Map.Entry;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import ru.arizona.Arizona;
import ru.arizona.module.api.Module;
import ru.arizona.module.bind.BindingManager;
import ru.arizona.ui.draggable.DraggableManager;
import ru.arizona.util.render.math.animation.Animation;
import ru.arizona.util.render.math.animation.impl.EaseInOutQuad;

@Environment(EnvType.CLIENT)
public final class Config implements ConfigUpdater {
   private final String name;
   private final File file;
   public Animation animation1 = new EaseInOutQuad(500, 1.0);
   public Animation animation2 = new EaseInOutQuad(300, 1.0);
   public Animation animation3 = new EaseInOutQuad(300, 1.0);
   public Animation animation4 = new EaseInOutQuad(300, 1.0);
   public Animation animation5 = new EaseInOutQuad(500, 1.0);

   public Config(String name) {
      this.name = name;
      this.file = new File(ConfigManager.getConfigDirectoryPath(), name + ".json");

      try {
         File parent = this.file.getParentFile();
         if (parent != null && !parent.exists()) {
            parent.mkdirs();
         }

         if (!this.file.exists()) {
            this.file.createNewFile();
         }
      } catch (Exception exception) {
         exception.printStackTrace();
      }
   }

   public File getFile() {
      return this.file;
   }

   public String getName() {
      return this.name;
   }

   @Override
   public JsonObject save() {
      JsonObject jsonObject = new JsonObject();
      JsonObject modulesObject = new JsonObject();

      for (Module module : Arizona.get.manager.module) {
         modulesObject.add(module.name, module.save());
      }

      jsonObject.add("Features", modulesObject);
      JsonObject draggablePositions = new JsonObject();
      Map<String, DraggableManager.NormalizedPosition> positions = DraggableManager.getInstance().snapshotNormalizedPositions();

      for (Entry<String, DraggableManager.NormalizedPosition> entry : positions.entrySet()) {
         JsonObject posObject = new JsonObject();
         posObject.addProperty("x", entry.getValue().x());
         posObject.addProperty("y", entry.getValue().y());
         draggablePositions.add(entry.getKey(), posObject);
      }

      jsonObject.add("DraggablePositions", draggablePositions);

      JsonObject draggableScales = new JsonObject();
      Map<String, Float> scales = DraggableManager.getInstance().snapshotScales();
      for (Entry<String, Float> entry : scales.entrySet()) {
         draggableScales.addProperty(entry.getKey(), entry.getValue());
      }
      jsonObject.add("DraggableScales", draggableScales);
      jsonObject.add("SettingBindings", BindingManager.getInstance().save());

      return jsonObject;
   }
   @Override
   public void load(JsonObject object) {
      if (object == null) {
         return;
      }

      System.out.println("[Config] Loading config: " + this.name);

      if (object.has("Features") && object.get("Features").isJsonObject()) {
         JsonObject modulesObject = object.getAsJsonObject("Features");
         int enabledCount = 0;

         for (Module module : Arizona.get.manager.module) {
            if (module.enable) {
               module.toggle();
            }

            if (modulesObject.has(module.name)) {
               module.load(modulesObject.getAsJsonObject(module.name));
               if (module.enable) {
                  enabledCount++;
                  System.out.println("[Config] Module enabled: " + module.name);
               }
            }
         }

         System.out.println("[Config] Total modules enabled: " + enabledCount);
      }

      if (object.has("DraggablePositions") && object.get("DraggablePositions").isJsonObject()) {
         JsonObject draggablePositions = object.getAsJsonObject("DraggablePositions");
         Map<String, DraggableManager.NormalizedPosition> positions = new HashMap<>();

         for (String key : draggablePositions.keySet()) {
            JsonObject posObject = draggablePositions.getAsJsonObject(key);
            if (posObject.has("x") && posObject.has("y")) {
               float x = posObject.get("x").getAsFloat();
               float y = posObject.get("y").getAsFloat();

               try {
                  positions.put(key, new DraggableManager.NormalizedPosition(x, y));
               } catch (Exception e) {
                  System.out.println("[Config] Failed to load position for: " + key);
               }
            }
         }

         DraggableManager.getInstance().loadNormalizedPositions(positions);
         System.out.println("[Config] Loaded " + positions.size() + " draggable positions");
      }

      if (object.has("DraggableScales") && object.get("DraggableScales").isJsonObject()) {
         JsonObject draggableScales = object.getAsJsonObject("DraggableScales");
         Map<String, Float> scales = new HashMap<>();
         for (String key : draggableScales.keySet()) {
            try {
               scales.put(key, draggableScales.get(key).getAsFloat());
            } catch (Exception ignored) {
            }
         }
         DraggableManager.getInstance().loadScales(scales);
         System.out.println("[Config] Loaded " + scales.size() + " draggable scales");
      }

      if (object.has("SettingBindings") && object.get("SettingBindings").isJsonObject()) {
         BindingManager.getInstance().load(object.getAsJsonObject("SettingBindings"));
      }
   }
}
