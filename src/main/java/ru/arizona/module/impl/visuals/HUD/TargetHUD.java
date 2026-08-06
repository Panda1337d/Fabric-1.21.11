package ru.arizona.module.impl.visuals.HUD;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.PlayerSkinDrawer;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.util.DefaultSkinHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.SkinTextures;
import ru.arizona.module.impl.combat.HitAura;
import ru.arizona.module.impl.combat.LegitAura;
import ru.arizona.ui.draggable.DraggableManager;
import ru.arizona.util.render.animation.util.Animation;
import ru.arizona.util.render.animation.util.Easings;
import ru.arizona.util.render.core.Renderer2D;
import ru.arizona.util.render.math.ScaledResolution;
import ru.arizona.util.render.math.animation.AnimationMath;
import ru.arizona.util.render.text.FontRegistry;

@Environment(EnvType.CLIENT)
public class TargetHUD {
   public static MinecraftClient mc = MinecraftClient.getInstance();

   // ---- Панель ----
private static final float RECT_W       = 108f;
private static final float RECT_H       = 40f;
private static final float PANEL_RADIUS = 7f;

// ---- Голова (квадрат слева, вертикально по центру) ----
private static final float HEAD_SIZE    = 30f;
private static final float HEAD_PAD_X   = 5f;
private static final float HEAD_PAD_Y   = (RECT_H - HEAD_SIZE) / 2f;  // = 5

// ---- Контент правее головы ----
private static final float CONTENT_X    = HEAD_PAD_X + HEAD_SIZE + 7f; // = 42

// Имя сверху
private static final float NAME_X       = CONTENT_X;
private static final float NAME_Y       = 7.5f;
private static final float NAME_SIZE    = 12.5f;

// HP-бар снизу
private static final float BAR_X        = CONTENT_X;
private static final float BAR_Y        = 26.5f;
private static final float BAR_W        = RECT_W - CONTENT_X - 9f;    // = 57
private static final float BAR_H        = 5f;
private static final float BAR_RADIUS   = 2.5f;

// Число HP + треугольный маркер
private static final float HP_SIZE      = 9.5f;
private static final float MARK_SIZE    = 9f;

   public static Animation openAnimation = new Animation();

   private static float animatedHealthWidth = 0.0F;
   private static float animatedBackWidth = 0.0F;
   private static float animatedAbsorptionWidth = 0.0F;
   private static int lastTargetId = Integer.MIN_VALUE;
   private static LivingEntity lastTarget = null;

   public static void targetHUD(Renderer2D r2, DrawContext drawContext) {
      LivingEntity target = resolveTarget();
      boolean preview = target == null && mc.currentScreen instanceof ChatScreen && mc.player != null;
      boolean visible = target != null || preview;

      openAnimation.update();
      openAnimation.run(visible ? 1.0 : 0.0, 0.22F, visible ? Easings.EXPO_OUT : Easings.EXPO_IN, true);

      float alpha = openAnimation.get();
      if (alpha <= 0.001F && !visible) {
         return;
      }

      if (target == null && preview) {
         target = mc.player;
      } else if (target != null) {
         lastTarget = target;
      } else if (lastTarget != null && lastTarget.isAlive() && alpha > 0.01F) {
         target = lastTarget;
      }

      if (target == null) {
         return;
      }

      if (target.getId() != lastTargetId) {
         lastTargetId = target.getId();
         animatedHealthWidth = 0.0F;
         animatedBackWidth = 0.0F;
         animatedAbsorptionWidth = 0.0F;
      }

      ScaledResolution sr = new ScaledResolution(mc);
      float preferredX = (sr.getWidth() - RECT_W) / 2.0F;
      float preferredY = (sr.getHeight() - RECT_H) / 2.0F;

      DraggableManager.DragSession session = DraggableManager.getInstance()
            .beginDrag("targetHUD", preferredX, preferredY, RECT_W, RECT_H);

      float x = session.positionX();
      float y = session.positionY() + (1.0F - alpha) * 8.0F;

      drawPanel(r2, x, y, alpha);
      drawHead(r2, drawContext, target, x, y, session.scale(), alpha);
      drawName(r2, target, x, y, alpha);
      drawHealth(r2, target, x, y, alpha);

      DraggableManager.getInstance().endDrag(session);
   }

