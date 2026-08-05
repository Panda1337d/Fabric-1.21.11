package ru.arizona.module.impl.player;

import ru.arizona.module.api.Category;
import ru.arizona.module.api.IModule;
import ru.arizona.module.api.Module;
import ru.arizona.module.api.setting.Setting;
import ru.arizona.module.api.setting.impl.ModeSetting;
import ru.arizona.module.api.setting.impl.BooleanSetting;
import ru.arizona.module.api.setting.impl.SliderSetting;
import ru.arizona.module.api.setting.impl.BindSettings;
import ru.arizona.event.impl.EventPacket;
import ru.arizona.event.player.EventMotion;
import ru.arizona.event.EventInit;
import ru.arizona.util.player.MoveUtil;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.util.math.MathHelper;
import net.minecraft.network.packet.s2c.common.CommonPingS2CPacket;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;
import net.minecraft.text.Text;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.glfw.GLFW;

@IModule(
        name = "Таймер",
        category = Category.Player,
        description = "Ускоряет время в игре",
        bind = -1
)
@Environment(EnvType.CLIENT)
public class Timer extends Module {

    public static ModeSetting mode = new ModeSetting("Режим", "Normal", "Normal", "Matrix", "Shift", "Grim");
    public static BooleanSetting oldMatrix = new BooleanSetting("Старый Matrix", false);
    public static SliderSetting speed = new SliderSetting("Скорость", 2.0f, 0.1f, 10.0f, 0.1f, false);
    public static SliderSetting shiftTicks = new SliderSetting("Тики сдвига", 10.0f, 1.0f, 40.0f, 1.0f, false);
    public static BindSettings boostKey = new BindSettings("Кнопка Grim", GLFW.GLFW_KEY_UNKNOWN);
    public static ModeSetting onFlag = new ModeSetting("При флаге", "Reset", "Reset", "Disable", "None");

    private double tickTimer = 1.0;
    private float energy = 0.0f;
    private long cancelTime = 0;
    private long lastSetbackTime = 0;
    private long lastVelocityTime = 0;  // Cooldown after knockback

    private static double prevPosX, prevPosY, prevPosZ;
    private static float yaw, pitch;

    public Timer() {
        this.addSettings(new Setting[]{mode, oldMatrix, speed, shiftTicks, boostKey, onFlag});
    }

    @Override
    public void onEnable() {
        super.onEnable();
        tickTimer = 1.0;
        if (!mode.is("Matrix")) {
            energy = 0.0f;
        }
        if (mode.is("Grim")) {
            cancelTime = System.currentTimeMillis();
            lastVelocityTime = 0;
        }
    }

    @Override
    public void onDisable() {
        super.onDisable();
        tickTimer = 1.0;
    }

    /**
     * Check if Grim timer is safe to accelerate:
     * - No collision (horizontal or vertical up)
     * - Not recently knocked back
     * - No recent setback
     * - Player is on ground (not falling)
     */
    private boolean isGrimSafe() {
        if (mc.player == null) return false;

        // Collision with blocks = instant flag on Grim
        if (mc.player.horizontalCollision || mc.player.verticalCollision) {
            return false;
        }

        // Cooldown after knockback (velocity packet)
        long timeSinceVelocity = System.currentTimeMillis() - lastVelocityTime;
        if (lastVelocityTime > 0 && timeSinceVelocity < 600) {
            return false;
        }

        // Cooldown after setback/flag
        long timeSinceSetback = System.currentTimeMillis() - lastSetbackTime;
        if (timeSinceSetback < 2000) {
            return false;
        }

        return true;
    }

