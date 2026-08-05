package ru.arizona.module.impl.combat;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import ru.arizona.module.api.Category;
import ru.arizona.module.api.IModule;
import ru.arizona.module.api.Module;

@IModule(
   name = "Без Урона Друзьям",
   description = "Не даёт нанести урон по друзьям",
   category = Category.Combat,
   bind = -1
)
@Environment(EnvType.CLIENT)
public class NoFriendDamage extends Module {
}
