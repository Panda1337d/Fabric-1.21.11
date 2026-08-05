package ru.arizona.ui.gui.widget.bind.editor;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import ru.arizona.ui.gui.widget.bind.BindPopupRenderer;
import ru.arizona.util.render.core.Renderer2D;

@Environment(EnvType.CLIENT)
public interface BindPopupSettingEditor {
   void layout(BindPopupRenderer.Rect bounds);

   float getHeight();

   void updateState();

   void updateHover(double mouseX, double mouseY);

   boolean handleMouseClick(double mouseX, double mouseY, int button);

   boolean handleMouseScroll(double mouseX, double mouseY, double horizontalAmount, double verticalAmount);

   void render(Renderer2D renderer, float mouseX, float mouseY);

   void renderOverlay(Renderer2D renderer, float mouseX, float mouseY);

   boolean isBlocking();
}
