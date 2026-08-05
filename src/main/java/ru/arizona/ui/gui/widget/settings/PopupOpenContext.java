package ru.arizona.ui.gui.widget.settings;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import ru.arizona.module.api.Module;
import ru.arizona.module.api.setting.Setting;

@FunctionalInterface
@Environment(EnvType.CLIENT)
public interface PopupOpenContext {
   void openForSetting(Module module, Setting setting, double mouseX, double mouseY, Object value);
}
