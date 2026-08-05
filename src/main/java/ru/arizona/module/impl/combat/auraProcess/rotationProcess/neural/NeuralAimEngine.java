package ru.arizona.module.impl.combat.auraProcess.rotationProcess.neural;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.LivingEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import ru.arizona.Arizona;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

/**
 * Per-tick aim predictor used by KillAura's "Neural" rotation mode.
 *
 * <p>Maintains a rolling buffer of {@link NeuralModel#pastTicks()} feature
 * vectors. Once full, every tick we run the encoder over the whole window and
 * decode {@link NeuralModel#futureTicks()} steps autoregressively. The first
 * predicted (dyaw, dpitch) drives rotation; subsequent click logits drive the
 * "удар наперёд" early-attack signal.
 */
public final class NeuralAimEngine {
    private static final NeuralAimEngine INSTANCE = new NeuralAimEngine();

    /** Where the runtime expects the binary if no resource is bundled. */
    public static final String DEFAULT_MODEL_FILENAME = "aim_gru.bin";

    private NeuralModel model;
    private FeatureBuilder features;
    private float[][] buffer;        // [pastTicks][inputDim]
    private int bufferLen;           // number of valid frames so far
    private int bufferHead;          // ring pointer (next write slot)

    private float[] lastDyaw;        // future_ticks predicted dyaw (real degrees)
    private float[] lastDpitch;      // ditto pitch
    private float[] lastClickLogit;  // raw logits
    private boolean hasPrediction;

    private long lastInferenceNs;
    private int loadAttempts;
    private boolean announcedLoad;
    private boolean announcedActive;
    private String lastError;
    private long predictionsServed;
    private long firstReadyEpochMs;

    private NeuralAimEngine() {}

    public static NeuralAimEngine get() { return INSTANCE; }

    /** True if a model is loaded and ready to use. */
    public boolean isReady() {
        return this.model != null;
    }

    public NeuralModel model() { return this.model; }

    public String getStatus() {
        if (this.model == null) {
            return this.lastError == null ? "Не загружено (попробуй .neuro engine reload)" : "Ошибка: " + this.lastError;
        }
        String warm = String.format(java.util.Locale.ROOT, "warmup %d/%d",
                Math.min(this.bufferLen, this.model.pastTicks()), this.model.pastTicks());
        if (!this.hasPrediction) {
            return String.format(java.util.Locale.ROOT,
                    "Загружено | %s | inferences=%d | модель ждёт буфер",
                    warm, this.predictionsServed);
        }
        float clk = this.maxClickProb();
        return String.format(java.util.Locale.ROOT,
                "АКТИВНА | inferences=%d | dyaw1=%.2f° dpitch1=%.2f° clickProb=%.2f | %.2fms",
                this.predictionsServed,
                this.lastDyaw[0], this.lastDpitch[0], clk,
                this.lastInferenceNs / 1_000_000.0);
    }

    public long predictionsServed() { return this.predictionsServed; }
    public Path lastModelPath() { return modelPath(); }

    /** Try to load the model. Safe to call multiple times. */
    public synchronized boolean tryLoad() {
        if (this.model != null) return true;
        this.loadAttempts++;
        Path p = modelPath();
        NeuralModel m = null;
        try {
            if (Files.exists(p)) {
                m = NeuralModel.load(p);
            } else {
                // Если файла нет на диске, пытаемся загрузить встроенную в jar модель
                m = NeuralModel.loadFromResource("/assets/arizona/aim_gru.bin");
            }
            this.model = m;
            this.features = new FeatureBuilder(m);
            this.buffer = new float[m.pastTicks()][m.inputDim()];
            this.bufferLen = 0;
            this.bufferHead = 0;
            this.lastDyaw = new float[m.futureTicks()];
            this.lastDpitch = new float[m.futureTicks()];
            this.lastClickLogit = new float[m.futureTicks()];
            this.hasPrediction = false;
            this.lastError = null;
            return true;
        } catch (IOException ex) {
            this.lastError = ex.getMessage();
            this.model = null;
            return false;
        }
    }

