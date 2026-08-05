package ru.arizona.commands;

import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.GenericContainerScreen;
import net.minecraft.network.packet.s2c.play.GameMessageS2CPacket;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import ru.arizona.event.EventInit;
import ru.arizona.event.EventManager;
import ru.arizona.event.impl.EventPacket;
import ru.arizona.event.impl.EventUpdate;
import ru.arizona.util.other.StopWatch;

@Environment(EnvType.CLIENT)
public final class RCTCommand implements Command {
    private static final RCTCommand INSTANCE = new RCTCommand();
    private final MinecraftClient mc = MinecraftClient.getInstance();
    private final StopWatch stopWatch = new StopWatch();
    private boolean lobby;
    private int anarchy;

    public static RCTCommand getInstance() {
        return INSTANCE;
    }

    private RCTCommand() {
        EventManager.register(this);
    }

    @Override
    public String name() {
        return "rct";
    }

    @Override
    public List<String> aliases() {
        return List.of(".rct");
    }

    @Override
    public String usage() {
        return ".rct <anarchy> - Заходит на указанную анархию, или .rct для перезахода";
    }

    @Override
    public String description() {
        return "Перезаходит на анархию (Лайт)";
    }

    @Override
    public void execute(CommandContext context, String arguments) throws CommandException {
        String[] parts = arguments == null || arguments.isBlank() ? new String[0] : arguments.trim().split("\\s+");
        
        int targetAnarchy;
        if (parts.length > 0) {
            try {
                targetAnarchy = Integer.parseInt(parts[0]);
            } catch (NumberFormatException e) {
                throw new CommandException("Укажите числовой номер анархии");
            }
        } else {
            targetAnarchy = getAnarchyMode();
            if (targetAnarchy <= 0) {
                throw new CommandException("Не удалось определить текущую анархию. Укажите номер.");
            }
        }

        if (targetAnarchy > 0 && targetAnarchy < 64) {
            this.anarchy = targetAnarchy;
            this.lobby = true;
            context.sendSuccess("Перезаход на лайт анархию #" + targetAnarchy);
        } else {
            context.sendError("Неверный лайт (от 1 до 63)!");
        }
    }

    @EventInit
    public void onPacket(EventPacket e) {
        if (this.anarchy != 0 && e.getPacket() instanceof GameMessageS2CPacket message) {
            String text = message.content().getString().toLowerCase();
            if (!text.contains("хаб") && text.contains("не удалось")) {
                if (mc.player != null) {
                    mc.player.sendMessage(Text.literal("§c[RCT] На данную анархию нельзя зайти"), false);
                }
                this.anarchy = 0;
            }
        }
    }

    @EventInit
    public void onTick(EventUpdate e) {
        if (this.anarchy == 0 || mc.player == null) return;

        int currentAnarchy = getAnarchyMode();
        if (this.lobby) {
            if (stopWatch.every(500)) {
                mc.player.networkHandler.sendChatCommand("hub");
            }
            if (currentAnarchy == -1) {
                this.lobby = false;
            } else {
                return;
            }
        }

        if (currentAnarchy == this.anarchy) {
            this.anarchy = 0;
            return;
        }

        if (mc.currentScreen instanceof GenericContainerScreen screen && screen.getTitle().getString().equals("Выбор Лайт анархии:")) {
            boolean secondScreen = screen.getScreenHandler().getInventory().size() < 10;
            int[] slots = this.anarchy < 16 ? new int[]{0, 0} : this.anarchy < 31 ? new int[]{1, 15} : this.anarchy < 48 ? new int[]{2, 31} : new int[]{3, 47};
            if (secondScreen) {
                mc.interactionManager.clickSlot(screen.getScreenHandler().syncId, slots[0], 0, SlotActionType.PICKUP, mc.player);
            } else {
                mc.interactionManager.clickSlot(screen.getScreenHandler().syncId, 17 + this.anarchy - slots[1], 0, SlotActionType.PICKUP, mc.player);
            }
            return;
        }

        if (stopWatch.every(150)) {
            mc.player.networkHandler.sendChatCommand("lite");
        }
    }

    private int getAnarchyMode() {
        if (mc.inGameHud == null || mc.inGameHud.getPlayerListHud() == null) return -1;
        Text header = null;
        try {
            java.lang.reflect.Field headerField = net.minecraft.client.gui.hud.PlayerListHud.class.getDeclaredField("header");
            headerField.setAccessible(true);
            header = (Text) headerField.get(mc.inGameHud.getPlayerListHud());
        } catch (Exception ignored) {}

        if (header != null) {
            String s = header.getString();
            if (!s.contains("Лобби")) {
                String[] split = s.split("#");
                if (split.length > 1) {
                    try {
                        return Integer.parseInt(split[1].replace("\n", "").trim());
                    } catch (NumberFormatException ignored) {}
                }
            }
        }
        return -1;
    }
}
