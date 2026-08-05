package ru.arizona.module.api;

import java.util.ArrayList;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import ru.arizona.Arizona;
import ru.arizona.module.impl.combat.AutoSwap;
import ru.arizona.module.impl.combat.AutoTotem;
import ru.arizona.module.impl.combat.HitAura;
import ru.arizona.module.impl.combat.LegitAura;
import ru.arizona.module.impl.combat.NoFriendDamage;
import ru.arizona.module.impl.misc.ItemScroller;
import ru.arizona.module.impl.misc.FreeCam;
import ru.arizona.module.impl.misc.ServerHelper;
import ru.arizona.module.impl.misc.UseTracker;
import ru.arizona.module.impl.misc.AutoTpAccept;
import ru.arizona.module.impl.player.ElytraHelper;
import ru.arizona.module.impl.movement.InvMove;
import ru.arizona.module.impl.movement.NoSlow;
import ru.arizona.module.impl.movement.NoWeb;
import ru.arizona.module.impl.movement.Sprint;
import ru.arizona.module.impl.movement.ElytraBooster;
import ru.arizona.module.impl.player.MiddleClick;
import ru.arizona.module.impl.player.NoDelay;
import ru.arizona.module.impl.player.NoPush;
import ru.arizona.module.impl.player.SPJoiner;
import ru.arizona.module.impl.visuals.FuntimeCooldowns;
import ru.arizona.module.impl.player.AirStuck;
import ru.arizona.module.impl.visuals.Arrows;
import ru.arizona.module.impl.visuals.AspectRation;
import ru.arizona.module.impl.visuals.CustomWorld;
import ru.arizona.module.impl.visuals.ESP;
import ru.arizona.module.impl.visuals.Gamma;
import ru.arizona.module.impl.visuals.Hat;
import ru.arizona.module.impl.visuals.Hud;
import ru.arizona.module.impl.visuals.ItemESP;
import ru.arizona.module.impl.visuals.JumpCircle;
import ru.arizona.module.impl.visuals.NameTags;
import ru.arizona.module.impl.visuals.NoRender;
import ru.arizona.module.impl.visuals.GlowCubes;
import ru.arizona.module.impl.visuals.SwingAnimation;
import ru.arizona.module.impl.visuals.TargetESP;
import ru.arizona.module.impl.visuals.Trails;
import ru.arizona.module.impl.visuals.ProjectilePrediction;

@Environment(EnvType.CLIENT)
public class Manager {
   public ArrayList<Module> module = new ArrayList<>();

   public Manager() {
      this.module.add(new HitAura());
      this.module.add(new LegitAura());
      this.module.add(new AutoSwap());
      this.module.add(new AutoTotem());
      this.module.add(new NoFriendDamage());
      this.module.add(new AutoTpAccept());
      this.module.add(new ServerHelper());
      this.module.add(new Sprint());
      this.module.add(new NoWeb());
      this.module.add(new NoSlow());
      this.module.add(new InvMove());
      this.module.add(new ElytraBooster());
      this.module.add(new ESP());
      this.module.add(new JumpCircle());
      this.module.add(new Trails());
      this.module.add(new Hud());
      this.module.add(new Arrows());
      this.module.add(new ItemESP());
      this.module.add(new GlowCubes());
      this.module.add(new NoRender());
      this.module.add(new SwingAnimation());
      this.module.add(new Hat());
      this.module.add(new TargetESP());
      this.module.add(new CustomWorld());
      this.module.add(new Gamma());
      this.module.add(new FuntimeCooldowns());
      this.module.add(new AspectRation());
      this.module.add(new NameTags());
      this.module.add(new NoPush());
      this.module.add(new NoDelay());
      this.module.add(new SPJoiner());
      this.module.add(new AirStuck());
      this.module.add(new ElytraHelper());
      this.module.add(new MiddleClick());
      this.module.add(new ItemScroller());
      this.module.add(new FreeCam());
      this.module.add(new UseTracker());
      this.module.add(new ProjectilePrediction());
      
      this.module.sort(java.util.Comparator.comparing(m -> m.name));
   }

   public ArrayList<Module> getModules() {
      return this.module;
   }

   public <T extends Module> T get(Class<T> clazz) {
      return this.module.stream().filter(module -> clazz.isAssignableFrom(module.getClass())).map(clazz::cast).findFirst().orElse(null);
   }

   public Module getModule(Class<?> class1) {
      for (Module module1 : this.module) {
         if (module1.getClass() == class1) {
            return module1;
         }
      }

      return null;
   }

   public ArrayList<Module> getType(Category category) {
      ArrayList<Module> modules = new ArrayList<>();

      for (Module module1 : this.module) {
         if (module1.category == category) {
            modules.add(module1);
         }
      }

      return modules;
   }

   public Module[] getBind(int bind) {
      return Arizona.get.manager.module.stream().filter(module -> module.bind == bind).toArray(Module[]::new);
   }
}