    /** Reset rolling state (call when target changes / module disabled). */
    public synchronized void reset() {
        this.bufferLen = 0;
        this.bufferHead = 0;
        this.hasPrediction = false;
        if (this.features != null) this.features.reset();
        if (this.lastDyaw != null) Arrays.fill(this.lastDyaw, 0.0f);
        if (this.lastDpitch != null) Arrays.fill(this.lastDpitch, 0.0f);
        if (this.lastClickLogit != null) Arrays.fill(this.lastClickLogit, 0.0f);
    }

    /**
     * Run inference for the current tick.
     * @param target           current aim target (may be null — engine still buffers)
     * @param attackedLastTick whether KillAura actually attacked on previous tick
     * @param curYaw           current silent/visible aim yaw (the frame the model lives in)
     * @param curPitch         current aim pitch
     * @return true if a prediction is available (window warmed up)
     */
    public synchronized boolean tick(LivingEntity target, boolean attackedLastTick,
                                     float curYaw, float curPitch) {
        if (this.model == null) return false;

        long t0 = System.nanoTime();

        // Instant Warmup v2 — "только что увидел цель"
        //
        // Старая версия дублировала текущий кадр × 24 раза. На обучении такого
        // окна НИКОГДА не было: 24 тика игрок неподвижен с целью точно в той же
        // позиции — это OOD-вход, GRU выдавала шум (отсюда 360-спины и затупы
        // на первом ударе после захвата).
        //
        // Новая версия повторяет ровно тот сценарий, который модель видела
        // тысячи раз в записях: 23 тика "цели не было" → 1 тик с целью.
        // zero_l штраф в train.py гарантирует что hidden state на no-target-окне
        // успокаивается к нулю → декодер стартует из обученной нулевой точки,
        // ровно как при честном прогреве 24 тиками.
        //
        // Это НЕ математика на выходе ротации (античит не видит). Это правильное
        // заполнение приватного входного буфера в обучающем распределении.
        if (this.bufferLen == 0) {
            // Снимаем prev-state FeatureBuilder, чтобы no-target-кадры не
            // заполнили его мусором — после прогрева восстановим, чтобы
            // первый РЕАЛЬНЫЙ dyaw/dpitch считался от настоящего prev-yaw.
            FeatureBuilder.PrevSnapshot snap = this.features.snapshot();
            float[] empty = this.features.build(null, false, curYaw, curPitch);
            this.features.restore(snap);

            int N = this.model.pastTicks();
            for (int i = 0; i < N - 1; i++) {
                this.buffer[i] = Arrays.copyOf(empty, empty.length);
            }
            float[] x = this.features.build(target, attackedLastTick, curYaw, curPitch);
            this.buffer[N - 1] = x;
            this.bufferLen = N;
            this.bufferHead = 0;
        } else {
            float[] x = this.features.build(target, attackedLastTick, curYaw, curPitch);
            this.buffer[this.bufferHead] = x;
            this.bufferHead = (this.bufferHead + 1) % this.model.pastTicks();
            if (this.bufferLen < this.model.pastTicks()) this.bufferLen++;
        }

        if (this.bufferLen < this.model.pastTicks()) {
            this.hasPrediction = false;
            this.lastInferenceNs = System.nanoTime() - t0;
            return false;
        }

        // Linearize ring buffer in temporal order.
        int N = this.model.pastTicks();
        float[][] past = new float[N][];
        int idx = this.bufferHead; // oldest is at head
        for (int i = 0; i < N; i++) {
            past[i] = this.buffer[idx];
            idx = (idx + 1) % N;
        }

        float[][] encH = this.model.encode(past);
        float[][] decH = this.model.bridgeHidden(encH);
        float[] prevY = new float[this.model.outputDim()];
        for (int k = 0; k < this.model.futureTicks(); k++) {
            float[] y = this.model.decodeStep(prevY, decH);
            this.lastDyaw[k] = y[0] * this.model.dyawScale();
            this.lastDpitch[k] = y[1] * this.model.dpitchScale();
            this.lastClickLogit[k] = y[2];
            prevY = y;
        }
        this.hasPrediction = true;
        this.predictionsServed++;
        if (this.firstReadyEpochMs == 0L) {
            this.firstReadyEpochMs = System.currentTimeMillis();
        }
        if (!this.announcedActive) {
            this.announcedActive = true;
        }
        this.lastInferenceNs = System.nanoTime() - t0;
        return true;
    }

