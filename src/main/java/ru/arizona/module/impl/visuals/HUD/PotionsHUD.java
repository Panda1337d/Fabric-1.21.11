package ru.arizona.module.impl.visuals.HUD;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.texture.MissingSprite;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.util.Identifier;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.entry.RegistryEntry;
import ru.arizona.module.impl.visuals.Hud;
import ru.arizona.ui.draggable.DraggableManager;
import ru.arizona.util.render.core.Renderer2D;
import ru.arizona.util.render.math.ScaledResolution;
import ru.arizona.util.render.math.animation.AnimationMath;
import ru.arizona.util.render.math.animation.anim.util.Animation2;
import ru.arizona.util.render.math.animation.anim.util.Easings;
import ru.arizona.util.render.text.FontRegistry;

@Environment(EnvType.CLIENT)
public class PotionsHUD {
   public static MinecraftClient mc = MinecraftClient.getInstance();
   private static final int HARMFUL_EFFECT_COLOR = 0xFFFF5353;  // was new Color(16734547).getRGB()
   private static final Map<RegistryEntry<StatusEffect>, Integer> maxDurations = new HashMap<>();
   private static final Map<RegistryEntry<StatusEffect>, Float> animatedWidths = new HashMap<>();
   private static final Map<RegistryEntry<StatusEffect>, Float> animatedLineX = new HashMap<>();
   private static final Map<RegistryEntry<StatusEffect>, Float> animatedY = new HashMap<>();
   private static final Map<RegistryEntry<StatusEffect>, Animation2> animatedAlphas = new HashMap<>();
   private static final Map<RegistryEntry<StatusEffect>, StatusEffectInstance> cachedEffects = new HashMap<>();

