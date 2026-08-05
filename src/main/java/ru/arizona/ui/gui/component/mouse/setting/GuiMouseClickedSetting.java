package ru.arizona.ui.gui.component.mouse.setting;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import ru.arizona.Arizona;
import ru.arizona.module.api.setting.Setting;
import ru.arizona.module.api.setting.impl.BindSettings;
import ru.arizona.module.api.setting.impl.BooleanSetting;
import ru.arizona.module.api.setting.impl.HueSetting;
import ru.arizona.module.api.setting.impl.ModeSetting;
import ru.arizona.module.api.setting.impl.MultiBooleanSetting;
import ru.arizona.module.api.setting.impl.SliderSetting;
import ru.arizona.module.api.setting.impl.StringSetting;
import ru.arizona.ui.gui.GuiScreen;
import ru.arizona.ui.gui.component.mouse.module.GuiMouseClickedModule;
import ru.arizona.ui.gui.component.render.GuiRenderMain;
import ru.arizona.util.render.core.Renderer2D;
import ru.arizona.util.render.math.animation.Direction;
import ru.arizona.util.render.text.FontRegistry;
import ru.arizona.util.render.utils.KeyUtil;

@Environment(EnvType.CLIENT)
public class GuiMouseClickedSetting extends GuiScreen {
   public static boolean handleSettingClick(Renderer2D renderer2D, Setting setting, float x, float y, float width, int mouseX, int mouseY, int button) {
      if (setting instanceof BooleanSetting boolSetting) {
         float rowHeight = 13.0F;
         float checkBoxSize = 8.0F;
         float checkBoxX = x + width - checkBoxSize - 3.0F;
         float checkBoxY = y + (rowHeight - checkBoxSize) / 2.0F;
         if (button == 0 && GuiRenderMain.isHovered(mouseX, mouseY, checkBoxX, checkBoxY, checkBoxSize, checkBoxSize)) {
            boolSetting.set(!boolSetting.get());
            if (Arizona.get.configManager != null) {
               Arizona.get.configManager.autoSave();
            }

            return true;
         }
      }

      if (setting instanceof BindSettings bindSetting) {
         float rowHeight = 13.0F;
         float bindHeight = 10.075F;
         String keyText = bindSetting.active ? "..." : KeyUtil.getKey(bindSetting.key);
         float keyTextWidth = renderer2D.measureText(FontRegistry.INTER_MEDIUM, keyText, 12.0F).width;
         float minButtonWidth = 16.055F;
         float buttonWidth = Math.max(minButtonWidth, keyTextWidth + 8.0F);
         float bindButtonX = x + width - buttonWidth - 2.0F;
         if (bindButtonX < x) {
            bindButtonX = x;
            buttonWidth = width - 2.0F;
         }

         float backgroundX = bindButtonX - 6.0F;
         float backgroundWidth = buttonWidth + 2.0F;
         if (backgroundX < x) {
            backgroundWidth = backgroundX + backgroundWidth - x;
            backgroundX = x;
         }

         float bindY = y + (rowHeight - bindHeight) / 2.0F;
         if (GuiRenderMain.isHovered(mouseX, mouseY, backgroundX, bindY, backgroundWidth, bindHeight)) {
            if (button == 0) {
               if (GuiScreen.activeBindSetting != bindSetting) {
                  if (GuiScreen.activeBindSetting != null) {
                     GuiScreen.activeBindSetting.active = false;
                  }

                  GuiScreen.activeBindSetting = bindSetting;
                  bindSetting.active = true;
               }

               return true;
            }

            if (GuiScreen.activeBindSetting == bindSetting && button >= 0 && button <= 2) {
               int mouseKey = -100 - button;
               bindSetting.key = mouseKey;
               bindSetting.active = false;
               GuiScreen.activeBindSetting = null;
               if (Arizona.get.configManager != null) {
                  Arizona.get.configManager.autoSave();
               }

               return true;
            }
         }
      }

      if (setting instanceof HueSetting hueSetting) {
         float colorWidth = 40.0F;
         float colorX = x + width - colorWidth - 2.0F;
         float buttonX = colorX - 10.0F;
         float buttonWidth = 46.48F;
         float buttonHeight = 10.075F;
         if (button == 0 && GuiRenderMain.isHovered(mouseX, mouseY, buttonX, y, buttonWidth, buttonHeight)) {
            if (GuiScreen.activeColorPicker == hueSetting) {
               GuiScreen.animation15.setDirection(Direction.BACKWARDS);
               GuiScreen.activeColorPicker = null;
               GuiScreen.colorPickerX = 0.0F;
               GuiScreen.colorPickerY = 0.0F;
            } else {
               GuiScreen.activeColorPicker = hueSetting;
               GuiScreen.animation15.setDirection(Direction.FORWARDS);
               float[] pickerPos = GuiMouseClickedModule.findColorPickerPosition(renderer2D, hueSetting);
               if (pickerPos != null) {
                  GuiScreen.colorPickerX = pickerPos[0];
                  GuiScreen.colorPickerY = pickerPos[1];
               }
            }

            return true;
         }

         if (GuiScreen.activeColorPicker == hueSetting) {
            float pickerX = GuiScreen.colorPickerX;
            float pickerY = GuiScreen.colorPickerY;
            if (pickerX != 0.0F || pickerY != 0.0F) {
               float paletteWidth = 63.92F;
               float paletteHeight = 47.02F;
               float paletteX = pickerX + 5.0F;
               float paletteY = pickerY + 5.0F;
               if (GuiRenderMain.isHovered(mouseX, mouseY, paletteX, paletteY, paletteWidth, paletteHeight)) {
                  GuiScreen.pickingSaturationBrightness = true;
                  float xPos = Math.max(0.0F, Math.min(mouseX - paletteX, paletteWidth));
                  float yPos = Math.max(0.0F, Math.min(mouseY - paletteY, paletteHeight));
                  hueSetting.saturation = xPos / paletteWidth;
                  hueSetting.brightness = 1.0F - yPos / paletteHeight;
                  if (Arizona.get.configManager != null) {
                     Arizona.get.configManager.autoSave();
                  }

                  return true;
               }

               float hueSliderWidth = 64.0F;
               float hueSliderHeight = 2.59F;
               float hueSliderX = pickerX + 5.0F;
               float hueSliderY = paletteY + paletteHeight + 5.0F;
               if (GuiRenderMain.isHovered(mouseX, mouseY, hueSliderX, hueSliderY, hueSliderWidth, hueSliderHeight)) {
                  GuiScreen.pickingHue = true;
                  float huePos = Math.max(0.0F, Math.min(mouseX - hueSliderX, hueSliderWidth));
                  hueSetting.current = huePos / hueSliderWidth * 106.0F;
                  if (Arizona.get.configManager != null) {
                     Arizona.get.configManager.autoSave();
                  }

                  return true;
               }
            }
         }
      }

      if (setting instanceof SliderSetting sliderSetting) {
         float sliderHeight = 4.0F;
         float sliderY = y + 10.0F;
         float sliderWidth = width - 2.5F;
         float sliderActualY = sliderY + 2.0F;
         if (button == 0 && GuiRenderMain.isHovered(mouseX, mouseY, x, sliderActualY, sliderWidth, sliderHeight)) {
            GuiScreen.activeSliderSetting = sliderSetting;
            GuiScreen.sliderX = x;
            GuiScreen.sliderY = sliderActualY;
            GuiScreen.sliderWidth = sliderWidth;
            float progress = (mouseX - x) / sliderWidth;
            progress = Math.max(0.0F, Math.min(1.0F, progress));
            sliderSetting.current = sliderSetting.minimum + (sliderSetting.maximum - sliderSetting.minimum) * progress;
            if (Arizona.get.configManager != null) {
               Arizona.get.configManager.autoSave();
            }

            return true;
         }
      }

      if (setting instanceof ModeSetting modeSetting) {
         float modeSpacing = 2.0F;
         float modeHeight = 10.075F;
         float padding = 3.0F;
         float verticalSpacing = -2.0F;
         float calcX = padding;
         float calcY = 0.0F;

         for (String mode : modeSetting.modes) {
            float modeWidth = renderer2D.measureText(FontRegistry.INTER_MEDIUM, ru.arizona.util.Lang.tr(mode), 12.0F).width + padding * 2.0F;
            if (calcX + modeWidth > width - 3.0F && calcX > padding) {
               calcX = padding;
               calcY += modeHeight + verticalSpacing;
            }

            calcX += modeWidth + modeSpacing;
         }

         float modeContainerY = y + 10.0F;
         float modeContainerHeight = calcY + modeHeight;
         if (button == 0 && GuiRenderMain.isHovered(mouseX, mouseY, x, modeContainerY, width, modeContainerHeight)) {
            float currentX = padding;
            float currentY = 1.5F;

            for (String mode : modeSetting.modes) {
               float modeWidth = renderer2D.measureText(FontRegistry.INTER_MEDIUM, ru.arizona.util.Lang.tr(mode), 12.0F).width + padding * 2.0F;
               if (currentX + modeWidth > width - 3.0F && currentX > padding) {
                  currentX = padding;
                  currentY += modeHeight + verticalSpacing;
               }

               if (GuiRenderMain.isHovered(mouseX, mouseY, x + currentX, modeContainerY + currentY, modeWidth, modeHeight)) {
                  modeSetting.currentMode = mode;
                  modeSetting.index = modeSetting.modes.indexOf(mode);
                  if (Arizona.get.configManager != null) {
                     Arizona.get.configManager.autoSave();
                  }

                  return true;
               }

               currentX += modeWidth + modeSpacing;
            }
         }
      }

      if (setting instanceof StringSetting stringSetting) {
         float textFieldHeight = 10.075F;
         float textFieldWidth = 63.56F;
         float textFieldX = x + 42.0F;
         if (button == 0 && GuiRenderMain.isHovered(mouseX, mouseY, textFieldX, y, textFieldWidth, textFieldHeight)) {
            if (GuiScreen.activeStringSetting != stringSetting) {
               if (GuiScreen.activeStringSetting != null) {
                  GuiScreen.activeStringSetting.active = false;
               }

               GuiScreen.activeStringSetting = stringSetting;
               stringSetting.active = true;
            }

            return true;
         }

         if (button == 0 && GuiScreen.activeStringSetting == stringSetting) {
            GuiScreen.activeStringSetting.active = false;
            GuiScreen.activeStringSetting = null;
            if (Arizona.get.configManager != null) {
               Arizona.get.configManager.autoSave();
            }
         }
      }

      if (setting instanceof MultiBooleanSetting multiBooleanSetting) {
         float startY = y + 10.0F;
         float currentX = x;
         float currentY = startY;
         float spacing = 3.0F;
         float boolHeight = 10.0F;
         float padding = 4.0F;

         for (BooleanSetting boolSetting : multiBooleanSetting.settings) {
            float nameWidth = renderer2D.measureText(FontRegistry.INTER_MEDIUM, ru.arizona.util.Lang.tr(boolSetting.name), 12.0F).width;
            float boolWidth = nameWidth + padding * 2.0F;
            if (currentX + boolWidth > x + width - 3.0F) {
               currentX = x;
               currentY += boolHeight + spacing;
            }

            if (button == 0 && GuiRenderMain.isHovered(mouseX, mouseY, currentX, currentY, boolWidth, boolHeight)) {
               boolSetting.set(!boolSetting.get());
               if (Arizona.get.configManager != null) {
                  Arizona.get.configManager.autoSave();
               }

               return true;
            }

            currentX += boolWidth + spacing;
         }
      }

      return false;
   }
}
