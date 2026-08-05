package ru.arizona.util.render.texture;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryStack;
import ru.arizona.util.render.backends.gl.GlBackend;
import ru.arizona.util.render.backends.gl.ResourceUtils;

@Environment(EnvType.CLIENT)
public final class TextureLoader {
   private static GlBackend backend;
   private static final Map<String, Integer> textureCache = new HashMap<>();

   private TextureLoader() {
   }

   public static void initialize(GlBackend glBackend) {
      backend = glBackend;
   }

   public static int load(String resourcePath) {
      if (backend == null) {
         throw new IllegalStateException("TextureLoader.initialize() must be called first");
      } else {
         Integer cached = textureCache.get(resourcePath);
         if (cached != null) {
            return cached;
         } else {
            int textureId = loadTexture(resourcePath);
            if (textureId > 0) {
               textureCache.put(resourcePath, textureId);
            }

            return textureId;
         }
      }
   }

   private static int loadTexture(String resourcePath) {
      ByteBuffer imageBuffer;
      try {
         imageBuffer = ResourceUtils.readBinary(resourcePath);
      } catch (Exception e) {
         System.err.println("Failed to read texture resource: " + resourcePath);
         e.printStackTrace();
         return 0;
      }

      try (MemoryStack stack = MemoryStack.stackPush()) {
         IntBuffer w = stack.mallocInt(1);
         IntBuffer h = stack.mallocInt(1);
         IntBuffer comp = stack.mallocInt(1);
         ByteBuffer image = STBImage.stbi_load_from_memory(imageBuffer, w, h, comp, 4);
         if (image == null) {
            System.err.println("Failed to decode texture: " + resourcePath + " - " + STBImage.stbi_failure_reason());
            return 0;
         }

         int width = w.get(0);
         int height = h.get(0);
         int textureId = backend.createMsdfTexture(width, height, image);
         STBImage.stbi_image_free(image);
         System.out.println("[TextureLoader] Loaded: " + resourcePath + " (" + width + "x" + height + ") -> ID " + textureId);
         return textureId;
      }
   }

   public static void clearCache() {
      textureCache.clear();
   }
}
