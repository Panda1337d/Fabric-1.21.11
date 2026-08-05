package ru.arizona.cfg;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.util.ArrayList;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.apache.commons.io.FilenameUtils;
import ru.arizona.Arizona;

@Environment(EnvType.CLIENT)
public final class ConfigManager extends Manager<Config> {
   private static final String OS = System.getProperty("os.name").toLowerCase();
   private static final boolean IS_WINDOWS = OS.contains("win");
   private static final boolean IS_LINUX = OS.contains("nix") || OS.contains("nux") || OS.contains("aix");
   private static File configDirectory;
   private static final ArrayList<Config> loadedConfigs = new ArrayList<>();

   public static File getConfigDirectoryPath() {
      return getConfigDirectory();
   }

   private static File getConfigDirectory() {
      if (configDirectory == null) {
         if (IS_LINUX) {
            String homeDir = System.getProperty("user.home");
            configDirectory = new File(homeDir, ".arizona" + File.separator + "configs" + File.separator + "cfg");
         } else {
            if (Arizona.get != null && Arizona.get.root != null) {
               configDirectory = new File(Arizona.get.root, "configs" + File.separator + "cfg");
            } else {
               // Fallback if Arizona.get is not initialized yet
               configDirectory = new File(System.getProperty("user.home"), ".arizona" + File.separator + "configs" + File.separator + "cfg");
            }
         }
      }
      return configDirectory;
   }

   public ConfigManager() {
      this.setContents(loadConfigs());
      getConfigDirectory().mkdirs();
   }

   private static ArrayList<Config> loadConfigs() {
      loadedConfigs.clear();

      File configDir = getConfigDirectory();
      if (!configDir.exists()) {
         configDir.mkdirs();
      }

      File[] files = configDir.listFiles(file ->
              file != null
                      && file.isFile()
                      && FilenameUtils.getExtension(file.getName()).equalsIgnoreCase("json")
      );

      if (files != null) {
         for (File file : files) {
            String name = FilenameUtils.removeExtension(file.getName()).replace(" ", "");
            loadedConfigs.add(new Config(name));
         }
      }

      return loadedConfigs;
   }
   public void load() {
      this.setContents(loadConfigs());
   }

   public boolean loadConfig(String configName) {
      if (configName == null || configName.trim().isEmpty()) {
         return false;
      }

      Config config = this.findConfig(configName);
      if (config == null || config.getFile() == null || !config.getFile().exists()) {
         return false;
      }

      if (config.getFile().length() <= 0L) {
         return false;
      }

      try (FileReader reader = new FileReader(config.getFile())) {
         JsonObject object = JsonParser.parseReader(reader).getAsJsonObject();

         if (object == null) {
            return false;
         }

         config.load(object);
         return true;
      } catch (Exception exception) {
         exception.printStackTrace();
         return false;
      }
   }

   public boolean saveConfig(String configName) {
      if (configName == null || configName.trim().isEmpty()) {
         return false;
      }

      String cleanName = configName.replace(" ", "");

      Config config = this.findConfig(cleanName);
      if (config == null) {
         config = new Config(cleanName);
         this.getContents().add(config);
      }

      File dir = getConfigDirectory();
      if (!dir.exists()) {
         dir.mkdirs();
      }

      String contentPrettyPrint = new GsonBuilder().setPrettyPrinting().create().toJson(config.save());

      try (FileWriter writer = new FileWriter(config.getFile())) {
         writer.write(contentPrettyPrint);
         return true;
      } catch (IOException exception) {
         exception.printStackTrace();
         return false;
      }
   }

   public Config findConfig(String configName) {
      if (configName == null || configName.trim().isEmpty()) {
         return null;
      }

      String cleanName = configName.replace(" ", "");

      for (Config config : this.getContents()) {
         if (config.getName().equalsIgnoreCase(cleanName)) {
            return config;
         }
      }

      File file = new File(getConfigDirectory(), cleanName + ".json");
      if (file.exists()) {
         Config config = new Config(cleanName);
         this.getContents().add(config);
         return config;
      }

      return null;
   }

   public boolean deleteConfig(String configName) {
      if (configName == null) {
         return false;
      } else {
         Config config;
         if ((config = this.findConfig(configName)) == null) {
            return false;
         } else {
            File f = config.getFile();
            this.getContents().remove(config);
            return f.exists() && f.delete();
         }
      }
   }

   public void autoSave() {
      if (Arizona.get.configManager != null) {
         this.saveConfig("default");
      }
   }
}
