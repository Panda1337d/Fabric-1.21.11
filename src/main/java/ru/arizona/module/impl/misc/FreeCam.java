package ru.arizona.module.impl.misc;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderPipeline.Snippet;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.vertex.VertexFormat.DrawMode;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderSetup;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.network.packet.s2c.play.GameJoinS2CPacket;
import net.minecraft.network.packet.s2c.play.PlayerRespawnS2CPacket;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.render.VertexFormats;
import org.joml.Matrix4f;
import ru.arizona.event.EventInit;
import ru.arizona.event.impl.EventPacket;
import ru.arizona.event.lifecycle.ClientTickEvent;
import ru.arizona.event.player.EventInput;
import ru.arizona.event.player.EventLook;
import ru.arizona.event.player.EventRotation;
import ru.arizona.event.render.CameraPositionEvent;
import ru.arizona.event.render.EventRender3D;
import ru.arizona.module.api.Category;
import ru.arizona.module.api.IModule;
import ru.arizona.module.api.Module;
import ru.arizona.module.api.setting.Setting;
import ru.arizona.module.api.setting.impl.SliderSetting;
import ru.arizona.util.render.world.WorldRenderUtil;

@IModule(name = "Свободная камера", description = "FreeCam", category = Category.Misc, bind = -1)
@Environment(EnvType.CLIENT)
public class FreeCam extends Module {
   private static final RenderPipeline BOX_FILL_PIPELINE = RenderPipelines.register(
      RenderPipeline.builder(new Snippet[] { RenderPipelines.POSITION_COLOR_SNIPPET })
         .withLocation(Identifier.of("minecraft", "rendertype_lequal_depth_test"))
         .withVertexFormat(VertexFormats.POSITION_COLOR, DrawMode.QUADS)
         .withCull(false)
         .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
         .withDepthWrite(false)
         .withBlend(BlendFunction.LIGHTNING)
         .build()
   );
   private static final RenderPipeline BOX_LINE_PIPELINE = RenderPipelines.register(
      RenderPipeline.builder(new Snippet[] { RenderPipelines.POSITION_COLOR_SNIPPET })
         .withLocation(Identifier.of("minecraft", "rendertype_lines"))
         .withVertexFormat(VertexFormats.POSITION_COLOR, DrawMode.DEBUG_LINES)
         .withCull(false)
         .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
         .withDepthWrite(false)
         .withBlend(BlendFunction.LIGHTNING)
         .build()
   );
   private static final RenderLayer BOX_FILL_LAYER = RenderLayer.of(
      "arizona_freecam_box_fill",
      RenderSetup.builder(BOX_FILL_PIPELINE).expectedBufferSize(1024).translucent().build()
   );
   private static final RenderLayer BOX_LINE_LAYER = RenderLayer.of(
      "arizona_freecam_box_line",
      RenderSetup.builder(BOX_LINE_PIPELINE).expectedBufferSize(1024).translucent().build()
   );
   private static FreeCam instance;
   private final SliderSetting speed = new SliderSetting("Скорость", 2.0F, 0.5F, 5.0F, 0.1F, false);
   private final SliderSetting smoothness = new SliderSetting("Плавность", 0.18F, 0.05F, 0.6F, 0.01F, false);
   private Vec3d position = Vec3d.ZERO;
   private Vec3d previousPosition = Vec3d.ZERO;
   private Vec3d velocity = Vec3d.ZERO;
   private float yaw;
   private float pitch;
   private float targetYaw;
   private float targetPitch;
   private Perspective previousPerspective = Perspective.FIRST_PERSON;
   private boolean previousBobView = true;

   private final BufferAllocator allocator = new BufferAllocator(16384);
   private final VertexConsumerProvider.Immediate immediate = VertexConsumerProvider.immediate(allocator);

   public FreeCam() {
      instance = this;
      this.addSettings(new Setting[]{this.speed, this.smoothness});
   }

   public static FreeCam getInstance() {
      return instance;
   }