   public static void potions(Renderer2D r2, DrawContext drawContext) {
      new ScaledResolution(mc);
      if (mc.player != null) {
         Set<RegistryEntry<StatusEffect>> activeEffects = mc.player
               .getStatusEffects()
               .stream()
               .<RegistryEntry<StatusEffect>>map(StatusEffectInstance::getEffectType)
               .collect(Collectors.toSet());

         for (StatusEffectInstance effect : mc.player.getStatusEffects()) {
            cachedEffects.put(effect.getEffectType(), effect);
            RegistryEntry<StatusEffect> effectType = effect.getEffectType();
            if (!animatedAlphas.containsKey(effectType)) {
               Animation2 newAnim = new Animation2();
               newAnim.set(0.0);
               animatedAlphas.put(effectType, newAnim);
            }
         }

         animatedAlphas.forEach((effectType, anim) -> {
            double targetValue = activeEffects.contains(effectType) ? 1.0 : 0.0;
            anim.run(targetValue, 0.6, Easings.QUART_OUT, true);
            anim.update();
         });
         Set<RegistryEntry<StatusEffect>> effectsToRender = new HashSet<>(activeEffects);
         animatedAlphas.forEach((effectType, anim) -> {
            if (anim.get() > 0.01F) {
               effectsToRender.add(effectType);
            }
         });
         float offset = 0.0F;
         List<RegistryEntry<StatusEffect>> sortedEffects = new ArrayList<>(effectsToRender);
         sortedEffects.sort((a, b) -> {
            boolean aActive = activeEffects.contains(a);
            boolean bActive = activeEffects.contains(b);
            if (aActive != bActive) {
               return aActive ? -1 : 1;
            } else {
               return 0;
            }
         });
         int effectIndex = 0;

         // Pre-compute total bounding box for draggability
         float maxRectWidth = 0.0F;
         float totalHeight = 0.0F;
         for (RegistryEntry<StatusEffect> effectType : sortedEffects) {
            StatusEffectInstance effectInst = cachedEffects.get(effectType);
            if (effectInst == null) continue;
            Animation2 alphaAnim = animatedAlphas.get(effectType);
            if (alphaAnim == null) continue;
            float currentAlpha = alphaAnim.get();
            String effectText = effectInst.getTranslationKey().replace("effect.minecraft.", "");
            String text = effectText.substring(0, 1).toUpperCase()
                  + effectText.substring(1).replace("_", " ")
                  + " "
                  + String.valueOf(effectInst.getAmplifier() + 1).replace("1", "");
            float textWidth = r2.measureText(FontRegistry.INTER_MEDIUM, text, 28.0F).width;
            float rectW = 100.0F + textWidth;
            if (rectW > maxRectWidth) maxRectWidth = rectW;
            totalHeight += 45.0F * currentAlpha;
         }
         float boundingWidth = Math.max(maxRectWidth, 120.0F);
         float boundingHeight = Math.max(totalHeight, 40.64F);

         float preferredX = 20.0F;
         float preferredY = 474.0F;
         DraggableManager.DragSession session = DraggableManager.getInstance()
               .beginDrag("potionsHUD", preferredX, preferredY, boundingWidth, boundingHeight);
         float x = session.positionX();
         float y = session.positionY();

         float guiScale = (float)mc.getWindow().getScaleFactor();
         if (guiScale <= 0.0F) {
            guiScale = 1.0F;
         }
         float hudScale = session.scale();

         drawContext.getMatrices().pushMatrix();
         drawContext.getMatrices().translate(x / guiScale, y / guiScale);
         drawContext.getMatrices().scale(hudScale, hudScale);
         drawContext.getMatrices().translate(-x / guiScale, -y / guiScale);
 
         try {
            for (RegistryEntry<StatusEffect> effectType : sortedEffects) {
               StatusEffectInstance effect = cachedEffects.get(effectType);
               if (effect != null) {
                  int currentDuration = activeEffects.contains(effectType) ? effect.getDuration() : 0;
                  Animation2 alphaAnim = animatedAlphas.get(effectType);
                  if (alphaAnim != null) {
                     float currentAlpha = alphaAnim.get();
                     String effectText = effect.getTranslationKey().replace("effect.minecraft.", "");
                     String text = effectText.substring(0, 1).toUpperCase()
                           + effectText.substring(1).replace("_", " ")
                           + " "
                           + String.valueOf(effect.getAmplifier() + 1).replace("1", "");
                     float textWidth = r2.measureText(FontRegistry.INTER_MEDIUM, text, 28.0F).width;
                     String timeTextForWidth = formatDuration(currentDuration);
                     float timeWidthForBox = r2.measureText(FontRegistry.INTER_MEDIUM, timeTextForWidth, 22.0F).width;
                     float timeBoxWidthForBox = timeWidthForBox + 8.0F;
                     float mainRectWidth = 75.0F + textWidth + timeBoxWidthForBox;

                     boolean isRightSide = x > mc.getWindow().getScaledWidth() / 2.0F;
                     float baseX = isRightSide ? (x + boundingWidth - mainRectWidth) : x;
                     float x3 = isRightSide ? (80.0F - 80.0F * currentAlpha) : (-80.0F + 80.0F * currentAlpha);
                     float drawX = baseX + x3;

                     float targetY = y + offset;
                     float currentAnimatedY = animatedY.getOrDefault(effectType, targetY);
                     currentAnimatedY = AnimationMath.animation(currentAnimatedY, targetY, 0.1F);
                     animatedY.put(effectType, currentAnimatedY);
                     if (currentAlpha <= 0.01F) {
                        offset += 45.0F * currentAlpha;
                        effectIndex++;
                     } else {
                        r2.pushAlpha(currentAlpha);
                        if (!maxDurations.containsKey(effectType) || currentDuration > maxDurations.get(effectType)) {
                           maxDurations.put(effectType, currentDuration);
                        }

                        String timeText = formatDuration(effect.getDuration());
                        float timeWidth = r2.measureText(FontRegistry.INTER_MEDIUM, timeText, 22.0F).width;
                        float timeBoxWidth = timeWidth + 8.0F;
                        float timeBoxHeight = 16.03F;
                        Hud.drawClientRectLight(r2, drawX, currentAnimatedY, mainRectWidth, 40.64F, 13.0F, 1.0F, 1.0F);
                        int maxDuration = maxDurations.get(effectType);
                        float progress = maxDuration > 0 ? (float) currentDuration / maxDuration : 0.0F;
                        float targetWidth = mainRectWidth * progress;
                        float currentAnimatedWidth = animatedWidths.getOrDefault(effectType, targetWidth);
                        currentAnimatedWidth = AnimationMath.animation(currentAnimatedWidth, targetWidth, 0.1F);
                        animatedWidths.put(effectType, currentAnimatedWidth);
                        int color = Renderer2D.ColorUtil.replAlpha(Renderer2D.ColorUtil.getMainColor(1, 1), 0);
                        int color2 = Renderer2D.ColorUtil.replAlpha(Renderer2D.ColorUtil.getMainColor(1, 1), 28);
                        if (currentAnimatedWidth > 2.0F) {
                           float gradientWidth = currentAnimatedWidth - 2.0F;
                           float targetLineX = isRightSide ? (drawX + mainRectWidth - gradientWidth) : (drawX + gradientWidth);
                           float currentLineX = animatedLineX.getOrDefault(effectType, targetLineX);
                           currentLineX = AnimationMath.animation(currentLineX, targetLineX, 0.1F);
                           animatedLineX.put(effectType, currentLineX);

                           r2.pushRoundedClipRect(drawX, currentAnimatedY, mainRectWidth, 40.64F,
                                 13.0F, 13.0F, 13.0F, 13.0F);
                           if (isRightSide) {
                               float rw = (drawX + mainRectWidth) - currentLineX;
                               r2.horizontalGradient(currentLineX, currentAnimatedY, rw, 40.64F,
                                     0.0F, 3.0F, 3.0F, 0.0F, color2, color);
                               r2.rect(currentLineX - 2.0F, currentAnimatedY, 2.0F, 40.64F,
                                     Renderer2D.ColorUtil.getMainColor(1, 1));
                           } else {
                               r2.horizontalGradient(drawX, currentAnimatedY, gradientWidth, 40.64F,
                                     3.0F, 0.0F, 0.0F, 3.0F, color, color2);
                               r2.rect(currentLineX, currentAnimatedY, 2.0F, 40.64F,
                                     Renderer2D.ColorUtil.getMainColor(1, 1));
                           }
                           r2.popClipRect();
                        }

                        Identifier effectTexture = getEffectTexture(effect.getEffectType());
                        float iconSize = 18.0F;
                        float iconX = isRightSide ? (drawX + mainRectWidth - 10.0F - iconSize) : (drawX + 10.0F);
                        float localTexX = iconX / guiScale;
                        float localTexY = (currentAnimatedY + (40.64F - iconSize) / 2.0F) / guiScale;
                        drawContext.drawGuiTexture(RenderPipelines.GUI_TEXTURED, effectTexture,
                              (int) localTexX, (int) localTexY, (int) (iconSize / guiScale), (int) (iconSize / guiScale));

                        float sepX = isRightSide ? (drawX + mainRectWidth - 39.5F) : (drawX + 37.5F);
                        r2.rect(sepX, currentAnimatedY + 15.0F, 2.0F, 11.0F, 4.0F,
                              Renderer2D.ColorUtil.replAlpha(Renderer2D.ColorUtil.getMainColor(1, 1), 51));
                        
                        boolean isBeneficial = effect.getEffectType().value().isBeneficial();
                        int textColor = isBeneficial ? Renderer2D.ColorUtil.getTextColor(1, 1)
                              : HARMFUL_EFFECT_COLOR;
                              
                        float textX = isRightSide ? (drawX + mainRectWidth - 47.0F - textWidth) : (drawX + 47.0F);
                        r2.text(FontRegistry.INTER_MEDIUM, textX, currentAnimatedY + 25.5F, 28.0F, text, textColor);
                        
                        float timeBoxX = isRightSide ? (drawX + mainRectWidth - 55.0F - textWidth - timeBoxWidth) : (drawX + 55.0F + textWidth);
                        float timeBoxY = currentAnimatedY + 13.0F;
                        r2.rectOutline(timeBoxX, timeBoxY, timeBoxWidth, timeBoxHeight, 3.0F,
                              Renderer2D.ColorUtil.replAlpha(Renderer2D.ColorUtil.getMainColor(1, 1), 25), 1.0F);
                        r2.rect(timeBoxX, timeBoxY, timeBoxWidth, timeBoxHeight, 3.0F,
                              Renderer2D.ColorUtil.replAlpha(Renderer2D.ColorUtil.getMainColor(1, 1), 25));
                        float timeTextX = timeBoxX + (timeBoxWidth - timeWidth) / 2.0F;
                        r2.text(FontRegistry.INTER_MEDIUM, timeTextX, currentAnimatedY + 25.5F, 22.0F, timeText,
                              Renderer2D.ColorUtil.getMainColor(1, 1));
                        r2.popAlpha();
                        offset += 45.0F * currentAlpha;
                        effectIndex++;
                     }
                  }
               }
            }
         } finally {
            drawContext.getMatrices().popMatrix();
         }

         maxDurations.keySet()
               .removeIf(key -> mc.player.getStatusEffects().stream().noneMatch(e -> e.getEffectType().equals(key)));
         animatedWidths.keySet()
               .removeIf(key -> mc.player.getStatusEffects().stream().noneMatch(e -> e.getEffectType().equals(key)));
         animatedLineX.keySet()
               .removeIf(key -> mc.player.getStatusEffects().stream().noneMatch(e -> e.getEffectType().equals(key)));
         animatedY.keySet()
               .removeIf(key -> mc.player.getStatusEffects().stream().noneMatch(e -> e.getEffectType().equals(key)));
         cachedEffects.keySet().removeIf(key -> !activeEffects.contains(key)
               && (animatedAlphas.get(key) == null || animatedAlphas.get(key).get() <= 0.01F));
         animatedAlphas.keySet().removeIf(key -> {
            Animation2 anim = animatedAlphas.get(key);
            return anim == null || anim.get() <= 0.01F && !activeEffects.contains(key);
         });

         DraggableManager.getInstance().endDrag(session);
      }
   }

   private static String formatDuration(int ticks) {
      int seconds = ticks / 20;
      int minutes = seconds / 60;
      int remainingSeconds = seconds % 60;
      return String.format("%02d:%02d", minutes, remainingSeconds);
   }

   private static Identifier getEffectTexture(RegistryEntry<StatusEffect> effect) {
      return effect.getKey().<Identifier>map(RegistryKey::getValue).map(id -> id.withPrefixedPath("mob_effect/"))
            .orElseGet(MissingSprite::getMissingSpriteId);
   }
}
