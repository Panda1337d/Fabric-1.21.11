package ru.arizona.module.impl.combat.auraProcess.rotationProcess.neural;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Pure-Java forward pass of the encoder-decoder aim model trained in
 * {@code tools/neuro/}. No dependencies — reads the flat .bin produced by
 * {@code export_weights.py} and runs GRU + MLP head with manual matmuls.
 *
 * <p>Performance: with hidden=64, encoder over 24 ticks + 4 decode steps
 * costs ~1.2 million float multiplies per inference — sub-millisecond on CPU.
 */
public final class NeuralModel {
    private static final byte[] MAGIC = "NEURAIM\0".getBytes();

    private final int inputDim;
    private final int outputDim;
    private final int hidden;
    private final int encLayers;
    private final int decLayers;
    private final int pastTicks;
    private final int futureTicks;

    // Normalization scales (must match dataset.py).
    private final float yawDiffScale, pitchDiffScale, distScale, speedScale;
    private final float dyawScale, dpitchScale;

    private final GruLayer[] encoder;
    private final GruLayer[] decoder;
    private final float[] headW1; // (H, H), row-major
    private final float[] headB1; // (H,)
    private final float[] headW2; // (out, H)
    private final float[] headB2; // (out,)

    private NeuralModel(int inputDim, int outputDim, int hidden, int encL, int decL,
                        int past, int future, float[] scales,
                        GruLayer[] enc, GruLayer[] dec,
                        float[] hW1, float[] hB1, float[] hW2, float[] hB2) {
        this.inputDim = inputDim; this.outputDim = outputDim; this.hidden = hidden;
        this.encLayers = encL; this.decLayers = decL;
        this.pastTicks = past; this.futureTicks = future;
        this.yawDiffScale = scales[0]; this.pitchDiffScale = scales[1];
        this.distScale = scales[2]; this.speedScale = scales[3];
        this.dyawScale = scales[4]; this.dpitchScale = scales[5];
        this.encoder = enc; this.decoder = dec;
        this.headW1 = hW1; this.headB1 = hB1;
        this.headW2 = hW2; this.headB2 = hB2;
    }

    public int inputDim() { return this.inputDim; }
    public int outputDim() { return this.outputDim; }
    public int hidden() { return this.hidden; }
    public int pastTicks() { return this.pastTicks; }
    public int futureTicks() { return this.futureTicks; }
    public int encLayers() { return this.encLayers; }
    public int decLayers() { return this.decLayers; }

    public float yawDiffScale() { return this.yawDiffScale; }
    public float pitchDiffScale() { return this.pitchDiffScale; }
    public float distScale() { return this.distScale; }
    public float speedScale() { return this.speedScale; }
    public float dyawScale() { return this.dyawScale; }
    public float dpitchScale() { return this.dpitchScale; }

    /**
     * Encode a [pastTicks, inputDim] sequence into per-layer hidden states.
     * Returns float[encLayers][hidden].
     */
    public float[][] encode(float[][] past) {
        float[][] h = new float[this.encLayers][this.hidden];
        // Iterate timesteps; for each, propagate through layers.
        for (int t = 0; t < past.length; t++) {
            float[] x = past[t];
            for (int l = 0; l < this.encLayers; l++) {
                x = this.encoder[l].step(x, h[l]);
            }
        }
        return h;
    }

    /**
     * Single decoder step. Mutates {@code h} in place.
     * @param prevY previous output triplet, length outputDim
     * @param h     decoder hidden state per layer [decLayers][hidden]
     * @return predicted output, length outputDim
     */
    public float[] decodeStep(float[] prevY, float[][] h) {
        float[] x = prevY;
        for (int l = 0; l < this.decLayers; l++) {
            x = this.decoder[l].step(x, h[l]);
        }
        // Head: linear -> gelu -> linear.
        float[] mid = new float[this.hidden];
        matVec(this.headW1, x, this.headB1, mid, this.hidden, this.hidden);
        for (int i = 0; i < this.hidden; i++) {
            mid[i] = gelu(mid[i]);
        }
        float[] out = new float[this.outputDim];
        matVec(this.headW2, mid, this.headB2, out, this.outputDim, this.hidden);
        return out;
    }

    /**
     * Bridge encoder hidden state into a fresh decoder hidden tensor.
     * If encLayers != decLayers, uses last decLayers of encoder.
     */
    public float[][] bridgeHidden(float[][] encH) {
        float[][] h = new float[this.decLayers][this.hidden];
        int srcOff = Math.max(0, encH.length - this.decLayers);
        for (int l = 0; l < this.decLayers; l++) {
            int src = srcOff + l;
            if (src < encH.length) {
                System.arraycopy(encH[src], 0, h[l], 0, this.hidden);
            }
        }
        return h;
    }