   private static LivingEntity resolveTarget() {
      if (HitAura.target != null && HitAura.target.isAlive()) {
         return HitAura.target;
      }

      if (LegitAura.target != null && LegitAura.target.isAlive()) {
         return LegitAura.target;
      }

      Entity visual = LegitAura.getVisualTarget();
      if (visual instanceof LivingEntity living && living.isAlive()) {
         return living;
      }

      return null;
   }

   private static void drawPanel(Renderer2D r2, float x, float y, float alpha) {
      int shadow = Renderer2D.ColorUtil.rgba(0, 0, 0, 90);
      int bg = Renderer2D.ColorUtil.rgba(20, 20, 14, 235);
      int outline = Renderer2D.ColorUtil.rgba(45, 45, 35, 180);

      r2.pushAlpha(alpha);
      r2.shadow(x, y, RECT_W, RECT_H, PANEL_RADIUS, 14.0F, 1.5F, shadow);
      r2.rect(x, y, RECT_W, RECT_H, PANEL_RADIUS, bg);
      r2.rectOutline(x, y, RECT_W, RECT_H, PANEL_RADIUS, outline, 1.0F);
      r2.popAlpha();
   }

   private static void drawHead(Renderer2D r2, DrawContext drawContext, LivingEntity target,
      float panelX, float panelY, float scale, float alpha) {
   float headX = panelX + HEAD_PAD_X;
   float headY = panelY + HEAD_PAD_Y;
   int headBg = Renderer2D.ColorUtil.rgba(35, 35, 28, 255);
   int white = Renderer2D.ColorUtil.replAlpha(-1, Math.round(alpha * 255.0F));

   r2.pushAlpha(alpha);
   r2.rect(headX, headY, HEAD_SIZE, HEAD_SIZE, 0.0F, headBg);
   r2.popAlpha();

   if (target instanceof PlayerEntity player) {
      SkinTextures skinTextures = null;
      if (mc.getNetworkHandler() != null) {
         var entry = mc.getNetworkHandler().getPlayerListEntry(player.getUuid());
         if (entry != null) {
            skinTextures = entry.getSkinTextures();
         }
      }
      if (skinTextures == null) {
         skinTextures = DefaultSkinHelper.getSkinTextures(player.getUuid());
      }

      if (drawContext != null && skinTextures != null) {
         // r2 масштабирует свои rect/text вызовы сам (через DraggableManager.pushScale),
         // но DrawContext.getMatrices() — отдельный стек, поэтому масштаб от Ctrl+колесо
         // нужно применить вручную, вокруг того же якоря (panelX, panelY).
         float screenHeadX = panelX + HEAD_PAD_X * scale;
         float screenHeadY = panelY + HEAD_PAD_Y * scale;
         float screenHeadSize = HEAD_SIZE * scale;

         float gs = (float) mc.getWindow().getScaleFactor();
         if (gs <= 0.0F) {
            gs = 1.0F;
         }
         // Небольшой оверскан (тоже масштабируем), чтобы не было шва по краям.
         float over = screenHeadSize + scale;
         float sc = (over / gs) / 80.0F;

         drawContext.getMatrices().pushMatrix();
         drawContext.getMatrices().translate((screenHeadX - 0.5F * scale) / gs, (screenHeadY - 0.5F * scale) / gs);
         drawContext.getMatrices().scale(sc, sc);
         PlayerSkinDrawer.draw(drawContext, skinTextures, 0, 0, 80, white);
         drawContext.getMatrices().popMatrix();
      }
   } else {
      String q = "?";
      float qw = r2.measureText(FontRegistry.INTER_SEMIBOLD, q, 16.0F).width;
      r2.pushAlpha(alpha);
      r2.text(
            FontRegistry.INTER_SEMIBOLD,
            headX + (HEAD_SIZE - qw) / 2.0F,
            headY + (HEAD_SIZE + 16.0F) / 2.0F - 3.0F,
            16.0F,
            q,
            -1
      );
      r2.popAlpha();
   }
}

