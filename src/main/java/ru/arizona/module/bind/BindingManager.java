package ru.arizona.module.bind;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.Collection;
import java.util.Map.Entry;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.MinecraftClient;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import ru.arizona.Arizona;
import ru.arizona.event.EventInit;
import ru.arizona.event.EventManager;
import ru.arizona.event.input.KeyInputEvent;
import ru.arizona.event.input.MouseButtonEvent;
import ru.arizona.module.api.Module;
import ru.arizona.module.api.setting.Setting;
import ru.arizona.util.render.utils.KeyUtil;

@Environment(EnvType.CLIENT)
public class BindingManager {
   private static final BindingManager INSTANCE = new BindingManager();
   private final Map<BindingKey, SettingBinding> settingBindings = new ConcurrentHashMap<>();
   private boolean initialized = false;
   private boolean awaitingCapture = false;

   public static BindingManager getInstance() {
      return INSTANCE;
   }

   public void initialize() {
      if (!this.initialized) {
         EventManager.register(this);
         this.initialized = true;
      }
   }

   @EventInit
   public void onKeyInput(KeyInputEvent event) {
      if (this.awaitingCapture || Arizona.get.manager == null) {
         return;
      }

      if (event.action() == 1) {
         Module[] modules = Arizona.get.manager.getBind(event.key());
         if (modules != null) {
            for (Module module : modules) {
               module.toggle();
            }
         }

         this.triggerSettingBindings(event.key());
      } else if (event.action() == 0) {
         this.releaseSettingBindings(event.key());
      }
   }

   @EventInit
   public void onMouseInput(MouseButtonEvent event) {
      if (this.awaitingCapture || Arizona.get.manager == null) {
         return;
      }

      MinecraftClient client = MinecraftClient.getInstance();
      if (client != null && client.currentScreen != null) {
         return;
      }

      int bindCode = KeyUtil.mouseButtonToKey(event.button());
      if (event.isPress()) {
         Module[] modules = Arizona.get.manager.getBind(bindCode);
         if (modules != null) {
            for (Module module : modules) {
               module.toggle();
            }
         }

         this.triggerSettingBindings(bindCode);
      } else if (event.isRelease()) {
         this.releaseSettingBindings(bindCode);
      }
   }

   public void clearAllBindings() {
      this.settingBindings.clear();
   }

   public void clearModuleBinds(String name) {
      this.settingBindings.keySet().removeIf(key -> key.moduleName().equals(name));
   }

   public void setAwaitingCapture(boolean awaiting) {
      this.awaitingCapture = awaiting;
   }

   public boolean isAwaitingCapture() {
      return this.awaitingCapture;
   }

   public void updateModuleBinding(Module module, int keyCode, BindingMode mode) {
      if (module != null) {
         module.bind = keyCode;
      }
   }

   public void putSettingBinding(Module module, Setting setting, BindingMode mode, int keyCode, Object targetValue) {
      if (module != null && setting != null && keyCode != -1) {
         this.settingBindings.put(new BindingKey(module.name, setting.name), new SettingBinding(module, setting, mode, keyCode, targetValue));
      }
   }

   public void removeSettingBinding(String moduleName, String settingName) {
      this.settingBindings.remove(new BindingKey(moduleName, settingName));
   }

   public SettingBinding getSettingBinding(String moduleName, String settingName) {
      return this.settingBindings.get(new BindingKey(moduleName, settingName));
   }

   public Collection<SettingBinding> getSettingBindings() {
      return this.settingBindings.values();
   }

   public JsonObject save() {
      JsonObject root = new JsonObject();

      for (Entry<BindingKey, SettingBinding> entry : this.settingBindings.entrySet()) {
         SettingBinding binding = entry.getValue();
         JsonElement value = SettingValues.serialize(binding.targetValue());
         if (value == null) {
            continue;
         }

         JsonObject object = new JsonObject();
         object.addProperty("setting", entry.getKey().settingName());
         object.addProperty("key", binding.keyCode());
         object.addProperty("mode", binding.mode().name());
         object.add("value", value);
         root.add(entry.getKey().moduleName() + "/" + entry.getKey().settingName(), object);
      }

      return root;
   }

   public void load(JsonObject root) {
      this.settingBindings.clear();
      if (root == null || Arizona.get.manager == null) {
         return;
      }

      for (String key : root.keySet()) {
         if (!root.get(key).isJsonObject()) {
            continue;
         }

         JsonObject object = root.getAsJsonObject(key);
         int slash = key.indexOf('/');
         if (slash <= 0) {
            continue;
         }

         String moduleName = key.substring(0, slash);
         Module module = Arizona.get.manager.getModules().stream().filter(m -> m != null && moduleName.equals(m.name)).findFirst().orElse(null);
         if (module == null) {
            continue;
         }

         String settingName = object.has("setting") ? object.get("setting").getAsString() : key.substring(slash + 1);
         Setting setting = module.getSettings().stream().filter(s -> s != null && settingName.equals(s.name)).findFirst().orElse(null);
         if (setting == null || !object.has("key") || !object.has("value")) {
            continue;
         }

         Object value = SettingValues.deserialize(setting, object.get("value"));
         if (value == null) {
            continue;
         }

         BindingMode mode = object.has("mode") ? parseMode(object.get("mode").getAsString()) : BindingMode.TOGGLE;
         this.putSettingBinding(module, setting, mode, object.get("key").getAsInt(), value);
      }
   }

   private static BindingMode parseMode(String name) {
      try {
         return BindingMode.valueOf(name);
      } catch (IllegalArgumentException e) {
         return BindingMode.TOGGLE;
      }
   }

   private void triggerSettingBindings(int keyCode) {
      for (SettingBinding binding : this.settingBindings.values()) {
         if (binding.keyCode() == keyCode) {
            binding.apply();
         }
      }
   }

   private void releaseSettingBindings(int keyCode) {
      for (SettingBinding binding : this.settingBindings.values()) {
         if (binding.keyCode() == keyCode) {
            binding.release();
         }
      }
   }

   public String formatKeyName(int keyCode) {
      return keyCode == -1 ? "None" : KeyUtil.getKey(keyCode);
   }

   @Environment(EnvType.CLIENT)
   private record BindingKey(String moduleName, String settingName) {
   }

   @Environment(EnvType.CLIENT)
   public record SettingBinding(Module module, Setting setting, BindingMode mode, int keyCode, Object targetValue) {
      // Remembers the pre-trigger value so HOLD can restore it on release.
      private static final Map<Setting, Object> HELD_VALUES = new ConcurrentHashMap<>();

      void apply() {
         if (this.mode == BindingMode.HOLD) {
            HELD_VALUES.putIfAbsent(this.setting, SettingValues.read(this.setting));
         }

         SettingValues.write(this.setting, this.targetValue);
      }

      void release() {
         if (this.mode == BindingMode.HOLD) {
            Object previous = HELD_VALUES.remove(this.setting);
            if (previous != null) {
               SettingValues.write(this.setting, previous);
            }
         }
      }
   }
}
