package ru.arizona.module.impl.visuals.HUD;

import java.util.ArrayList;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import ru.arizona.Arizona;
import ru.arizona.module.api.Category;
import ru.arizona.module.api.Module;
import ru.arizona.module.impl.visuals.Hud;
import ru.arizona.ui.draggable.DraggableManager;
import ru.arizona.util.color.ColorUtil;
import ru.arizona.util.render.core.Renderer2D;
import ru.arizona.util.render.math.ScaledResolution;
import ru.arizona.util.render.math.animation.Translate;
import ru.arizona.util.render.text.FontRegistry;

@Environment(EnvType.CLIENT)
public class ArrayListHUD {
   public static ArrayList<Module> modules = new ArrayList<>();

   public static float deltaTime() {
      return MinecraftClient.getInstance().getCurrentFps() > 0.0F ? 1.0F / MinecraftClient.getInstance().getCurrentFps() : 1.0F;
   }

   public static void arraylist(Renderer2D r2) {
      modules.clear();
      if (Arizona.get != null && Arizona.get.manager != null) {
         for (Module m : Arizona.get.manager.module) {
            if (m.category != Category.Visuals && m.enable) {
               modules.add(m);
            }
         }
      }

      if (modules.isEmpty()) {
         return;
      }

      modules.sort(
         (f1, f2) -> r2.measureText(FontRegistry.INTER_MEDIUM, ru.arizona.util.Lang.tr(f1.getDisplayName()), 32.0F).width
               > r2.measureText(FontRegistry.INTER_MEDIUM, ru.arizona.util.Lang.tr(f2.getDisplayName()), 32.0F).width
            ? -1
            : 1
      );

      float maxModuleWidth = 0.0F;
      for (Module m : modules) {
         float w = r2.measureText(FontRegistry.INTER_MEDIUM, m.name, 32.0F).width + 12.0F;
         if (w > maxModuleWidth) maxModuleWidth = w;
      }
      float listWidth = Math.max(maxModuleWidth, 40.0F);
      float listHeight = Math.max(modules.size() * 24.0F + 10.0F, 39.0F);

      float preferredX = 20.0F;
      float preferredY = 120.0F;
      DraggableManager.DragSession session = DraggableManager.getInstance()
            .beginDrag("arrayList", preferredX, preferredY, listWidth, listHeight);
      ScaledResolution sr = new ScaledResolution(MinecraftClient.getInstance());
      float x = clamp(session.positionX(), 1.0F, Math.max(1.0F, sr.getWidth() - listWidth - 1.0F));
      float y = clamp(session.positionY(), 1.0F, Math.max(1.0F, sr.getHeight() - listHeight - 1.0F));

      int count = 0;
      for (Module mx : modules) {
         Translate translate = mx.a;
         float offset = count * 24.0F;
         translate.interpolate(0.0F, offset, 15.0F * deltaTime());
         mx.isRender = true;
         count++;
      }

      for (Module module : modules) {
         if (!module.isRender) continue;
         Translate translate = module.a;
         float pillX = clamp(translate.getX() + x, 1.0F, Math.max(1.0F, sr.getWidth() - 1.0F));
         float pillY = translate.getY() + y + 5.0F;
         float pillW = r2.measureText(FontRegistry.INTER_MEDIUM, ru.arizona.util.Lang.tr(module.name), 32.0F).width + 12.0F;
         if (pillX + pillW > sr.getWidth() - 1.0F) {
            pillW = Math.max(0.0F, sr.getWidth() - 1.0F - pillX);
         }
         float pillH = 20.0F;
         if (pillW > 1.0F) {
            Hud.drawClientRectLight(r2, pillX, pillY, pillW, pillH, 6.0F, 1.0F, 1.0F);
         }
      }

      int baseColor = Renderer2D.ColorUtil.getMainColor(16, 0);
      for (Module module : modules) {
         if (!module.isRender) continue;
         Translate translate = module.a;
         float fontSize = 32.0F;
         float textHeight = r2.measureText(FontRegistry.INTER_MEDIUM, ru.arizona.util.Lang.tr(module.name), fontSize).height;
         float pillY = translate.getY() + y + 5.0F;
         float pillH = 20.0F;
         float textY = pillY + pillH / 2.0F + textHeight * 0.5F - 1.0F;
         float textX = clamp(translate.getX() + x + 6.0F, 1.0F, Math.max(1.0F, sr.getWidth() - 1.0F));
         r2.text(FontRegistry.INTER_MEDIUM, textX, textY, fontSize, ru.arizona.util.Lang.tr(module.name), baseColor);
      }

      DraggableManager.getInstance().endDrag(session);
   }

   private static float clamp(float value, float min, float max) {
      if (value < min) {
         return min;
      }
      return value > max ? max : value;
   }
}

