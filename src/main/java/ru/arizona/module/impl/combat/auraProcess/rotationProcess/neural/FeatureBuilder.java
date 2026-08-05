package ru.arizona.module.impl.combat.auraProcess.rotationProcess.neural;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

/**
 * Builds the input feature vector matching {@code dataset.py}.
 *
 * Layout (must mirror Python — any drift breaks the model):
 * <pre>
 *  [0]  sin(yaw)              [12] sin(yawDiff)
 *  [1]  cos(yaw)              [13] cos(yawDiff)
 *  [2]  pitch / 90            [14] pitchDiff / 45
 *  [3]  prev_dyaw  norm       [15] dist / 8
 *  [4]  prev_dpitch norm      [16] dist2d / 8
 *  [5]  speed3d / 0.5         [17] target.vx
 *  [6]  vy                    [18] target.vy
 *  [7]  onGround              [19] target.vz
 *  [8]  sprinting             [20] visible
 *  [9]  swinging              [21] target.bw
 *  [10] attackCd              [22] target.bh
 *  [11] prev_click            [23] target.standingEyeHeight
 *
 *  Multipoints (head/chest/legs):
 *  [24..26] head:  sin(yawDiff), cos(yawDiff), pitchDiff/45
 *  [27..29] chest: ...
 *  [30..32] legs:  ...
 *
 *  Linear Error (v24+):
 *  [33] yawErr / 180
 *  [34] pitchErr / 90
 * </pre>
 */
public final class FeatureBuilder {
    private final int dim;

    // Y-fraction across hitbox for head / chest / legs (matches dataset.py subset).
    private static final float[] LOOK_POINT_Y = { 0.95f, 0.62f, 0.22f };

    private final AimScales scales;
    private final MinecraftClient mc = MinecraftClient.getInstance();

    // Persistent across ticks so we can compute deltas (the recorder emits
    // dyaw/dpitch/speed3d as ground truth — Java mirrors this).
    private float prevYaw, prevPitch;
    private double prevX, prevY, prevZ;
    private boolean hasPrev;

    public FeatureBuilder(int dim, AimScales scales) {
        this.dim = dim;
        this.scales = scales;
    }

    public FeatureBuilder(AimScales scales) {
        this(35, scales);
    }

    /** Convenience: build from a loaded NeuralModel's embedded scales and dimension. */
    public FeatureBuilder(NeuralModel model) {
        this(model.inputDim(), new AimScales(
                model.yawDiffScale(), model.pitchDiffScale(), model.distScale(),
                model.speedScale(), model.dyawScale(), model.dpitchScale()));
    }

    public void reset() {
        this.hasPrev = false;
    }

    /** Snapshot of internal prev-state, used for runtime warmup that must
     *  not pollute deltas of the first real frame. NOT a feature change —
     *  this is pure private state of the builder. */
    public PrevSnapshot snapshot() {
        return new PrevSnapshot(this.hasPrev, this.prevYaw, this.prevPitch,
                this.prevX, this.prevY, this.prevZ);
    }

    public void restore(PrevSnapshot s) {
        this.hasPrev = s.hasPrev;
        this.prevYaw = s.prevYaw;
        this.prevPitch = s.prevPitch;
        this.prevX = s.prevX;
        this.prevY = s.prevY;
        this.prevZ = s.prevZ;
    }

    public record PrevSnapshot(boolean hasPrev, float prevYaw, float prevPitch,
                                double prevX, double prevY, double prevZ) {}