   private static void drawName(Renderer2D r2, LivingEntity target, float x, float y, float alpha) {
      String name = target.getName().getString();

      r2.pushAlpha(alpha);
      r2.pushClipRect(
            (int)Math.floor(x + NAME_X),
            (int)Math.floor(y),
            (int)Math.ceil(RECT_W - NAME_X - 6.0F),
            (int)Math.ceil(18.0F)
      );
      r2.text(
            FontRegistry.INTER_SEMIBOLD,
            x + NAME_X,
            y + NAME_Y + 10.0F,
            NAME_SIZE,
            name,
            -1
      );
      r2.popClipRect();
      r2.popAlpha();
   }

   private static void drawHealth(Renderer2D r2, LivingEntity target, float x, float y, float alpha) {
      float health = Math.max(0.0F, target.getHealth());
      float maxHealth = Math.max(1.0F, target.getMaxHealth());
      float absorption = Math.max(0.0F, target.getAbsorptionAmount());

      float targetHealthWidth = Math.min(BAR_W, BAR_W * (health / maxHealth));
      float targetAbsWidth = Math.min(BAR_W, BAR_W * (absorption / maxHealth));

      if (animatedHealthWidth == 0.0F && animatedBackWidth == 0.0F) {
         animatedHealthWidth = targetHealthWidth;
         animatedBackWidth = targetHealthWidth;
         animatedAbsorptionWidth = targetAbsWidth;
      }

      animatedBackWidth = AnimationMath.animation(animatedBackWidth, targetHealthWidth, 0.12F);
      animatedHealthWidth = AnimationMath.animation(animatedHealthWidth, targetHealthWidth, 0.30F);
      animatedAbsorptionWidth = AnimationMath.animation(animatedAbsorptionWidth, targetAbsWidth, 0.25F);

      float barX = x + BAR_X;
      float barY = y + BAR_Y;

      int mainColor = Renderer2D.ColorUtil.rgba(62, 103, 255, 255);
      int backColor = Renderer2D.ColorUtil.rgba(16, 21, 45, 255);
      int lagColor = Renderer2D.ColorUtil.rgba(88, 118, 255, 140);
      int absColor = Renderer2D.ColorUtil.rgba(255, 210, 0, 255);

      r2.pushAlpha(alpha);

      r2.rect(barX, barY, BAR_W, BAR_H, BAR_RADIUS, backColor);

      if (animatedBackWidth > animatedHealthWidth) {
         r2.rect(barX, barY, animatedBackWidth, BAR_H, BAR_RADIUS, lagColor);
      }

      if (animatedHealthWidth > 0.5F) {
         r2.rect(barX, barY, animatedHealthWidth, BAR_H, BAR_RADIUS, mainColor);
      }

      if (animatedAbsorptionWidth > 0.5F) {
         r2.rect(barX, barY, animatedAbsorptionWidth, BAR_H, BAR_RADIUS, absColor);
      }

      float markerX = clamp(barX + animatedHealthWidth, barX + 3.0F, barX + BAR_W - 3.0F);

      String hpText = String.valueOf(Math.round(health));
      float hpW = r2.measureText(FontRegistry.INTER_MEDIUM, hpText, HP_SIZE).width;
      r2.text(
            FontRegistry.INTER_MEDIUM,
            markerX - hpW / 2.0F,
            barY - 8.0F,
            HP_SIZE,
            hpText,
            -1
      );

      float markW = r2.measureText(FontRegistry.ICONS1, "f", MARK_SIZE).width;
      r2.text(
            FontRegistry.ICONS1,
            markerX - markW / 2.0F,
            barY - 1.5F,
            MARK_SIZE,
            "f",
            mainColor
      );

      r2.popAlpha();
   }

   private static float clamp(float value, float min, float max) {
      if (value < min) {
         return min;
      }
      return Math.min(value, max);
   }

   public static void renderPendingItems(DrawContext drawContext) {
      // Оставлено пустым, чтобы не ломать вызов из InGameHudMixin
   }
}