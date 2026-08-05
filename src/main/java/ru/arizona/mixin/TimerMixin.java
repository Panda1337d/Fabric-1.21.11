package ru.arizona.mixin;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import ru.arizona.Arizona;
import ru.arizona.module.impl.player.Timer;

@Environment(EnvType.CLIENT)
@Mixin(targets = {
    "net.minecraft.client.render.RenderTickCounter$Dynamic"
})
public class TimerMixin {
    private long timerFakeTime = -1;
    private long timerLastRealTime = -1;

    @ModifyVariable(method = { "beginRenderTick", "advance" }, at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 0)
    private long modifyTime(long timeMs) {
        Timer timer = Arizona.get.manager.get(Timer.class);
        if (timer != null && timer.enable) {
            double speed = timer.getTimerSpeed();
            if (timerLastRealTime == -1) {
                timerLastRealTime = timeMs;
                timerFakeTime = timeMs;
            }
            long delta = timeMs - timerLastRealTime;
            timerLastRealTime = timeMs;
            timerFakeTime += (long) (delta * speed);
            return timerFakeTime;
        } else {
            timerLastRealTime = timeMs;
            timerFakeTime = timeMs;
            return timeMs;
        }
    }
}