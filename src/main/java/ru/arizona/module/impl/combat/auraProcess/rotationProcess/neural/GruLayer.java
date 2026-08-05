package ru.arizona.module.impl.combat.auraProcess.rotationProcess.neural;

import java.nio.ByteBuffer;

/**
 * Single GRU layer matching PyTorch nn.GRU semantics.
 *
 * Gate concat order in W_ih and W_hh is [r, z, n] (reset, update, candidate).
 *
 * <pre>
 *   gi = W_ih @ x + b_ih          // 3H
 *   gh = W_hh @ h + b_hh          // 3H
 *   r  = sigmoid(gi[0..H]   + gh[0..H])
 *   z  = sigmoid(gi[H..2H]  + gh[H..2H])
 *   n  = tanh(  gi[2H..3H]  + r * gh[2H..3H])
 *   h' = (1 - z) * n + z * h
 * </pre>
 */
public final class GruLayer {
    private final int inputSize;
    private final int hidden;

    private final float[] wIh; // (3H, in) row-major
    private final float[] wHh; // (3H, H) row-major
    private final float[] bIh; // 3H
    private final float[] bHh; // 3H

    // Reused scratch buffers — single-threaded inference assumed.
    private final float[] gi;
    private final float[] gh;
    private final float[] hOut;

    public GruLayer(int inputSize, int hidden, float[] wIh, float[] wHh, float[] bIh, float[] bHh) {
        this.inputSize = inputSize;
        this.hidden = hidden;
        this.wIh = wIh; this.wHh = wHh; this.bIh = bIh; this.bHh = bHh;
        this.gi = new float[3 * hidden];
        this.gh = new float[3 * hidden];
        this.hOut = new float[hidden];
    }

    /** One step: writes new hidden into {@code h} (in place) and returns it. */
    public float[] step(float[] x, float[] h) {
        if (x.length != this.inputSize) {
            throw new IllegalArgumentException("expected x.length=" + this.inputSize + " got " + x.length);
        }
        if (h.length != this.hidden) {
            throw new IllegalArgumentException("expected h.length=" + this.hidden + " got " + h.length);
        }
        int H = this.hidden;
        NeuralModel.matVec(this.wIh, x, this.bIh, this.gi, 3 * H, this.inputSize);
        NeuralModel.matVec(this.wHh, h, this.bHh, this.gh, 3 * H, H);

        for (int i = 0; i < H; i++) {
            float r = NeuralModel.sigmoid(this.gi[i] + this.gh[i]);
            float z = NeuralModel.sigmoid(this.gi[H + i] + this.gh[H + i]);
            float n = NeuralModel.tanh(this.gi[2 * H + i] + r * this.gh[2 * H + i]);
            this.hOut[i] = (1.0f - z) * n + z * h[i];
        }
        // Copy back into caller's hidden buffer so it's mutated in place.
        System.arraycopy(this.hOut, 0, h, 0, H);
        return h;
    }

    public static GruLayer read(ByteBuffer buf, int inputSize, int hidden) {
        float[] wIh = readFloats(buf, 3 * hidden * inputSize);
        float[] wHh = readFloats(buf, 3 * hidden * hidden);
        float[] bIh = readFloats(buf, 3 * hidden);
        float[] bHh = readFloats(buf, 3 * hidden);
        return new GruLayer(inputSize, hidden, wIh, wHh, bIh, bHh);
    }

    private static float[] readFloats(ByteBuffer buf, int n) {
        float[] arr = new float[n];
        for (int i = 0; i < n; i++) arr[i] = buf.getFloat();
        return arr;
    }
}
