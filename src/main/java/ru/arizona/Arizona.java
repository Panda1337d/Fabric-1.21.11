package ru.arizona;

import java.io.File;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import ru.arizona.cfg.ConfigManager;
import ru.arizona.commands.CommandBootstrap;
import ru.arizona.config.GuiManager;
import ru.arizona.config.friend.FriendManager;
import ru.arizona.event.EventManager;
import ru.arizona.event.RenderHandler;
import ru.arizona.event.render.RenderEvent;
import ru.arizona.module.api.Manager;
import ru.arizona.module.bind.BindingManager;
import ru.arizona.module.impl.combat.auraProcess.rotationProcess.ComponentManager;
import ru.arizona.rpc.RPC;
import ru.arizona.sound.SoundMixFilter;
import ru.arizona.ui.draggable.DraggableManager;
import ru.arizona.ui.gui.GuiClient;
import ru.arizona.ui.gui.GuiScreen;
import ru.arizona.util.render.animation.AnimationSystem;
import ru.arizona.util.render.backends.gl.GlBackend;
import ru.arizona.util.render.backends.gl.GlState;
import ru.arizona.util.render.core.Renderer2D;
import ru.arizona.util.render.text.FontObject;
import ru.arizona.util.render.text.FontRegistry;

@Environment(EnvType.CLIENT)
public class Arizona implements ClientModInitializer {
   public static Arizona get;
   public Manager manager;
   public final String name = "Arizona";
   public final String version = "v1";
   public final String title = "1.21.11";
   public final File preRoot = new File("C:\\", "Arizona\\");
   public final File root = new File(this.preRoot, "Arizona");
   public final String rootRes = "arizona";
   public static SoundMixFilter rtx;
   public GuiManager guiManager;
   public ComponentManager componentManager;
   public ConfigManager configManager;
   public FriendManager friendManager;
   public GuiClient guiClient;
   private final RPC rpc = new RPC();
   private static GlBackend backend;
   private static Renderer2D renderer;
   private static FontObject uiFont;
   private static volatile boolean initialized = false;
   private static volatile boolean modInitialized = false;

   public static Renderer2D getRenderer() {
      ensureRendererInitialized();
      return renderer;
   }

   public static boolean isModInitialized() {
      return modInitialized;
   }

   public void onInitializeClient() {
      System.out.println("[Arizona] onInitializeClient() START");
      get = this;
      this.manager = new Manager();
      this.friendManager = new FriendManager();
      this.configManager = new ConfigManager();
      FriendManager.init();
      this.guiManager = new GuiManager();
      this.componentManager = new ComponentManager();
      this.componentManager.init();
      this.guiManager.init();
      GuiScreen.selectedTheme = this.guiManager.getCurrentTheme();
      GuiScreen.preSelectedTheme = this.guiManager.getCurrentTheme();
      GuiScreen.selectedCategories = this.guiManager.getCurrentCategory();
      rtx = SoundMixFilter.makeDistorterMixer();
      rtx.init();
      this.rpc.startRpc();
      CommandBootstrap.initialize();
      BindingManager.getInstance().initialize();
      if (this.configManager != null) {
         this.configManager.load();
         if (this.configManager.findConfig("default") != null) {
            this.configManager.loadConfig("default");
         }
      }

      this.guiClient = new GuiClient();
      RenderHandler.register();
      EventManager.register(this);
      modInitialized = true;
      System.out.println("[Arizona] onInitializeClient() COMPLETE - modInitialized=" + modInitialized);
   }

   public static void ensureRendererInitialized() {
      if (!initialized) {
         onInit();
      }
   }

   private static synchronized void onInit() {
      if (!initialized) {
         backend = new GlBackend();
         renderer = new Renderer2D(backend);
         FontRegistry.initialize(backend, renderer);
         uiFont = FontRegistry.INTER_MEDIUM;
         initialized = true;
      }
   }

   public static void onRender() {
      if (modInitialized) {
         GlState.Snapshot snapshot = GlState.push();

         try {
            if (!initialized) {
               onInit();
            }

            MinecraftClient client = MinecraftClient.getInstance();
            if (client == null || client.getWindow() == null) {
               return;
            }

            int width = client.getWindow().getFramebufferWidth();
            int height = client.getWindow().getFramebufferHeight();
            if (width <= 0 || height <= 0) {
               return;
            }

            AnimationSystem.getInstance().tick();
            DraggableManager draggableManager = DraggableManager.getInstance();
            draggableManager.beginFrame(client, renderer, width, height);
            boolean rendererBegun = false;

            try {
               renderer.begin(width, height);
               rendererBegun = true;

               try {
                  EventManager.call(new RenderEvent(client, renderer, uiFont, width, height));
               } finally {
                  if (rendererBegun) {
                     renderer.end();
                  }
               }
            } finally {
               draggableManager.endFrame();
            }
         } finally {
            GlState.pop(snapshot);
         }
      }
   }

   public Manager getManager() {
      return this.manager;
   }

   public String getName() {
      return "Arizona";
   }

   public String getVersion() {
      return "v1";
   }

   public String getTitle() {
      return "1.21.11";
   }

   public File getPreRoot() {
      return this.preRoot;
   }

   public File getRoot() {
      return this.root;
   }

   public String getRootRes() {
      return "arizona";
   }

   public GuiManager getGuiManager() {
      return this.guiManager;
   }

   public ComponentManager getComponentManager() {
      return this.componentManager;
   }

   public ConfigManager getConfigManager() {
      return this.configManager;
   }

   public FriendManager getFriendManager() {
      return this.friendManager;
   }

   public GuiClient getGuiClient() {
      return this.guiClient;
   }

   public RPC getRpc() {
      return this.rpc;
   }

   public void setManager(Manager manager) {
      this.manager = manager;
   }

   public void setGuiManager(GuiManager guiManager) {
      this.guiManager = guiManager;
   }

   public void setComponentManager(ComponentManager componentManager) {
      this.componentManager = componentManager;
   }

   public void setConfigManager(ConfigManager configManager) {
      this.configManager = configManager;
   }

   public void setFriendManager(FriendManager friendManager) {
      this.friendManager = friendManager;
   }

   public void setGuiClient(GuiClient guiClient) {
      this.guiClient = guiClient;
   }
}
