package ru.arizona.party;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import java.util.HashSet;
import java.util.Set;
import ru.arizona.event.EventInit;
import ru.arizona.event.EventManager;
import ru.arizona.event.impl.EventScreen;
import ru.arizona.event.lifecycle.ClientTickEvent;
import ru.arizona.module.impl.visuals.Hud;
import ru.arizona.util.other.Mathf;
import ru.arizona.util.render.core.Renderer2D;
import ru.arizona.util.render.text.FontRegistry;

/**
 * Synchronises the local player's live position with a shared Firebase Realtime
 * Database so party members can see each other on a radar. While in a party the
 * client uploads its own coordinates once every {@link #SYNC_PERIOD_SECONDS}
 * seconds and pulls the full member list back.
 *
 * NOTE: this transmits the player's username and coordinates to the configured
 * remote endpoint. That is the intended behaviour of the party radar; the
 * endpoint can be changed with the {@code .party endpoint <url>} command.
 */
@Environment(EnvType.CLIENT)
public final class PartyManager {
   public static final long ONLINE_TIMEOUT_MS = 15_000L;
   private static final long SYNC_PERIOD_SECONDS = 3L;

   private static final PartyManager INSTANCE = new PartyManager();

   public static PartyManager getInstance() {
      return INSTANCE;
   }

   @Environment(EnvType.CLIENT)
   public static final class Member {
      public final String name;
      public final double x;
      public final double y;
      public final double z;
      public final String dim;
      public final long t;

      Member(String name, double x, double y, double z, String dim, long t) {
         this.name = name;
         this.x = x;
         this.y = y;
         this.z = z;
         this.dim = dim;
         this.t = t;
      }

      public boolean isOnline() {
         return System.currentTimeMillis() - this.t < ONLINE_TIMEOUT_MS;
      }
   }

   private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
   private final Map<String, Member> members = new ConcurrentHashMap<>();

   private ScheduledExecutorService scheduler;
   private ScheduledFuture<?> syncTask;

   private volatile String code;
   // <<< Default Firebase endpoint (changeable via .party endpoint) >>>
   private volatile String databaseUrl = "https://macanaeron11443-default-rtdb.europe-west1.firebasedatabase.app";
   private volatile String authToken = "";

   private volatile String ownName;
   private volatile double ownX, ownY, ownZ;
   private volatile String ownDim = "";
   private volatile boolean ownValid;

   private volatile String lastError;
   private boolean registered;
   private boolean configLoaded;

   private PartyManager() {
   }

   public synchronized void ensureRegistered() {
      this.loadConfig();
      if (this.registered) {
         return;
      }

      EventManager.register(this);
      this.registered = true;
   }

   public String getDatabaseUrl() {
      this.loadConfig();
      return this.databaseUrl;
   }

   public String getAuthToken() {
      this.loadConfig();
      return this.authToken;
   }

   public boolean isConfigured() {
      return !this.getDatabaseUrl().isBlank();
   }

   public void setEndpoint(String url) {
      this.databaseUrl = normalizeUrl(url);
      this.saveConfig();
   }

   public void setAuth(String token) {
      this.authToken = token == null ? "" : token.trim();
      this.saveConfig();
   }

   public boolean isInParty() {
      return this.code != null;
   }

   public String getCode() {
      return this.code;
   }

   public String getLastError() {
      return this.lastError;
   }

   public String ownName() {
      return this.ownName;
   }

   public String create() {
      this.ensureRegistered();
      String generated = String.valueOf(ThreadLocalRandom.current().nextInt(1000, 10000));
      this.code = generated;
      this.members.clear();
      this.startSync();
      return generated;
   }

   public void join(String joinCode) {
      this.ensureRegistered();
      this.code = joinCode.trim();
      this.members.clear();
      this.startSync();
   }

   public void leave() {
      String current = this.code;
      String name = this.ownName;
      this.code = null;
      this.stopSync();
      this.members.clear();
      if (current != null && name != null) {
         final String c = current;
         this.runAsync(() -> {
            try {
               this.sendDelete(this.membersUrl(c, name));
            } catch (Exception ignored) {
            }
         });
      }
   }

   public List<Member> onlineMembers() {
      List<Member> list = new ArrayList<>();
      for (Member m : this.members.values()) {
         if (m.isOnline()) {
            list.add(m);
         }
      }

      list.sort(Comparator.comparing(m -> m.name.toLowerCase(Locale.ROOT)));
      return list;
   }

   public List<Member> onlineOthers() {
      String me = this.ownName;
      List<Member> list = new ArrayList<>();
      for (Member m : this.onlineMembers()) {
         if (me != null && m.name.equalsIgnoreCase(me)) {
            continue;
         }

         list.add(m);
      }

      return list;
   }