   public boolean isActive() {
      return this.enable;
   }

   public Vec3d getInterpolatedPosition(float tickDelta) {
      return this.previousPosition.lerp(this.position, tickDelta);
   }

   @Override
   public void onEnable() {
      if (mc.player != null) {
         this.position = mc.gameRenderer.getCamera().getCameraPos();
         this.previousPosition = this.position;
         this.velocity = Vec3d.ZERO;
         this.yaw = mc.gameRenderer.getCamera().getYaw();
         this.pitch = mc.gameRenderer.getCamera().getPitch();
         this.targetYaw = this.yaw;
         this.targetPitch = this.pitch;
         this.previousPerspective = mc.options.getPerspective();
         // Force first person immediately so the hand viewmodel renders right away
         // instead of waiting for the next tick.
         mc.options.setPerspective(Perspective.FIRST_PERSON);
         // Disable view bobbing: it's computed from the player's movement/position,
         // which is decoupled from the detached freecam, so it makes the hand
         // viewmodel jitter and "bug out". Restored on disable.
         this.previousBobView = mc.options.getBobView().getValue();
         mc.options.getBobView().setValue(false);
      }
      super.onEnable();
   }

   @EventInit
   public void onTick(ClientTickEvent event) {
      if (mc.player == null || mc.world == null) {
         return;
      }
      this.previousPosition = this.position;
      // Smoothly accelerate / decelerate the camera using a damped velocity.
      double smooth = Math.max(0.05, Math.min(1.0, this.smoothness.get()));
      this.position = this.position.add(this.velocity);
      this.velocity = this.velocity.multiply(1.0 - smooth);
      // Snap tiny residual motion to zero so the cam fully stops.
      if (this.velocity.lengthSquared() < 1.0E-6) {
         this.velocity = Vec3d.ZERO;
      }
      mc.player.setVelocity(Vec3d.ZERO);
      if (mc.options.getPerspective() != Perspective.FIRST_PERSON) {
         mc.options.setPerspective(Perspective.FIRST_PERSON);
      }
   }

   @EventInit
   public void onPacket(EventPacket event) {
      if (event.isSend()) {
         if (event.getPacket() instanceof net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket ||
             event.getPacket() instanceof net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket ||
             event.getPacket() instanceof net.minecraft.network.packet.c2s.play.HandSwingC2SPacket ||
             event.getPacket() instanceof net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket ||
             event.getPacket() instanceof net.minecraft.network.packet.c2s.play.PlayerInteractBlockC2SPacket ||
             event.getPacket() instanceof net.minecraft.network.packet.c2s.play.PlayerInteractEntityC2SPacket ||
             event.getPacket() instanceof net.minecraft.network.packet.c2s.play.PlayerInteractItemC2SPacket) {
            event.cancel();
         }
         return;
      }
      switch (event.getPacket()) {
         case PlayerRespawnS2CPacket ignored -> this.setState(false);
         case GameJoinS2CPacket ignored -> this.setState(false);
         default -> {
         }
      }
   }

   @EventInit
   public void onInput(EventInput event) {
      if (mc.player == null) {
         return;
      }
      double[] motion = this.calculateMotion(event.getForward(), event.getStrafe(), this.speed.get());
      double vertical = event.isJump() ? this.speed.get() : (event.isSneak() ? -this.speed.get() : 0.0);
      // Feed motion into the velocity buffer instead of teleporting the camera each tick.
      double accel = Math.max(0.05, Math.min(1.0, this.smoothness.get())) + 0.04;
      this.velocity = this.velocity.add((motion[0] - this.velocity.x) * accel,
            (vertical - this.velocity.y) * accel, (motion[1] - this.velocity.z) * accel);
      event.setForward(0.0F);
      event.setStrafe(0.0F);
      event.setJump(false);
      event.setSneak(false);
   }

