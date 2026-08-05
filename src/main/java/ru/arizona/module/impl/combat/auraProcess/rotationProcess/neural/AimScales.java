package ru.arizona.module.impl.combat.auraProcess.rotationProcess.neural;

public record AimScales(
        float yawDiffScale,
        float pitchDiffScale,
        float distScale,
        float speedScale,
        float dyawScale,
        float dpitchScale
) {
    public static final AimScales DEFAULT = new AimScales(
            90.0f, 45.0f, 8.0f, 0.5f, 30.0f, 15.0f
    );

    public static AimScales fromArray(float[] scales) {
        if (scales == null || scales.length < 6) {
            return DEFAULT;
        }
        return new AimScales(scales[0], scales[1], scales[2], scales[3], scales[4], scales[5]);
    }
}