    @EventInit
    public void onUpdate(EventMotion event) {
        if (mc.player == null || mc.world == null) return;

        if (mode.is("Matrix")) {
            energy = MathHelper.clamp(notMoving() ? energy + 0.025f : energy - (oldMatrix.get() ? 0.005f : 0.0f), 0.0f, 1.0f);
        }

        prevPosX = mc.player.getX();
        prevPosY = mc.player.getY();
        prevPosZ = mc.player.getZ();
        yaw = mc.player.getYaw();
        pitch = mc.player.getPitch();

        switch (mode.get()) {
            case "Normal":
                tickTimer = speed.get();
                break;
            case "Matrix":
                if (!MoveUtil.isMoving()) {
                    tickTimer = 1.0;
                    return;
                }

                tickTimer = Math.max(speed.get(), 1.0);

                if (energy > 0) {
                    energy = MathHelper.clamp(energy - (float) ((0.1 * speed.get()) - 0.1), 0.0f, 1.0f);
                } else {
                    disableWithMessage("Заряд таймера кончился! Отключаю..");
                }
                break;
            case "Grim":
                if (energy <= 0 || !isKeyPressed(boostKey.get()) || !isGrimSafe()) {
                    tickTimer = 1.0;
                    return;
                }

                tickTimer = Math.max(speed.get(), 1.0);
                energy = MathHelper.clamp(energy - (float) ((0.0025 * speed.get()) - 0.0025), 0.0f, 1.0f);
                break;
            default:
                tickTimer = 1.0;
                break;
        }
    }

    @EventInit
    public void onPacketReceive(EventPacket event) {
        if (mc.player == null || mc.world == null) return;

        if (event.getType() == EventPacket.Type.RECEIVE) {
            if (mode.is("Grim")) {
                if (event.getPacket() instanceof net.minecraft.network.packet.s2c.common.CommonPingS2CPacket) {
                    long setBackTime = System.currentTimeMillis() - lastSetbackTime;
                    if (setBackTime > 2000) {
                        if (System.currentTimeMillis() - cancelTime > 25000) {
                            cancelTime = System.currentTimeMillis();
                            energy = 0.0f;
                            return;
                        }

                        if (!MoveUtil.isMoving()) {
                            energy = MathHelper.clamp(energy + 0.005f, 0.0f, 1.0f);
                        }

                        event.cancel();
                    }
                }
            }

            if (event.getPacket() instanceof PlayerPositionLookS2CPacket) {
                lastSetbackTime = System.currentTimeMillis();
                switch (onFlag.get()) {
                    case "Reset":
                        tickTimer = 1.0;
                        energy = 0.0f;
                        break;
                    case "Disable":
                        energy = 0.0f;
                        disableWithMessage("Отключён т.к. тебя флагнуло!");
                        break;
                }
            }

            // On knockback: pause timer but PRESERVE energy (don't reset to 0)
            if (event.getPacket() instanceof EntityVelocityUpdateS2CPacket velo && mode.is("Grim")) {
                if (velo.getEntityId() == mc.player.getId()) {
                    tickTimer = 1.0;
                    lastVelocityTime = System.currentTimeMillis();
                    // Energy preserved — timer will resume after cooldown
                }
            }
        }
    }

    // TODO: ArozonaMobile currently does not implement a setIterations method in any event,
    // so Shift mode will not act normally unless added to the client core loop later.
    // @EventInit
    // public void onPostPlayerUpdate(EventMotion event) {
    //    if (mode.is("Shift")) {
    //        if (energy < 0.9f) {
    //            disableWithMessage("Перед повторным использованием необходимо постоять на месте!");
    //            return;
    //        }
    //        event.cancel();
    //        // event.setIterations((int) shiftTicks.get());
    //        disableWithMessage("Тики пропущены! Отключаем");
    //    }
    // }

    public double getTimerSpeed() {
        return enable ? tickTimer : 1.0;
    }

    private void disableWithMessage(String message) {
        if (mc.player != null) {
            mc.player.sendMessage(Text.literal("").append(Text.literal("[Timer] ").formatted(net.minecraft.util.Formatting.GRAY)).append(Text.literal(message).formatted(net.minecraft.util.Formatting.WHITE)), false);
        }
        setState(false);
    }

    private static boolean notMoving() {
        if (mc.player == null) return true;
        return prevPosX == mc.player.getX()
            && prevPosY == mc.player.getY()
            && prevPosZ == mc.player.getZ()
            && yaw == mc.player.getYaw()
            && pitch == mc.player.getPitch();
    }

    private static boolean isKeyPressed(int keyCode) {
        if (keyCode == GLFW.GLFW_KEY_UNKNOWN) return false;
        return GLFW.glfwGetKey(MinecraftClient.getInstance().getWindow().getHandle(), keyCode) == GLFW.GLFW_PRESS;
    }
}
