package ru.arizona.module.impl.misc;

import java.util.Arrays;
import java.util.Locale;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.network.packet.s2c.play.GameMessageS2CPacket;
import ru.arizona.config.friend.FriendManager;
import ru.arizona.Arizona;
import ru.arizona.event.EventInit;
import ru.arizona.event.impl.EventPacket;
import ru.arizona.event.lifecycle.ClientTickEvent;
import ru.arizona.module.api.Category;
import ru.arizona.module.api.IModule;
import ru.arizona.module.api.Module;
import ru.arizona.module.api.setting.Setting;
import ru.arizona.module.api.setting.impl.BooleanSetting;
import ru.arizona.util.player.PlayerUtil;

@IModule(name = "Авто ТП Акцепт", description = "Auto Tp Accept", category = Category.Misc, bind = -1)
@Environment(EnvType.CLIENT)
public class AutoTpAccept extends Module {
   private final String[] teleportMessages = new String[]{
      "has requested teleport",
      "просит телепортироваться",
      "хочет телепортироваться к вам",
      "просит к вам телепортироваться"
   };
   private final BooleanSetting onlyFriends = new BooleanSetting("Только друзья", false);
   private boolean canAccept;

   public AutoTpAccept() {
      this.addSettings(new Setting[]{this.onlyFriends});
   }

   @EventInit
   public void onPacket(EventPacket event) {
      if (event.isSend()) {
         return;
      }
      if (!(event.getPacket() instanceof GameMessageS2CPacket packet)) {
         return;
      }
      String message = packet.content().getString();
      if (!this.isTeleportMessage(message)) {
         return;
      }
      this.canAccept = !this.onlyFriends.get() || this.containsFriendName(message);
   }

   @EventInit
   public void onTick(ClientTickEvent event) {
      if (mc.player == null || mc.getNetworkHandler() == null) {
         this.canAccept = false;
         return;
      }
      if (this.canAccept && !this.isPvpServer()) {
         mc.getNetworkHandler().sendChatCommand("tpaccept");
         this.canAccept = false;
      }
   }

   private boolean containsFriendName(String message) {
      return FriendManager.getFriends().stream().anyMatch(friend -> message.contains(friend.getName()));
   }

   private boolean isTeleportMessage(String message) {
      String lowerCaseMessage = message.toLowerCase(Locale.ROOT);
      return Arrays.stream(this.teleportMessages).map(text -> text.toLowerCase(Locale.ROOT)).anyMatch(lowerCaseMessage::contains);
   }

   private boolean isPvpServer() {
      return PlayerUtil.isServerContains("pvp");
   }
}
