package ru.arizona.module.impl.combat;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import ru.arizona.module.api.Category;
import ru.arizona.module.api.IModule;
import ru.arizona.module.api.Module;

@IModule(
   name = "Помощник Лука",
   description = "Жёсткий авто свин",
   category = Category.Combat,
   bind = -1
)
@Environment(EnvType.CLIENT)
public class BowHelper extends Module {
}
