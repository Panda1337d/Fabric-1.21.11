package ru.arizona.rpc;

import com.sun.jna.Library;
import com.sun.jna.Native;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

@Environment(EnvType.CLIENT)
public interface DiscordRPC extends Library {
   void Discord_UpdateHandlers(DiscordEventHandlers handlers);

   void Discord_UpdatePresence(DiscordRichPresence presence);

   void Discord_Respond(String userId, int reply);

   void Discord_Register(String applicationId, String command);

   void Discord_Shutdown();

   void Discord_UpdateConnection();

   void Discord_RegisterSteamGame(String applicationId, String steamId);

   void Discord_RunCallbacks();

   void Discord_Initialize(String applicationId, DiscordEventHandlers handlers, boolean autoRegister, String steamId);

   void Discord_ClearPresence();

   @Environment(EnvType.CLIENT)
   public static class Loader {
      private static DiscordRPC instance;
      private static boolean loaded = false;

      public static DiscordRPC getInstance() {
         if (!loaded) {
            loaded = true;

            try {
               instance = Native.load("discord-rpc", DiscordRPC.class);
            } catch (UnsatisfiedLinkError e) {
               System.err.println("[Arizona] Discord RPC библиотека недоступна: " + e.getMessage());
               instance = null;
            }
         }

         return instance;
      }

      public static boolean isAvailable() {
         return getInstance() != null;
      }
   }
}