    public float[] build(LivingEntity target, boolean attackedLastTick, float curYaw, float curPitch) {
        float[] x = new float[this.dim];
        PlayerEntity p = this.mc.player;
        if (p == null) {
            this.hasPrev = false;
            return x;
        }
        float yaw = curYaw;
        float pitch = curPitch;
        double yawR = Math.toRadians(yaw);

        if (this.dim > 0) x[0] = (float) Math.sin(yawR);
        if (this.dim > 1) x[1] = (float) Math.cos(yawR);
        if (this.dim > 2) x[2] = pitch / 90.0f;

        if (this.hasPrev) {
            float dyaw = MathHelper.wrapDegrees(yaw - this.prevYaw);
            float dpitch = pitch - this.prevPitch;
            double dx = p.getX() - this.prevX;
            double dy = p.getY() - this.prevY;
            double dz = p.getZ() - this.prevZ;
            double speed3d = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (this.dim > 3) x[3] = dyaw / this.scales.dyawScale();
            if (this.dim > 4) x[4] = dpitch / this.scales.dpitchScale();
            if (this.dim > 5) x[5] = (float) (speed3d / this.scales.speedScale());
            if (this.dim > 6) x[6] = (float) p.getVelocity().y;
        }
        this.prevYaw = yaw; this.prevPitch = pitch;
        this.prevX = p.getX(); this.prevY = p.getY(); this.prevZ = p.getZ();
        this.hasPrev = true;

        if (this.dim > 7) x[7] = p.isOnGround() ? 1.0f : 0.0f;
        if (this.dim > 8) x[8] = p.isSprinting() ? 1.0f : 0.0f;
        if (this.dim > 9) x[9] = p.handSwinging ? 1.0f : 0.0f;
        if (this.dim > 10) x[10] = p.getAttackCooldownProgress(0.0f);
        if (this.dim > 11) x[11] = attackedLastTick ? 1.0f : 0.0f;

        if (target != null && this.mc.world != null) {
            Vec3d eye = p.getEyePos();
            Box box = target.getBoundingBox();
            double midX = (box.minX + box.maxX) * 0.5;
            double midZ = (box.minZ + box.maxZ) * 0.5;
            double midY = (box.minY + box.maxY) * 0.5;

            // Идеально точный центр цели без фальшивых колебаний!
            // Колебания и биологический джиттер должны исходить от самой GRU-модели,
            // а не от искусственной Java-синусоиды, которая ломает входные фичи ИИ.
            Vec3d center = new Vec3d(midX, midY, midZ);
            double dist = p.distanceTo(target);
            double dist2d = Math.sqrt((midX - p.getX()) * (midX - p.getX()) + (midZ - p.getZ()) * (midZ - p.getZ()));

            double[] yp = yawPitchTo(eye, center);
            float yawErr = MathHelper.wrapDegrees((float) (yp[0] - yaw));
            float pitchErr = (float) (yp[1] - pitch);
            double yawDiffR = Math.toRadians(yawErr);

            if (this.dim > 12) x[12] = (float) Math.sin(yawDiffR);
            if (this.dim > 13) x[13] = (float) Math.cos(yawDiffR);
            if (this.dim > 14) x[14] = pitchErr / this.scales.pitchDiffScale();
            if (this.dim > 15) x[15] = (float) (dist / this.scales.distScale());
            if (this.dim > 16) x[16] = (float) (dist2d / this.scales.distScale());

            Vec3d ovel = target.getVelocity();
            if (this.dim > 17) x[17] = (float) ovel.x;
            if (this.dim > 18) x[18] = (float) ovel.y;
            if (this.dim > 19) x[19] = (float) ovel.z;
            if (this.dim > 20) x[20] = canSee(eye, center, target) ? 1.0f : 0.0f;
            if (this.dim > 21) x[21] = (float) (box.maxX - box.minX);
            if (this.dim > 22) x[22] = (float) (box.maxY - box.minY);
            if (this.dim > 23) x[23] = target.getStandingEyeHeight();

            for (int i = 0; i < LOOK_POINT_Y.length; i++) {
                double pY = box.minY + (box.maxY - box.minY) * LOOK_POINT_Y[i];
                Vec3d pt = new Vec3d(midX, pY, midZ);
                double[] pyp = yawPitchTo(eye, pt);
                double yd = Math.toRadians(MathHelper.wrapDegrees((float) (pyp[0] - yaw)));
                double pd = pyp[1] - pitch;
                int off = 24 + 3 * i;
                if (off < this.dim) x[off] = (float) Math.sin(yd);
                if (off + 1 < this.dim) x[off + 1] = (float) Math.cos(yd);
                if (off + 2 < this.dim) x[off + 2] = (float) (pd / this.scales.pitchDiffScale());
            }

            // [33..34] Linear Error Signals (Crucial for point-blank!)
            if (this.dim > 33) x[33] = yawErr / 180.0f;
            if (this.dim > 34) x[34] = pitchErr / 90.0f;
        }
        return x;
    }

    private boolean canSee(Vec3d from, Vec3d to, LivingEntity ignore) {
        try {
            HitResult hr = this.mc.world.raycast(new RaycastContext(from, to,
                    RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE,
                    this.mc.player));
            return hr.getType() == HitResult.Type.MISS;
        } catch (Throwable t) {
            return false;
        }
    }

    private static double[] yawPitchTo(Vec3d from, Vec3d to) {
        double dx = to.x - from.x;
        double dy = to.y - from.y;
        double dz = to.z - from.z;
        double yaw = Math.toDegrees(Math.atan2(-dx, dz));
        double horiz = Math.sqrt(dx * dx + dz * dz);
        double pitch = Math.toDegrees(-Math.atan2(dy, horiz));
        return new double[] { yaw, pitch };
    }
}