    /** Линеаризация буфера и запуск инференса GRU (encode → bridge → decode). */
    private void runInference() {
        int N = this.model.pastTicks();
        float[][] past = new float[N][];
        int idx = this.bufferHead;
        for (int i = 0; i < N; i++) {
            past[i] = this.buffer[idx];
            idx = (idx + 1) % N;
        }
        float[][] encH = this.model.encode(past);
        float[][] decH = this.model.bridgeHidden(encH);
        float[] prevY = new float[this.model.outputDim()];
        for (int k = 0; k < this.model.futureTicks(); k++) {
            float[] y = this.model.decodeStep(prevY, decH);
            this.lastDyaw[k] = y[0] * this.model.dyawScale();
            this.lastDpitch[k] = y[1] * this.model.dpitchScale();
            this.lastClickLogit[k] = y[2];
            prevY = y;
        }
        this.hasPrediction = true;
    }

    /** Drop loaded model — used by `.neuro engine reload` to pick up new .bin. */
    public synchronized void unload() {
        this.model = null;
        this.features = null;
        this.buffer = null;
        this.bufferLen = 0;
        this.bufferHead = 0;
        this.hasPrediction = false;
        this.predictionsServed = 0L;
        this.firstReadyEpochMs = 0L;
        this.lastError = null;
        this.announcedLoad = false;
        this.announcedActive = false;
    }

    private static void chat(Formatting color, String msg) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null) return;
        mc.execute(() -> {
            if (mc.player == null) return;
            mc.player.sendMessage(Text.literal("[Neural] ").formatted(Formatting.LIGHT_PURPLE)
                    .append(Text.literal(msg).formatted(color)), false);
        });
    }

    public boolean hasPrediction() { return this.hasPrediction; }

    public float predictedDyaw(int step) {
        return this.hasPrediction ? this.lastDyaw[stepIndex(step)] : 0.0f;
    }

    public float predictedDpitch(int step) {
        return this.hasPrediction ? this.lastDpitch[stepIndex(step)] : 0.0f;
    }

    public float predictedClickProb(int step) {
        if (!this.hasPrediction) return 0.0f;
        float l = this.lastClickLogit[stepIndex(step)];
        return (float) (1.0 / (1.0 + Math.exp(-l)));
    }

    /** Highest click probability across the lookahead horizon (k=1..K). */
    public float maxClickProb() {
        if (!this.hasPrediction) return 0.0f;
        float best = 0.0f;
        for (int i = 0; i < this.lastClickLogit.length; i++) {
            float p = (float) (1.0 / (1.0 + Math.exp(-this.lastClickLogit[i])));
            if (p > best) best = p;
        }
        return best;
    }

    private int stepIndex(int step) {
        // step is 1-based: step+1 is index 0.
        int i = step - 1;
        if (i < 0) i = 0;
        if (i >= this.model.futureTicks()) i = this.model.futureTicks() - 1;
        return i;
    }

    /** Where the engine looks for the model file. */
    public static Path modelPath() {
        return Arizona.get.getRoot().toPath().resolve("neural").resolve(DEFAULT_MODEL_FILENAME);
    }

    public long lastInferenceNs() { return this.lastInferenceNs; }
}
