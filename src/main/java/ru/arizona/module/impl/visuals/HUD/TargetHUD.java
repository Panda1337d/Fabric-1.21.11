package ru.arizona.module.impl.visuals.HUD;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.PlayerSkinDrawer;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.CreeperEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.SkinTextures;
import net.minecraft.item.ItemStack;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ChatScreen;
import ru.arizona.module.impl.combat.LegitAura;
import ru.arizona.module.impl.visuals.Hud;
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
   private static final int HP_TEXT_COLOR = 0xFFC8C8C8;
   private static final int ABSORPTION_COLOR = 0xFFFFF700;
   private static float animatedHealthWidth = 0.0F;
   private static float animatedAbsorptionWidth = 0.0F;
   private static float animatedEntityHealthWidth = 0.0F;
   public static Animation openAnimation = new Animation();
   private static final List<TargetHUD.PendingItemRender> pendingItems = new ArrayList<>();

   public static void targetHUD(Renderer2D r2, DrawContext drawContext) {
      ScaledResolution sr = new ScaledResolution(mc);
      float baseWidth = 125.0F;
      float height = 48.0F;
      Entity currentTarget = LegitAura.getVisualTarget();
      boolean chatOpen = mc.currentScreen instanceof ChatScreen;
      boolean shouldShow = false;
      if (currentTarget != null) {
         shouldShow = true;
      } else if (chatOpen && mc.player != null) {
         currentTarget = mc.player;
         shouldShow = true;
      }

      openAnimation.update();
      openAnimation.run(shouldShow ? 1.0 : 0.0, 0.8F, Easings.ELASTIC_OUT);
      float alpha = openAnimation.get();
      if (alpha <= 0.001F) {
         animatedHealthWidth = 0.0F;
         animatedAbsorptionWidth = 0.0F;
         animatedEntityHealthWidth = 0.0F;
      } else {
         float nameWidth = 0.0F;
         if (currentTarget != null) {
            String name = currentTarget instanceof CreeperEntity ? "Грустный крипер"
                  : currentTarget.getName().getString();
            nameWidth = r2.measureText(FontRegistry.INTER_MEDIUM, name, 18.0F).width;
         }

         float width = Math.max(baseWidth, 48.0F + nameWidth + 8.0F);
         float preferredX = (sr.getWidth() - width) / 2.0F;
         float preferredY = (sr.getHeight() - height) / 2.0F;
         DraggableManager.DragSession session = DraggableManager.getInstance().beginDrag("targetHUD", preferredX,
               preferredY, width, height);
         float x = session.positionX();
         float y = session.positionY() + (20.0F - 20.0F * alpha);
         Hud.drawClientRect(r2, x, y, width, height, 12.0F, alpha, 0.0F);
         if (currentTarget instanceof PlayerEntity targetPlayer) {
            renderPlayer(r2, drawContext, targetPlayer, x, y, width, height, alpha, session.scale());
         } else if (currentTarget instanceof LivingEntity livingEntity) {
            renderLiving(r2, livingEntity, x, y, width, height, alpha);
         }

         DraggableManager.getInstance().endDrag(session);
      }
   }

   private static void renderPlayer(Renderer2D r2, DrawContext drawContext, PlayerEntity targetPlayer, float x, float y,
         float width, float height, float alpha, float hudScale) {
      SkinTextures skinTextures = null;
      if (mc.getNetworkHandler() != null) {
         var entry = mc.getNetworkHandler().getPlayerListEntry(targetPlayer.getUuid());
         if (entry != null) {
            skinTextures = entry.getSkinTextures();
         }
      }
      if (skinTextures == null) {
         skinTextures = net.minecraft.client.util.DefaultSkinHelper.getSkinTextures(targetPlayer.getUuid());
      }
      if (drawContext != null && skinTextures != null) {
         drawContext.getMatrices().pushMatrix();
         drawContext.getMatrices().translate((x + 4.0F) / 2.0F, (y + 4.0F) / 2.0F);
         drawContext.getMatrices().scale(0.5F, 0.5F);
         PlayerSkinDrawer.draw(drawContext, skinTextures, 0, 0, 80, Renderer2D.ColorUtil.replAlpha(-1, Math.round(alpha * 255.0F)));
         drawContext.getMatrices().popMatrix();
      }

      float maxHP = targetPlayer.getMaxHealth();
      float hp = targetPlayer.getHealth();
      float abs = targetPlayer.getAbsorptionAmount();
      float barWidth = width - 52.0F;
      animatedHealthWidth = AnimationMath.animation(animatedHealthWidth, Math.min(hp / maxHP * barWidth, barWidth),
            0.3F);
      animatedAbsorptionWidth = AnimationMath.animation(animatedAbsorptionWidth,
            Math.min(abs / maxHP * barWidth, barWidth), 0.3F);
      r2.pushAlpha(alpha);
      float nameClipX = x + 48.0F;
      float nameClipW = width - 52.0F;
      r2.pushClipRect((int) Math.floor(nameClipX), (int) Math.floor(y), (int) Math.ceil(nameClipW), (int) Math.ceil(height));
      r2.text(FontRegistry.INTER_MEDIUM, x + 48.0F, y + 19.0F, 22.0F, targetPlayer.getName().getString(), -1);
      r2.popClipRect();
      String hpString = String.format("%.1f", hp + abs);
      r2.text(FontRegistry.INTER_MEDIUM, x + 48.0F, y + 31.0F, 16.0F, "HP: " + hpString, HP_TEXT_COLOR);
      r2.rect(x + 48.0F, y + 36.0F, barWidth, 8.0F, 3.0F,
            Renderer2D.ColorUtil.replAlpha(Renderer2D.ColorUtil.getMainColor(1, 1), 40));
      if (animatedHealthWidth > 0.0F) {
         r2.rect(x + 48.0F, y + 36.0F, animatedHealthWidth, 8.0F, 3.0F, Renderer2D.ColorUtil.getMainColor(1, 1));
      }

      if (animatedAbsorptionWidth > 0.0F) {
         r2.rect(x + 48.0F, y + 36.0F, animatedAbsorptionWidth, 8.0F, 3.0F, ABSORPTION_COLOR);
      }

      r2.popAlpha();
      if (targetPlayer.getArmor() > 0) {
         float armorAnim = (1.0F - alpha) * 20.0F;
         float armorY = y - 18.0F - armorAnim;
         float startX = x + width - 20.0F;
         EquipmentSlot[] slots = new EquipmentSlot[] { EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
               EquipmentSlot.FEET };

         for (int i = 0; i < 4; i++) {
            float slotX = startX - i * 18.0F;
            float slotY = armorY;
            ItemStack stack = targetPlayer.getEquippedStack(slots[i]);
            if (!stack.isEmpty()) {
               float guiScale = mc.getWindow().getScaleFactor();
               float localItemX = slotX + 0.5F;
               float localItemY = slotY + 0.5F;
               float visualItemX = x + (localItemX - x) * hudScale;
               float visualItemY = y + (localItemY - y) * hudScale;
               float itemScale = 0.5F * hudScale;
               pendingItems.add(new TargetHUD.PendingItemRender(targetPlayer, stack,
                     visualItemX / guiScale, visualItemY / guiScale, i, itemScale));
            } else {
               r2.pushAlpha(alpha);
               r2.text(
                     FontRegistry.ICONS, slotX, slotY + 8.85F, 20.0F, "6",
                     Renderer2D.ColorUtil.replAlpha(Renderer2D.ColorUtil.getMainColor(1, 1), 100));
               r2.popAlpha();
            }
         }
      }
   }

   private static void renderLiving(Renderer2D r2, LivingEntity entity, float x, float y, float width, float height,
         float alpha) {
      r2.pushAlpha(alpha);
      r2.text(FontRegistry.ICONS, x + 5.0F, y + 38.0F, 40.0F, "6",
            Renderer2D.ColorUtil.replAlpha(Renderer2D.ColorUtil.getMainColor(1, 1), 100));
      String name = entity instanceof CreeperEntity ? "Грустный крипер" : entity.getName().getString();
      float nameClipX = x + 48.0F;
      float nameClipW = width - 52.0F;
      r2.pushClipRect((int) Math.floor(nameClipX), (int) Math.floor(y), (int) Math.ceil(nameClipW), (int) Math.ceil(height));
      r2.text(FontRegistry.INTER_MEDIUM, x + 48.0F, y + 17.0F, 18.0F, name, -1);
      r2.popClipRect();
      float barWidth = width - 52.0F;
      float targetWidth = Math.min(entity.getHealth() / entity.getMaxHealth() * barWidth, barWidth);
      animatedEntityHealthWidth = AnimationMath.animation(animatedEntityHealthWidth, targetWidth, 0.3F);
      r2.rect(x + 48.0F, y + 36.0F, barWidth, 8.0F, 3.0F,
            Renderer2D.ColorUtil.replAlpha(Renderer2D.ColorUtil.getMainColor(1, 1), 40));
      r2.rect(x + 48.0F, y + 36.0F, animatedEntityHealthWidth, 8.0F, 3.0F, Renderer2D.ColorUtil.getMainColor(1, 1));
      r2.popAlpha();
   }

   public static void renderPendingItems(DrawContext drawContext) {
      if (!pendingItems.isEmpty()) {
         for (TargetHUD.PendingItemRender item : pendingItems) {
            drawContext.getMatrices().pushMatrix();
            drawContext.getMatrices().translate(item.x, item.y);
            drawContext.getMatrices().scale(item.scale, item.scale);
            drawContext.drawItem(item.player, item.stack, -4, -4, item.seed);
            drawContext.getMatrices().popMatrix();
         }

         pendingItems.clear();
      }
   }

   @Environment(EnvType.CLIENT)
   private static class PendingItemRender {
      PlayerEntity player;
      ItemStack stack;
      float x;
      float y;
      int seed;
      float scale;

      PendingItemRender(PlayerEntity player, ItemStack stack, float x, float y, int seed, float scale) {
         this.player = player;
         this.stack = stack;
         this.x = x;
         this.y = y;
         this.seed = seed;
         this.scale = scale;
      }
   }
}