    // ---- Loading -------------------------------------------------------

    public static NeuralModel load(Path file) throws IOException {
        return parseBytes(Files.readAllBytes(file), file.toString());
    }

    /**
     * Parse the model bytes IN MEMORY. Used by both the file-based
     * {@link #load(Path)} and the resource-based {@link #loadFromResource}
     * paths. Crucially, the byte array stays in heap only — no temp
     * file gets written to disk.
     *
     * @param bytes  serialised model data
     * @param origin a label for error messages (file path or resource
     *               name); never appears on disk
     */
    private static NeuralModel parseBytes(byte[] bytes, String origin) throws IOException {
        ByteBuffer buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);

        byte[] magic = new byte[8];
        buf.get(magic);
        for (int i = 0; i < 8; i++) {
            if (magic[i] != MAGIC[i]) {
                throw new IOException("Bad magic in " + origin);
            }
        }
        int version = buf.getInt();
        if (version != 1) throw new IOException("Unsupported version: " + version);

        int inputDim = buf.getInt();
        int outputDim = buf.getInt();
        int hidden = buf.getInt();
        int encL = buf.getInt();
        int decL = buf.getInt();
        int past = buf.getInt();
        int future = buf.getInt();

        float[] scales = new float[6];
        for (int i = 0; i < 6; i++) scales[i] = buf.getFloat();

        GruLayer[] enc = new GruLayer[encL];
        for (int l = 0; l < encL; l++) {
            int in = (l == 0) ? inputDim : hidden;
            enc[l] = GruLayer.read(buf, in, hidden);
        }
        GruLayer[] dec = new GruLayer[decL];
        for (int l = 0; l < decL; l++) {
            int in = (l == 0) ? outputDim : hidden;
            dec[l] = GruLayer.read(buf, in, hidden);
        }

        float[] hW1 = readFloats(buf, hidden * hidden);
        float[] hB1 = readFloats(buf, hidden);
        float[] hW2 = readFloats(buf, outputDim * hidden);
        float[] hB2 = readFloats(buf, outputDim);

        return new NeuralModel(inputDim, outputDim, hidden, encL, decL, past, future,
                scales, enc, dec, hW1, hB1, hW2, hB2);
    }

    /**
     * Loads the model from a classpath resource. Reads the bytes into
     * a heap buffer and parses them in place — the previous
     * implementation wrote a temp file to {@code %TEMP%\\aim_gru_<rand>.bin}
     * which exposed the entire decrypted model on disk for the
     * duration of every play session. Now everything stays in heap.
     */
    public static NeuralModel loadFromResource(String resource) throws IOException {
        try (InputStream in = NeuralModel.class.getResourceAsStream(resource)) {
            if (in == null) throw new IOException("resource not found: " + resource);
            byte[] bytes = in.readAllBytes();
            return parseBytes(bytes, resource);
        }
    }

    // ---- Math utilities -----------------------------------------------

    private static float[] readFloats(ByteBuffer buf, int n) {
        float[] arr = new float[n];
        for (int i = 0; i < n; i++) arr[i] = buf.getFloat();
        return arr;
    }

    /** out[i] = b[i] + sum_j W[i*cols+j] * x[j] */
    static void matVec(float[] W, float[] x, float[] b, float[] out, int rows, int cols) {
        for (int i = 0; i < rows; i++) {
            float acc = b[i];
            int off = i * cols;
            for (int j = 0; j < cols; j++) {
                acc += W[off + j] * x[j];
            }
            out[i] = acc;
        }
    }

    static float sigmoid(float x) {
        return (float) (1.0 / (1.0 + Math.exp(-x)));
    }

    static float tanh(float x) {
        return (float) Math.tanh(x);
    }

    /** Exact GELU using Abramowitz & Stegun erf approximation (max error ~1.5e-7). */
    static float gelu(float x) {
        return 0.5f * x * (1.0f + erf(x * 0.7071067811865475f));
    }

    static float erf(float x) {
        // A&S 7.1.26
        float a1 = 0.254829592f, a2 = -0.284496736f, a3 = 1.421413741f;
        float a4 = -1.453152027f, a5 = 1.061405429f, p = 0.3275911f;
        int sign = x < 0 ? -1 : 1;
        float ax = Math.abs(x);
        float t = 1.0f / (1.0f + p * ax);
        float y = 1.0f - (((((a5 * t + a4) * t) + a3) * t + a2) * t + a1) * t * (float) Math.exp(-ax * ax);
        return sign * y;
    }
}
