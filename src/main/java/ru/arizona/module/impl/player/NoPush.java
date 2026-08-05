package ru.arizona.module.impl.player;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import ru.arizona.module.api.Category;
import ru.arizona.module.api.IModule;
import ru.arizona.module.api.Module;
import ru.arizona.module.api.setting.Setting;
import ru.arizona.module.api.setting.impl.BooleanSetting;

@IModule(
   name = "Отключение отталкивания",
   description = "Убирает отталкивания от игроков, мобов и блоков",
   category = Category.Player,
   bind = -1
)
@Environment(EnvType.CLIENT)
public class NoPush extends Module {
   public BooleanSetting players = new BooleanSetting("Players", true);
   public BooleanSetting mobs = new BooleanSetting("Mobs", true);
   public BooleanSetting blocks = new BooleanSetting("Blocks", true);

   public NoPush() {
      this.addSettings(new Setting[]{this.players, this.mobs, this.blocks});
   }
}