   @EventInit
   public void onLook(EventLook event) {
      // Apply mouse deltas directly every frame (this callback fires per render
      // frame, not per tick) using the same 0.15 scale vanilla uses. This makes
      // the camera turn smoothly like normal mouse-look instead of stepping at 20 TPS.
      this.yaw += (float) (event.getYaw() * 0.15);
      this.pitch = MathHelper.clamp(this.pitch + (float) (event.getPitch() * 0.15), -90.0F, 90.0F);
      this.targetYaw = this.yaw;
      this.targetPitch = this.pitch;
      event.cancel();
   }

   @EventInit
   public void onRotation(EventRotation event) {
      event.setYaw(this.yaw);
      event.setPitch(this.pitch);
   }

   @EventInit
   public void onCameraPosition(CameraPositionEvent event) {
      event.setPosition(this.getInterpolatedPosition(event.getTickDelta()));
   }

   @EventInit
   public void onRender3D(EventRender3D event) {
      if (mc.player == null) {
         return;
      }
      this.renderPlayerBox(event.getMatrixStack(), this.immediate, event.getTickDelta());
      this.immediate.draw();
   }

   private void renderPlayerBox(MatrixStack matrices, VertexConsumerProvider.Immediate immediate, float tickDelta) {
      Vec3d cameraPos = mc.gameRenderer.getCamera().getCameraPos();
      double playerX = MathHelper.lerp(tickDelta, mc.player.lastRenderX, mc.player.getX());
      double playerY = MathHelper.lerp(tickDelta, mc.player.lastRenderY, mc.player.getY());
      double playerZ = MathHelper.lerp(tickDelta, mc.player.lastRenderZ, mc.player.getZ());
      Box box = mc.player.getBoundingBox();
      double minX = box.minX - mc.player.getX() + playerX - cameraPos.x;
      double minY = box.minY - mc.player.getY() + playerY - cameraPos.y;
      double minZ = box.minZ - mc.player.getZ() + playerZ - cameraPos.z;
      double maxX = box.maxX - mc.player.getX() + playerX - cameraPos.x;
      double maxY = box.maxY - mc.player.getY() + playerY - cameraPos.y;
      double maxZ = box.maxZ - mc.player.getZ() + playerZ - cameraPos.z;
      Matrix4f matrix = matrices.peek().getPositionMatrix();
      int[] colors = new int[]{-1, -1, -1, -1};
      VertexConsumer fillBuffer = immediate.getBuffer(BOX_FILL_LAYER);
      VertexConsumer lineBuffer = immediate.getBuffer(BOX_LINE_LAYER);
      WorldRenderUtil.drawBoxFill(fillBuffer, matrix, minX, minY, minZ, maxX, maxY, maxZ, colors, 50);
      WorldRenderUtil.drawBoxOutline(lineBuffer, matrix, minX, minY, minZ, maxX, maxY, maxZ, colors, 255, 0.15, 0.08);
   }

   private double[] calculateMotion(float forward, float strafe, double distance) {
      float yaw = this.yaw;
      if (forward != 0.0F) {
         if (strafe > 0.0F) {
            yaw += forward > 0.0F ? -45.0F : 45.0F;
         } else if (strafe < 0.0F) {
            yaw += forward > 0.0F ? 45.0F : -45.0F;
         }

         strafe = 0.0F;
         forward = forward > 0.0F ? 1.0F : -1.0F;
      }

      double sinYaw = Math.sin(Math.toRadians(yaw + 90.0F));
      double cosYaw = Math.cos(Math.toRadians(yaw + 90.0F));
      double x = forward * distance * cosYaw + strafe * distance * sinYaw;
      double z = forward * distance * sinYaw - strafe * distance * cosYaw;
      return new double[]{x, z};
   }

   @Override
   public void onDisable() {
      if (mc.options.getPerspective() != this.previousPerspective) {
         mc.options.setPerspective(this.previousPerspective);
      }
      mc.options.getBobView().setValue(this.previousBobView);
      this.previousPosition = Vec3d.ZERO;
      this.position = Vec3d.ZERO;
      this.velocity = Vec3d.ZERO;
      super.onDisable();
   }
}
