package ru.arizona.module.impl.visuals.HUD;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ChatScreen;
import ru.arizona.module.impl.visuals.Hud;
import ru.arizona.ui.draggable.DraggableManager;
import ru.arizona.util.render.animation.util.Easings;
import ru.arizona.util.render.core.Renderer2D;
import ru.arizona.util.render.math.ScaledResolution;
import ru.arizona.util.render.text.FontRegistry;

@Environment(EnvType.CLIENT)
public class InformationHUD {
   public static MinecraftClient mc = MinecraftClient.getInstance();
   private static double prevX = 0.0;
   private static double prevY = 0.0;
   private static double prevZ = 0.0;
   private static long prevTime = 0L;
   private static float bps = 0.0F;

   public static void information(Renderer2D r2) {
      if (mc.player == null) {
         return;
      }
      Hud.animC.update();
      ScaledResolution sr = new ScaledResolution(mc);
      boolean chat = mc.currentScreen instanceof ChatScreen;
      Hud.animC.run(chat ? 1.0 : 0.0, 0.8F, Easings.CIRC_OUT, false);
      long currentTime = System.currentTimeMillis();
      if (prevTime != 0L && currentTime - prevTime >= 50L) {
         double dx = mc.player.getX() - prevX;
         double dy = mc.player.getY() - prevY;
         double dz = mc.player.getZ() - prevZ;
         double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
         double timeDelta = (currentTime - prevTime) / 1000.0;
         if (timeDelta > 0.0) {
            bps = (float)(distance / timeDelta);
         }

         prevX = mc.player.getX();
         prevY = mc.player.getY();
         prevZ = mc.player.getZ();
         prevTime = currentTime;
      } else if (prevTime == 0L) {
         prevX = mc.player.getX();
         prevY = mc.player.getY();
         prevZ = mc.player.getZ();
         prevTime = currentTime;
      }

      int playerX = (int)mc.player.getX();
      int playerY = (int)mc.player.getY();
      int playerZ = (int)mc.player.getZ();
      String xStr = String.valueOf(playerX);
      String yStr = String.valueOf(playerY);
      String zStr = String.valueOf(playerZ);
      float fontSize = 28.0F;
      float coordsWidth = r2.measureText(FontRegistry.INTER_MEDIUM, xStr, fontSize).width
         + r2.measureText(FontRegistry.INTER_MEDIUM, "x ", fontSize).width
         + r2.measureText(FontRegistry.INTER_MEDIUM, yStr, fontSize).width
         + r2.measureText(FontRegistry.INTER_MEDIUM, "y ", fontSize).width
         + r2.measureText(FontRegistry.INTER_MEDIUM, zStr, fontSize).width
         + r2.measureText(FontRegistry.INTER_MEDIUM, "z", fontSize).width;
      String bpsValue = String.format("%.1f", bps);
      float bpsWidth = r2.measureText(FontRegistry.INTER_MEDIUM, bpsValue, 28.0F).width + r2.measureText(FontRegistry.INTER_MEDIUM, "bps", 28.0F).width;

      float totalWidth = coordsWidth + bpsWidth + 100.0F;
      float totalHeight = 40.64F;

      float preferredX = 20.0F;
      float preferredY = sr.getHeight() * 2 - 75.0F + (20.0F + -20.0F * Hud.animC.get());

      DraggableManager.DragSession session = DraggableManager.getInstance()
         .beginDrag("informationHUD", preferredX, preferredY, totalWidth, totalHeight);
      float x = session.positionX();
      float y = session.positionY();

      Hud.drawClientRect(r2, x, y, totalWidth, totalHeight, 13.0F, 1.0F, 1.0F);
      r2.text(FontRegistry.ICONS, x + 16.96F, y + 28.0F, 32.0F, "1", Renderer2D.ColorUtil.getMainColor(1, 1));

      float textX = x + 42.4F;
      float textY = y + 25.0F;
      r2.text(FontRegistry.INTER_MEDIUM, textX, textY, fontSize, xStr, Renderer2D.ColorUtil.getTextColor(1, 1));
      textX += r2.measureText(FontRegistry.INTER_MEDIUM, xStr, fontSize).width;
      r2.text(FontRegistry.INTER_MEDIUM, textX, textY, fontSize, "x ", Renderer2D.ColorUtil.getMainColor(1, 1));
      textX += r2.measureText(FontRegistry.INTER_MEDIUM, "x ", fontSize).width;
      r2.text(FontRegistry.INTER_MEDIUM, textX, textY, fontSize, yStr, Renderer2D.ColorUtil.getTextColor(1, 1));
      textX += r2.measureText(FontRegistry.INTER_MEDIUM, yStr, fontSize).width;
      r2.text(FontRegistry.INTER_MEDIUM, textX, textY, fontSize, "y ", Renderer2D.ColorUtil.getMainColor(1, 1));
      textX += r2.measureText(FontRegistry.INTER_MEDIUM, "y ", fontSize).width;
      r2.text(FontRegistry.INTER_MEDIUM, textX, textY, fontSize, zStr, Renderer2D.ColorUtil.getTextColor(1, 1));
      textX += r2.measureText(FontRegistry.INTER_MEDIUM, zStr, fontSize).width;
      r2.text(FontRegistry.INTER_MEDIUM, textX, textY, fontSize, "z", Renderer2D.ColorUtil.getMainColor(1, 1));

      r2.rect(x + coordsWidth + 48.4F, y + 15.0F, 2.34F, 11.21F, 4.0F, Renderer2D.ColorUtil.replAlpha(Renderer2D.ColorUtil.getMainColor(1, 1), 80));
      r2.text(FontRegistry.ICONS, x + coordsWidth + 58.4F, y + 28.0F, 32.0F, "2", Renderer2D.ColorUtil.getMainColor(1, 1));
      float bpsTextX = x + coordsWidth + 82.4F;
      r2.text(FontRegistry.INTER_MEDIUM, bpsTextX, y + 25.0F, fontSize, bpsValue, Renderer2D.ColorUtil.getTextColor(1, 1));
      bpsTextX += r2.measureText(FontRegistry.INTER_MEDIUM, bpsValue, fontSize).width;
      r2.text(FontRegistry.INTER_MEDIUM, bpsTextX, y + 25.0F, fontSize, "bps", Renderer2D.ColorUtil.getMainColor(1, 1));

      DraggableManager.getInstance().endDrag(session);
   }
}
