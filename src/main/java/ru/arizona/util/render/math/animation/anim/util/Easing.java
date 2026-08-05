package ru.arizona.util.render.math.animation.anim.util;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

@FunctionalInterface
@Environment(EnvType.CLIENT)
public interface Easing {
   double ease(double t);
}