   public void refreshNow() {
      if (this.code != null) {
         this.runAsync(this::sync);
      }
   }

   private synchronized void startSync() {
      if (this.scheduler == null || this.scheduler.isShutdown()) {
         this.scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "ArizonaParty");
            t.setDaemon(true);
            return t;
         });
      }

      if (this.syncTask != null) {
         this.syncTask.cancel(false);
      }

      this.syncTask = this.scheduler.scheduleAtFixedRate(this::sync, 0L, SYNC_PERIOD_SECONDS, TimeUnit.SECONDS);
   }

   private synchronized void stopSync() {
      if (this.syncTask != null) {
         this.syncTask.cancel(false);
         this.syncTask = null;
      }
   }

   private void runAsync(Runnable task) {
      ScheduledExecutorService exec = this.scheduler;
      if (exec != null && !exec.isShutdown()) {
         exec.execute(task);
      }
   }

   private void sync() {
      String c = this.code;
      if (c == null || this.databaseUrl.isBlank()) {
         return;
      }

      try {
         String name = this.ownName;
         if (this.ownValid && name != null && !name.isBlank()) {
            JsonObject body = new JsonObject();
            body.addProperty("x", this.ownX);
            body.addProperty("y", this.ownY);
            body.addProperty("z", this.ownZ);
            body.addProperty("dim", this.ownDim);
            body.addProperty("t", System.currentTimeMillis());
            this.sendPut(this.membersUrl(c, name), body.toString());
         }

         this.parseMembers(this.sendGet(this.membersUrl(c, null)));
         this.lastError = null;
      } catch (Exception ex) {
         this.lastError = ex.getMessage();
      }
   }

   private void parseMembers(String json) {
      this.members.clear();
      if (json == null || json.isBlank() || json.equals("null")) {
         return;
      }

      JsonElement parsed = JsonParser.parseString(json);
      if (!parsed.isJsonObject()) {
         return;
      }

      long now = System.currentTimeMillis();
      for (Map.Entry<String, JsonElement> entry : parsed.getAsJsonObject().entrySet()) {
         if (!entry.getValue().isJsonObject()) {
            continue;
         }

         JsonObject o = entry.getValue().getAsJsonObject();
         try {
            String name = entry.getKey();
            double x = o.get("x").getAsDouble();
            double y = o.get("y").getAsDouble();
            double z = o.get("z").getAsDouble();
            String dim = o.has("dim") && !o.get("dim").isJsonNull() ? o.get("dim").getAsString() : "";
            long t = o.has("t") && !o.get("t").isJsonNull() ? o.get("t").getAsLong() : now;
            if (now - t < ONLINE_TIMEOUT_MS) {
               this.members.put(name, new Member(name, x, y, z, dim, t));
            }
         } catch (Exception ignored) {
         }
      }
   }

   private String sendGet(String url) throws Exception {
      HttpRequest r = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(8)).GET().build();
      return this.http.send(r, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)).body();
   }

   private void sendPut(String url, String body) throws Exception {
      HttpRequest r = HttpRequest.newBuilder(URI.create(url))
         .timeout(Duration.ofSeconds(8))
         .header("Content-Type", "application/json")
         .PUT(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
         .build();
      this.http.send(r, HttpResponse.BodyHandlers.discarding());
   }

   private void sendDelete(String url) throws Exception {
      HttpRequest r = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(8)).DELETE().build();
      this.http.send(r, HttpResponse.BodyHandlers.discarding());
   }

   private String membersUrl(String partyCode, String name) {
      StringBuilder sb = new StringBuilder(this.databaseUrl);
      sb.append("/parties/").append(enc(partyCode)).append("/members");
      if (name != null) {
         sb.append('/').append(enc(name));
      }

      sb.append(".json");
      if (!this.authToken.isBlank()) {
         sb.append("?auth=").append(enc(this.authToken));
      }

      return sb.toString();
   }

   private static String enc(String v) {
      return URLEncoder.encode(v, StandardCharsets.UTF_8);
   }

   private static String normalizeUrl(String url) {
      if (url == null) {
         return "";
      }

      String t = url.trim();
      while (t.endsWith("/")) {
         t = t.substring(0, t.length() - 1);
      }

      return t;
   }

   @EventInit
   public void onTick(ClientTickEvent event) {
      if (this.code == null) {
         return;
      }

      MinecraftClient mc = MinecraftClient.getInstance();
      if (mc.player == null || mc.world == null) {
         this.ownValid = false;
         return;
      }

      this.ownName = mc.player.getName().getString();
      this.ownX = mc.player.getX();
      this.ownY = mc.player.getY();
      this.ownZ = mc.player.getZ();
      this.ownDim = mc.world.getRegistryKey().getValue().toString();
      this.ownValid = true;
   }

   /**
    * Draws a world tag (name + distance) for every online party member that is
    * NOT currently streamed into our world. Members already loaded as live
    * entities are skipped because NameTags/ESP already draw them. Always active
    * while in a party (independent of any module toggle).
    */
   @EventInit
   public void onRender2D(EventScreen event) {
      if (this.code == null) {
         return;
      }

      MinecraftClient mc = MinecraftClient.getInstance();
      if (mc.player == null || mc.world == null) {
         return;
      }

      String me = this.ownName;

      Set<String> loaded = new HashSet<>();
      for (PlayerEntity worldPlayer : mc.world.getPlayers()) {
         loaded.add(worldPlayer.getName().getString());
      }

      Renderer2D r = event.renderer();
      Vec3d camPos = mc.gameRenderer.getCamera().getCameraPos();

      for (Member member : this.onlineOthers()) {
         if (me != null && member.name.equalsIgnoreCase(me)) {
            continue;
         }

         // Показываем союзников во всех мирах/измерениях, без фильтра по dim.
         if (loaded.contains(member.name)) {
            continue;
         }

         Vec3d feet = new Vec3d(member.x, member.y, member.z);
         Vec3d screen = Mathf.worldSpaceToScreenSpace(new Vec3d(member.x, member.y + 2.0, member.z));
         if (screen == null || screen.z < 0.0 || screen.z > 1.0) {
            continue;
         }

         float sx = (float) screen.x * 2.0F;
         float sy = (float) screen.y * 2.0F;
         double distance = camPos.distanceTo(feet);
         float scale = MathHelper.clamp((float) (4.0 / Math.max(distance, 1.0)), 0.85F, 1.15F);
         this.drawPartyTag(r, sx, sy, scale, member.name, formatPartyDistance(distance));
      }
   }

   private void drawPartyTag(Renderer2D r, float x, float y, float scale, String name, String dist) {
      float font = 26.0F;
      float pillH = 22.0F;
      float radius = 6.5F;
      float nameW = r.measureText(FontRegistry.INTER_MEDIUM, name, font).width;
      float gap = r.measureText(FontRegistry.INTER_MEDIUM, " ", font).width;
      float distW = r.measureText(FontRegistry.INTER_MEDIUM, dist, font).width;
      float pillW = nameW + gap + distW + 14.0F;

      r.pushTranslation(x, y);
      r.pushScale(scale, scale);
      Hud.drawClientRectLight(r, -pillW / 2.0F, -pillH / 2.0F, pillW, pillH, radius, 1.0F, 1.0F);
      float textY = pillH / 2.0F - 5.0F;
      float textX = -pillW / 2.0F + 7.0F;
      r.text(FontRegistry.INTER_MEDIUM, textX, textY, font, name, Renderer2D.ColorUtil.getColor(40, 255, 40, 255));
      r.text(FontRegistry.INTER_MEDIUM, textX + nameW + gap, textY, font, dist, Renderer2D.ColorUtil.getTextColor(1, 1));
      r.popScale();
      r.popTransform();
   }

   private static String formatPartyDistance(double distance) {
      if (distance >= 100_000.0) {
         return Math.round(distance / 1000.0) + "km";
      }

      if (distance >= 1_000.0) {
         return String.format(Locale.ROOT, "%.1fkm", distance / 1000.0);
      }

      return (int) distance + "m";
   }

   private synchronized void loadConfig() {
      if (this.configLoaded) {
         return;
      }

      this.configLoaded = true;
      try {
         Path file = configPath();
         if (Files.exists(file)) {
            JsonObject o = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
            if (o.has("db") && !o.get("db").isJsonNull()) {
               this.databaseUrl = normalizeUrl(o.get("db").getAsString());
            }

            if (o.has("auth") && !o.get("auth").isJsonNull()) {
               this.authToken = o.get("auth").getAsString();
            }
         }
      } catch (Exception ignored) {
      }
   }

   private synchronized void saveConfig() {
      this.configLoaded = true;
      try {
         Path file = configPath();
         Files.createDirectories(file.getParent());
         JsonObject o = new JsonObject();
         o.addProperty("db", this.databaseUrl);
         o.addProperty("auth", this.authToken);
         Files.writeString(file, o.toString(), StandardCharsets.UTF_8);
      } catch (Exception ignored) {
      }
   }

   private static Path configPath() {
      Path base = MinecraftClient.getInstance().runDirectory.toPath().resolve("arizona");
      return base.resolve("party").resolve("config.json");
   }
}
