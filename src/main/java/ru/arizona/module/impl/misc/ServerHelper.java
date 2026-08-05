package ru.arizona.module.impl.misc;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderPipeline.Snippet;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.vertex.VertexFormat.DrawMode;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderSetup;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.network.packet.s2c.play.PlaySoundFromEntityS2CPacket;
import net.minecraft.network.packet.s2c.play.PlaySoundS2CPacket;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ru.arizona.event.EventInit;
import ru.arizona.event.impl.EventPacket;
import ru.arizona.event.player.EventMotion;
import ru.arizona.event.render.EventRender3D;
import ru.arizona.module.api.Category;
import ru.arizona.module.api.IModule;
import ru.arizona.module.api.Module;
import ru.arizona.module.api.setting.impl.BindSettings;
import ru.arizona.module.api.setting.impl.BooleanSetting;
import ru.arizona.module.api.setting.impl.ModeSetting;
import ru.arizona.util.other.StopWatchShadow;
import ru.arizona.util.render.core.Renderer2D;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;

@IModule(
        name = "Assist",
        description = "Item-bind helper with ClickPearl-style legit swap.",
        category = Category.Misc,
        bind = -1
)
@Environment(EnvType.CLIENT)
public class ServerHelper extends Module {

    private static final Logger LOGGER = LoggerFactory.getLogger("Arizona/Assist");

    // ------------------------------------------------------------------
    // Константы
    // ------------------------------------------------------------------

    /** Слоты инвентаря игрока (без хотбара), совпадают с индексами PlayerScreenHandler. */
    private static final int INV_FIRST = 9;
    private static final int INV_LAST_EXCLUSIVE = 36;

    private static final long CYCLE_TIMEOUT_MS = 1500L;
    private static final long RESTORE_INTERVAL_MS = 60L;
    private static final long RESTORE_DEADLINE_MS = 2000L;
    private static final int RESTORE_MAX_ATTEMPTS = 8;
    private static final int SWAP_MAX_ATTEMPTS = 3;
    private static final long TRIGGER_COOLDOWN_MS = 120L;

    private static final long LEGIT_SWAP_DELAY_MS = 35L;
    private static final long LEGIT_USE_DELAY_MS = 35L;

    private static final long STUN_DURATION_MS = 15_000L;
    private static final long STUN_FADE_IN_MS = 350L;
    private static final long STUN_FADE_OUT_MS = 1200L;
    private static final double STUN_MAX_DISTANCE = 64.0D;
    private static final double STUN_MERGE_DISTANCE_SQ = 9.0D;
    private static final int STUN_MAX_MARKS = 16;
    private static final float STUN_AREA_SIZE = 30.0F;

    private static final int STUN_FILL_COLOR = 0x14FFFFFF;
    private static final int STUN_GLOW_COLOR = 0x18FFFFFF;
    private static final int STUN_EDGE_COLOR = 0xD8FFFFFF;
    private static final int STUN_TEXT_COLOR = 0xFFFFFFFF;
    private static final int STUN_TEXT_URGENT_COLOR = 0xFFFFCCCC;
    private static final int LIGHT_RED = 0xFFFF6060;

    /** Скорость появления/исчезания визуала, единиц альфы в секунду. */
    private static final float VIZ_ANIM_PER_SECOND = 6.0F;

    private static final double LINE_WIDTH_SCALE = 0.00120D;
    private static final double MIN_LINE_WIDTH = 0.0090D;
    private static final double MAX_LINE_WIDTH = 0.075D;

    private static final Identifier SOUND_STUN_ID = Identifier.of("minecraft", "block.beacon.deactivate");

    private static final RenderPipeline QUAD_PIPELINE = RenderPipelines.register(
            RenderPipeline.builder(new Snippet[]{RenderPipelines.POSITION_COLOR_SNIPPET})
                    .withLocation(Identifier.of("arizona", "pipeline/assist_quad"))
                    .withVertexFormat(VertexFormats.POSITION_COLOR, DrawMode.QUADS)
                    .withCull(false)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withBlend(BlendFunction.TRANSLUCENT)
                    .build()
    );

    private static final RenderLayer QUAD_LAYER = RenderLayer.of(
            "arizona_assist_quad",
            RenderSetup.builder(QUAD_PIPELINE)
                    .translucent()
                    // Один стан-маркер ~600 вершин по 16 байт; берём с запасом.
                    .expectedBufferSize(1 << 18)
                    .build()
    );

    private static final int SERVER_FUNTIME = 1;
    private static final int SERVER_HOLYWORLD = 2;
    private static final int SERVER_BOTH = SERVER_FUNTIME | SERVER_HOLYWORLD;

    public boolean isBypassing() {
        return isBypassing();
    }

    private enum VisualType { NONE, CUBE, RING, SIDE_PLAST }

    private enum Phase { IDLE, SELECT, SWAP_TO_HAND, USE, FINISH }

    // ------------------------------------------------------------------
    // Описание бинда
    // ------------------------------------------------------------------

    private static final class Entry {
        private final BindSettings bind;
        private final Item item;
        private final int servers;
        private final VisualType vizType;
        private final float vizSize;
        private final boolean vizCenterY;
        private final boolean themed;
        private final int vizColor;
        /** true — предмет ставится/применяется по блоку, поэтому interactBlock пропускаем. */
        private final boolean directUseOnly;
        /** Заранее созданный стак для проверки кулдауна (без аллокаций в кадре). */
        private final ItemStack cooldownStack;

        // Кэш состояния, обновляется раз в тик.
        private boolean pressed;
        private boolean available;
        private boolean ready;
        private float vizAlpha;

        private Entry(BindSettings bind, Item item, int servers, VisualType vizType, float vizSize,
                      boolean themed, int vizColor, boolean directUseOnly) {
            this.bind = bind;
            this.item = item;
            this.servers = servers;
            this.vizType = vizType;
            this.vizSize = vizSize;
            this.vizCenterY = vizSize > 5.0F;
            this.themed = themed;
            this.vizColor = vizColor;
            this.directUseOnly = directUseOnly;
            this.cooldownStack = item.getDefaultStack();
        }
    }

    // ------------------------------------------------------------------
    // Настройки
    // ------------------------------------------------------------------

    public final ModeSetting server = new ModeSetting("Сервер", "FunTime", "FunTime", "HolyWorld");
    private final ModeSetting mode = new ModeSetting("Режим", "Legit", "Instant", "Legit");

    private final BindSettings disorientKey = new BindSettings("Дезориент", -1).hidden(() -> !this.server.is("FunTime"));
    private final BindSettings trapKey      = new BindSettings("Трапка", -1).hidden(() -> !this.server.is("FunTime"));
    private final BindSettings tornadoKey   = new BindSettings("Смерч", -1).hidden(() -> !this.server.is("FunTime"));
    private final BindSettings plastKey     = new BindSettings("Пласт", -1).hidden(() -> !this.server.is("FunTime"));
    private final BindSettings auraKey      = new BindSettings("Божья аура", -1).hidden(() -> !this.server.is("FunTime"));
    private final BindSettings dustKey      = new BindSettings("Явная пыль", -1).hidden(() -> !this.server.is("FunTime"));
    private final BindSettings snowKey      = new BindSettings("Ком снега", -1);
    private final BindSettings stunKey      = new BindSettings("Стан", -1).hidden(() -> !this.server.is("HolyWorld"));
    private final BindSettings bombKey      = new BindSettings("Взрывная штучка", -1).hidden(() -> !this.server.is("HolyWorld"));
    private final BindSettings hwTrapKey    = new BindSettings("HW Трапка", -1).hidden(() -> !this.server.is("HolyWorld"));
    private final BindSettings boomTrapKey  = new BindSettings("Взрывная трапка", -1).hidden(() -> !this.server.is("HolyWorld"));
    private final BindSettings goalKey      = new BindSettings("Прощальный гул", -1).hidden(() -> !this.server.is("HolyWorld"));
    private final BindSettings backpackKey  = new BindSettings("Рюкзак", -1).hidden(() -> !this.server.is("HolyWorld"));

    private final BooleanSetting stunESP = new BooleanSetting("Показ стана", true);

    // ------------------------------------------------------------------
    // Состояние
    // ------------------------------------------------------------------

    private final List<Entry> entries = new ArrayList<>();
    /** Пишется из сетевого потока, читается из тика и рендера. */
    private final CopyOnWriteArrayList<StunMark> activeStuns = new CopyOnWriteArrayList<>();

    private final StopWatchShadow phaseTimer = new StopWatchShadow();
    private Phase phase = Phase.IDLE;
    private long delayMs;

    private int savedSlot = -1;
    private int sourceSlot = -1;
    private boolean fromInventory;
    private Item targetItem;
    private Entry activeEntry;
    private long cycleStartMs;
    private int swapAttempts;
    private long lastTriggerMs;

    // Отложенный возврат — живёт независимо от машины фаз.
    private boolean restorePending;
    private Item restoreItem;
    private int restoreHotbarSlot = -1;
    private int restoreSourceSlot = -1;
    private long restoreStartMs;
    private long restoreLastTryMs;
    private int restoreAttempts;

    private ClientWorld lastWorld;
    private long lastFrameMs;
    private boolean soundLookupFailedLogged;

    public ServerHelper() {
        this.entries.add(new Entry(this.disorientKey, Items.ENDER_EYE,            SERVER_FUNTIME,   VisualType.RING,       10.0F, false, LIGHT_RED, false));
        this.entries.add(new Entry(this.trapKey,      Items.NETHERITE_SCRAP,      SERVER_FUNTIME,   VisualType.CUBE,        1.99F, true,  0,         false));
        this.entries.add(new Entry(this.tornadoKey,   Items.FIRE_CHARGE,          SERVER_FUNTIME,   VisualType.RING,       10.0F, false, LIGHT_RED, true));
        this.entries.add(new Entry(this.plastKey,     Items.DRIED_KELP,           SERVER_FUNTIME,   VisualType.SIDE_PLAST,  0.0F, true,  0,         false));
        this.entries.add(new Entry(this.auraKey,      Items.PHANTOM_MEMBRANE,     SERVER_FUNTIME,   VisualType.NONE,        0.0F, true,  0,         false));
        this.entries.add(new Entry(this.dustKey,      Items.SUGAR,                SERVER_FUNTIME,   VisualType.RING,       10.0F, false, LIGHT_RED, false));
        this.entries.add(new Entry(this.snowKey,      Items.SNOWBALL,             SERVER_BOTH,      VisualType.NONE,        0.0F, true,  0,         true));
        this.entries.add(new Entry(this.stunKey,      Items.NETHER_STAR,          SERVER_HOLYWORLD, VisualType.CUBE,       30.0F, false, LIGHT_RED, false));
        this.entries.add(new Entry(this.bombKey,      Items.FIRE_CHARGE,          SERVER_HOLYWORLD, VisualType.RING,        5.0F, true,  0,         true));
        this.entries.add(new Entry(this.hwTrapKey,    Items.POPPED_CHORUS_FRUIT,  SERVER_HOLYWORLD, VisualType.CUBE,        1.99F, true, 0,         false));
        this.entries.add(new Entry(this.boomTrapKey,  Items.PRISMARINE_SHARD,     SERVER_HOLYWORLD, VisualType.CUBE,        3.99F, false, LIGHT_RED, false));
        this.entries.add(new Entry(this.goalKey,      Items.FIREWORK_STAR,        SERVER_HOLYWORLD, VisualType.NONE,        0.0F, true,  0,         false));
        this.entries.add(new Entry(this.backpackKey,  Items.MAGENTA_SHULKER_BOX,  SERVER_HOLYWORLD, VisualType.NONE,        0.0F, true,  0,         true));

        this.addSettings(this.server, this.mode, this.stunESP);
        for (Entry entry : this.entries) {
            this.addSettings(entry.bind);
        }
    }

    // ------------------------------------------------------------------
    // Жизненный цикл
    // ------------------------------------------------------------------

    @Override
    public void onEnable() {
        super.onEnable();
        this.resetCycle();
        this.clearBindCache();
        this.activeStuns.clear();
        this.lastWorld = mc.world;
        this.lastFrameMs = System.currentTimeMillis();
        // restorePending намеренно сохраняется: если модуль выключили посреди
        // возврата и включили снова, задача доигрывается.
    }

    @Override
    public void onDisable() {
        // Одна синхронная попытка вернуть предмет; состояние задачи не стираем,
        // чтобы возврат доигрался при повторном включении.
        this.forceRestoreNow();
        this.resetCycle();
        this.clearBindCache();
        this.activeStuns.clear();
        super.onDisable();
    }

    @EventInit
    public void onTick(EventMotion event) {
        if (mc.player == null || mc.world == null || mc.interactionManager == null) {
            // Временный null (респавн/загрузка) не должен убивать задачу возврата.
            this.resetCycle();
            this.clearBindCache();
            return;
        }

        if (this.lastWorld != mc.world) {
            this.lastWorld = mc.world;
            this.activeStuns.clear();
            this.resetCycle();
            this.clearRestore();
            this.clearBindCache();
            return;
        }

        this.pruneExpiredStuns();
        this.pollBinds();

        if (this.restorePending) {
            this.tickRestore();
        }

        if (this.phase == Phase.IDLE) {
            this.handleInput();
            return;
        }

        if (System.currentTimeMillis() - this.cycleStartMs > CYCLE_TIMEOUT_MS) {
            this.safeAbort();
            return;
        }

        if (mc.currentScreen != null) {
            this.safeAbort();
            return;
        }

        if (!this.phaseTimer.hasTimeElapsed(this.delayMs)) {
            return;
        }

        this.processTick();
    }

    private boolean instant() {
        return this.mode.is("Instant");
    }

    private void startPhase(Phase newPhase, long ms) {
        this.phase = newPhase;
        this.delayMs = this.instant() ? 0L : ms;
        this.phaseTimer.reset();
    }

    // ------------------------------------------------------------------
    // Ввод
    // ------------------------------------------------------------------

    /** Один опрос GLFW и инвентаря за тик; рендер использует только кэш. */
    private void pollBinds() {
        boolean focused = mc.isWindowFocused();
        boolean screenOpen = mc.currentScreen != null;
        int activeServer = this.activeServer();

        for (Entry entry : this.entries) {
            boolean serverOk = (entry.servers & activeServer) != 0;
            entry.pressed = serverOk && focused && !screenOpen && this.isBindPressed(entry.bind.get());

            if (!serverOk) {
                entry.available = false;
                entry.ready = false;
                continue;
            }

            entry.available = this.findItemInHotbar(entry.item) != -1
                    || this.findItemInInventory(entry.item) != -1;
            entry.ready = entry.available
                    && !mc.player.getItemCooldownManager().isCoolingDown(entry.cooldownStack);
        }
    }

    private void clearBindCache() {
        for (Entry entry : this.entries) {
            entry.pressed = false;
            entry.available = false;
            entry.ready = false;
        }
    }

    private int activeServer() {
        return this.server.is("HolyWorld") ? SERVER_HOLYWORLD : SERVER_FUNTIME;
    }

    private void handleInput() {
        if (mc.currentScreen != null || this.restorePending) {
            return;
        }

        long now = System.currentTimeMillis();
        if (now - this.lastTriggerMs < TRIGGER_COOLDOWN_MS) {
            return;
        }

        for (Entry entry : this.entries) {
            // Срабатывание по нажатию, а не по отпусканию: без задержки на удержание.
            if (entry.pressed && entry.available) {
                this.lastTriggerMs = now;
                this.triggerItem(entry);
                return;
            }
        }
    }

    private void triggerItem(Entry entry) {
        if (mc.player == null || mc.interactionManager == null || mc.getNetworkHandler() == null) {
            return;
        }

        this.activeEntry = entry;
        this.targetItem = entry.item;
        this.savedSlot = mc.player.getInventory().getSelectedSlot();
        this.swapAttempts = 0;
        this.cycleStartMs = System.currentTimeMillis();

        int hotbarSlot = this.findItemInHotbar(entry.item);
        if (hotbarSlot != -1) {
            this.sourceSlot = hotbarSlot;
            this.fromInventory = false;
            this.selectSlot(hotbarSlot);
            // Пакет выбора слота уже отправлен, но даём фазу SELECT: порядок
            // пакетов гарантирован, а таймингом управляет режим.
            this.startPhase(Phase.SELECT, LEGIT_SWAP_DELAY_MS);
            return;
        }

        int invSlot = this.findItemInInventory(entry.item);
        if (invSlot == -1) {
            this.resetCycle();
            return;
        }

        this.sourceSlot = invSlot;
        this.fromInventory = true;
        this.startPhase(Phase.SWAP_TO_HAND, 0L);
    }

    /** Переключение слота с немедленной отправкой пакета — сервер не отстаёт. */
    private void selectSlot(int slot) {
        if (mc.player == null || slot < 0 || slot > 8) {
            return;
        }
        if (mc.player.getInventory().getSelectedSlot() == slot) {
            return;
        }
        mc.player.getInventory().setSelectedSlot(slot);
        if (mc.getNetworkHandler() != null) {
            mc.getNetworkHandler().sendPacket(new UpdateSelectedSlotC2SPacket(slot));
        }
    }

    private void processTick() {
        if (mc.player == null || mc.interactionManager == null || mc.getNetworkHandler() == null) {
            this.safeAbort();
            return;
        }

        switch (this.phase) {
            case SELECT -> this.startPhase(Phase.USE, 0L);

            case SWAP_TO_HAND -> {
                if (!this.canSwapNow()) {
                    this.safeAbort();
                    return;
                }
                // Предмет, который лежит в целевом слоте хотбара, запоминаем ДО свапа.
                Item saved = mc.player.getInventory().getStack(this.savedSlot).getItem();
                if (!this.doSwap(this.sourceSlot, this.savedSlot)) {
                    this.safeAbort();
                    return;
                }
                this.armRestore(saved);
                this.swapAttempts++;
                this.startPhase(Phase.USE, LEGIT_SWAP_DELAY_MS);
            }

            case USE -> {
                ItemStack hand = mc.player.getMainHandStack();
                if (hand.isEmpty() || hand.getItem() != this.targetItem) {
                    // Свап/переключение не применилось — повторяем, а не жмём вслепую.
                    if (this.fromInventory && this.swapAttempts < SWAP_MAX_ATTEMPTS) {
                        this.startPhase(Phase.SWAP_TO_HAND, 30L);
                    } else {
                        this.safeAbort();
                    }
                    return;
                }
                this.useHeldItem(this.activeEntry != null && this.activeEntry.directUseOnly);
                this.startPhase(Phase.FINISH, LEGIT_USE_DELAY_MS);
            }

            case FINISH -> {
                if (this.fromInventory) {
                    this.tickRestore();
                } else if (this.savedSlot >= 0 && this.sourceSlot != this.savedSlot) {
                    this.selectSlot(this.savedSlot);
                }
                this.resetCycle();
            }

            default -> this.resetCycle();
        }
    }

    private void useHeldItem(boolean directUseOnly) {
        if (mc.interactionManager == null || mc.player == null || mc.getNetworkHandler() == null) {
            return;
        }

        boolean wasSprinting = mc.player.isSprinting();
        if (wasSprinting) {
            // Клиентское состояние меняем вместе с пакетом, иначе десинк.
            mc.player.setSprinting(false);
            mc.getNetworkHandler().sendPacket(
                    new ClientCommandC2SPacket(mc.player, ClientCommandC2SPacket.Mode.STOP_SPRINTING));
        }

        boolean used = false;
        HitResult target = mc.crosshairTarget;
        if (!directUseOnly && target != null) {
            if (target.getType() == HitResult.Type.BLOCK) {
                ActionResult result = mc.interactionManager.interactBlock(
                        mc.player, Hand.MAIN_HAND, (BlockHitResult) target);
                used = result.isAccepted();
            } else if (target.getType() == HitResult.Type.ENTITY) {
                ActionResult result = mc.interactionManager.interactEntity(
                        mc.player, ((EntityHitResult) target).getEntity(), Hand.MAIN_HAND);
                used = result.isAccepted();
            }
        }

        if (!used) {
            // interactItem сам выполняет swingHand при успехе — вручную не дублируем.
            mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND);
        }

        if (wasSprinting) {
            mc.player.setSprinting(true);
            mc.getNetworkHandler().sendPacket(
                    new ClientCommandC2SPacket(mc.player, ClientCommandC2SPacket.Mode.START_SPRINTING));
        }
    }

    // ------------------------------------------------------------------
    // Отложенный возврат
    // ------------------------------------------------------------------

    private void armRestore(Item originalItem) {
        if (originalItem == null || originalItem == Items.AIR) {
            // Слот был пуст — возвращать нечего.
            this.clearRestore();
            return;
        }
        this.restorePending = true;
        this.restoreItem = originalItem;
        this.restoreHotbarSlot = this.savedSlot;
        this.restoreSourceSlot = this.sourceSlot;
        this.restoreStartMs = System.currentTimeMillis();
        this.restoreLastTryMs = 0L;
        this.restoreAttempts = 0;
    }

    private void tickRestore() {
        if (!this.restorePending || mc.player == null || mc.interactionManager == null) {
            return;
        }
        if (this.restoreHotbarSlot < 0 || this.restoreHotbarSlot > 8 || this.restoreItem == null) {
            this.clearRestore();
            return;
        }

        long now = System.currentTimeMillis();

        ItemStack inHotbar = mc.player.getInventory().getStack(this.restoreHotbarSlot);
        if (!inHotbar.isEmpty() && inHotbar.getItem() == this.restoreItem) {
            this.clearRestore();
            return;
        }

        if (now - this.restoreStartMs > RESTORE_DEADLINE_MS || this.restoreAttempts >= RESTORE_MAX_ATTEMPTS) {
            LOGGER.debug("Assist: возврат {} не удался за {} попыток",
                    this.restoreItem, this.restoreAttempts);
            this.clearRestore();
            return;
        }

        if (now - this.restoreLastTryMs < RESTORE_INTERVAL_MS || !this.canSwapNow()) {
            return;
        }

        int from = this.restoreSourceSlot;
        ItemStack atSource = isInventorySlot(from)
                ? mc.player.getInventory().getStack(from)
                : ItemStack.EMPTY;

        if (atSource.isEmpty() || atSource.getItem() != this.restoreItem) {
            from = this.findItemInInventory(this.restoreItem);
            if (from == -1) {
                this.clearRestore();
                return;
            }
            this.restoreSourceSlot = from;
        }

        this.restoreLastTryMs = now;
        this.restoreAttempts++;
        this.doSwap(from, this.restoreHotbarSlot);
    }

    /** Синхронная попытка возврата (выключение модуля). Состояние не стирается. */
    private void forceRestoreNow() {
        if (!this.restorePending) {
            return;
        }
        this.restoreLastTryMs = 0L;
        this.tickRestore();
    }

    private void clearRestore() {
        this.restorePending = false;
        this.restoreItem = null;
        this.restoreHotbarSlot = -1;
        this.restoreSourceSlot = -1;
        this.restoreAttempts = 0;
        this.restoreLastTryMs = 0L;
        this.restoreStartMs = 0L;
    }

    /** Прерывание цикла БЕЗ потери задачи возврата. */
    private void safeAbort() {
        if (mc.player != null && this.savedSlot >= 0 && this.savedSlot <= 8) {
            this.selectSlot(this.savedSlot);
        }
        this.resetCycle();
    }

    private void resetCycle() {
        this.phase = Phase.IDLE;
        this.delayMs = 0L;
        this.fromInventory = false;
        this.sourceSlot = -1;
        this.savedSlot = -1;
        this.targetItem = null;
        this.activeEntry = null;
        this.swapAttempts = 0;
    }

    private boolean canSwapNow() {
        return mc.player != null
                && mc.interactionManager != null
                && mc.player.currentScreenHandler == mc.player.playerScreenHandler;
    }

    private static boolean isInventorySlot(int slot) {
        return slot >= INV_FIRST && slot < INV_LAST_EXCLUSIVE;
    }

    /**
     * Обмен слота инвентаря (9..35) с ячейкой хотбара через SlotActionType.SWAP.
     * Индексы 9..35 совпадают у Inventory и PlayerScreenHandler; хотбар в handler — 36..44,
     * поэтому он передаётся не как слот, а как номер «кнопки» 0..8.
     */
    private boolean doSwap(int inventorySlot, int hotbarIndex) {
        if (!this.canSwapNow() || !isInventorySlot(inventorySlot) || hotbarIndex < 0 || hotbarIndex > 8) {
            return false;
        }
        mc.interactionManager.clickSlot(
                mc.player.playerScreenHandler.syncId,
                inventorySlot,
                hotbarIndex,
                SlotActionType.SWAP,
                mc.player
        );
        return true;
    }

    private int findItemInHotbar(Item item) {
        for (int i = 0; i < 9; i++) {
            ItemStack stack = mc.player.getInventory().getStack(i);
            if (!stack.isEmpty() && stack.getItem() == item) {
                return i;
            }
        }
        return -1;
    }

    private int findItemInInventory(Item item) {
        for (int i = INV_FIRST; i < INV_LAST_EXCLUSIVE; i++) {
            ItemStack stack = mc.player.getInventory().getStack(i);
            if (!stack.isEmpty() && stack.getItem() == item) {
                return i;
            }
        }
        return -1;
    }

    private boolean isBindPressed(int bind) {
        if (bind == -1 || mc.getWindow() == null) {
            return false;
        }
        long handle = mc.getWindow().getHandle();
        if (bind <= -100) {
            return GLFW.glfwGetMouseButton(handle, -100 - bind) == GLFW.GLFW_PRESS;
        }
        return GLFW.glfwGetKey(handle, bind) == GLFW.GLFW_PRESS;
    }

    // ------------------------------------------------------------------
    // Пакеты / стан
    // ------------------------------------------------------------------

    @EventInit
    public void onPacket(EventPacket event) {
        if (!this.stunESP.get() || event.getType() != EventPacket.Type.RECEIVE) {
            return;
        }

        Identifier soundId;
        double sx;
        double sy;
        double sz;

        if (event.getPacket() instanceof PlaySoundS2CPacket sound) {
            soundId = soundIdOf(sound.getSound().value());
            sx = sound.getX();
            sy = sound.getY();
            sz = sound.getZ();
        } else if (event.getPacket() instanceof PlaySoundFromEntityS2CPacket sound) {
            ClientWorld world = mc.world;
            if (world == null) {
                return;
            }
            Entity entity = world.getEntityById(sound.getEntityId());
            if (entity == null) {
                return;
            }
            soundId = soundIdOf(sound.getSound().value());
            sx = entity.getX();
            sy = entity.getY();
            sz = entity.getZ();
        } else {
            return;
        }

        if (soundId == null || !SOUND_STUN_ID.equals(soundId) || mc.player == null) {
            return;
        }
        if (mc.player.squaredDistanceTo(sx, sy, sz) > STUN_MAX_DISTANCE * STUN_MAX_DISTANCE) {
            return;
        }

        Vec3d pos = new Vec3d(sx, sy, sz);
        long now = System.currentTimeMillis();

        // Звук приходит с квантованными координатами — объединяем близкие маркеры.
        for (StunMark mark : this.activeStuns) {
            if (mark.pos.squaredDistanceTo(pos) <= STUN_MERGE_DISTANCE_SQ) {
                mark.startMs = now;
                return;
            }
        }

        if (this.activeStuns.size() >= STUN_MAX_MARKS) {
            return;
        }
        this.activeStuns.add(new StunMark(pos, now));
    }

    private Identifier soundIdOf(SoundEvent event) {
        if (event == null) {
            return null;
        }
        try {
            return event.id();
        } catch (RuntimeException e) {
            if (!this.soundLookupFailedLogged) {
                this.soundLookupFailedLogged = true;
                LOGGER.warn("Assist: не удалось прочитать id звука, стан-ESP отключён", e);
            }
            return null;
        }
    }

    private void pruneExpiredStuns() {
        if (this.activeStuns.isEmpty()) {
            return;
        }
        long now = System.currentTimeMillis();
        this.activeStuns.removeIf(mark -> now - mark.startMs >= STUN_DURATION_MS);
    }

    private static final class StunMark {
        private final Vec3d pos;
        private volatile long startMs;

        private StunMark(Vec3d pos, long startMs) {
            this.pos = pos;
            this.startMs = startMs;
        }
    }

    // ------------------------------------------------------------------
    // Рендер
    // ------------------------------------------------------------------

    @EventInit
    public void onRender3D(EventRender3D event) {
        if (mc.player == null || mc.world == null || mc.gameRenderer == null) {
            return;
        }
        Camera camera = mc.gameRenderer.getCamera();
        if (camera == null) {
            return;
        }

        long now = System.currentTimeMillis();
        float deltaSeconds = MathHelper.clamp((now - this.lastFrameMs) / 1000.0F, 0.0F, 0.25F);
        this.lastFrameMs = now;

        Vec3d cameraPos = camera.getCameraPos();
        MatrixStack matrices = event.getMatrixStack();
        VertexConsumerProvider.Immediate consumers = mc.getBufferBuilders().getEntityVertexConsumers();
        VertexConsumer consumer = consumers.getBuffer(QUAD_LAYER);
        boolean drew = false;

        float tickDelta = MathHelper.clamp(event.getTickDelta(), 0.0F, 1.0F);
        Vec3d playerPos = new Vec3d(
                MathHelper.lerp(tickDelta, mc.player.lastRenderX, mc.player.getX()),
                MathHelper.lerp(tickDelta, mc.player.lastRenderY, mc.player.getY()),
                MathHelper.lerp(tickDelta, mc.player.lastRenderZ, mc.player.getZ())
        );
        float playerYaw = mc.player.getYaw(tickDelta);
        float playerPitch = mc.player.getPitch(tickDelta);

        boolean screenOpen = mc.currentScreen != null;

        for (Entry entry : this.entries) {
            if (entry.vizType == VisualType.NONE) {
                entry.vizAlpha = 0.0F;
                continue;
            }

            float target = (entry.pressed && entry.ready && !screenOpen) ? 1.0F : 0.0F;
            entry.vizAlpha = animateAlpha(entry.vizAlpha, target, deltaSeconds);
            if (entry.vizAlpha <= 0.001F) {
                continue;
            }

            float eased = easeOutCubic(MathHelper.clamp(entry.vizAlpha, 0.0F, 1.0F));
            int color = (entry.themed ? Renderer2D.ColorUtil.getMainColor(1, 1) : entry.vizColor)
                    | 0xFF000000;

            switch (entry.vizType) {
                case CUBE -> {
                    renderVizCube(consumer, matrices, cameraPos, playerPos,
                            entry.vizSize, entry.vizCenterY, color, eased, now);
                    drew = true;
                }
                case RING -> {
                    renderVizRing(consumer, matrices, cameraPos, playerPos, entry.vizSize, color, eased);
                    drew = true;
                }
                case SIDE_PLAST -> {
                    renderVizSidePlast(consumer, matrices, cameraPos, playerPos,
                            playerYaw, playerPitch, color, eased);
                    drew = true;
                }
                default -> { }
            }
        }

        if (this.stunESP.get()) {
            for (StunMark mark : this.activeStuns) {
                long elapsed = now - mark.startMs;
                if (elapsed < 0L || elapsed >= STUN_DURATION_MS) {
                    continue;
                }
                float fade = stunFade(elapsed);
                if (fade <= 0.0F) {
                    continue;
                }
                float pulse = 0.92F + 0.08F * (float) Math.sin(elapsed / 220.0D);
                renderStunCube(consumer, matrices, cameraPos, mark.pos, fade, pulse);
                renderStunTimer(consumer, matrices, camera, cameraPos, mark.pos,
                        (STUN_DURATION_MS - elapsed) / 1000.0F, fade);
                drew = true;
            }
        }

        if (drew) {
            consumers.draw(QUAD_LAYER);
        }
    }

    private static float stunFade(long elapsed) {
        float fadeIn = MathHelper.clamp(elapsed / (float) STUN_FADE_IN_MS, 0.0F, 1.0F);
        float fadeOut = MathHelper.clamp((STUN_DURATION_MS - elapsed) / (float) STUN_FADE_OUT_MS, 0.0F, 1.0F);
        float t = Math.min(fadeIn, fadeOut);
        return t * t * (3.0F - 2.0F * t);
    }

    /** Анимация привязана ко времени, а не к частоте кадров. */
    private static float animateAlpha(float current, float target, float deltaSeconds) {
        float step = VIZ_ANIM_PER_SECOND * deltaSeconds;
        float diff = target - current;
        if (Math.abs(diff) <= step) {
            return target;
        }
        return current + Math.signum(diff) * step;
    }

    private static float easeOutCubic(float t) {
        float inv = 1.0F - t;
        return 1.0F - inv * inv * inv;
    }

    private static void renderVizCube(VertexConsumer consumer, MatrixStack matrices, Vec3d cameraPos,
                                      Vec3d center, float size, boolean centerY,
                                      int baseColor, float alphaMul, long now) {
        float pulse = 0.85F + 0.15F * (float) Math.sin(now / 360.0D);
        int fill = withAlphaMul(baseColor, 0.22F * alphaMul);
        int glow = withAlphaMul(baseColor, 0.10F * alphaMul);
        int edge = withAlphaMul(baseColor, 0.85F * alphaMul);

        float minX = (float) (center.x - cameraPos.x) - size * 0.5F;
        float minZ = (float) (center.z - cameraPos.z) - size * 0.5F;
        float minY = (float) (center.y - cameraPos.y) - (centerY ? size * 0.5F : 0.0F);

        renderStyledCube(consumer, matrices.peek().getPositionMatrix(),
                minX, minY, minZ, size, size, size, fill, glow, edge, pulse);
    }

    private static void renderVizRing(VertexConsumer consumer, MatrixStack matrices, Vec3d cameraPos,
                                      Vec3d center, float radius, int baseColor, float alphaMul) {
        Matrix4f matrix = matrices.peek().getPositionMatrix();
        float ox = (float) (center.x - cameraPos.x);
        float oy = (float) (center.y - cameraPos.y);
        float oz = (float) (center.z - cameraPos.z);

        int sideColor = withAlphaMul(baseColor, 0.55F * alphaMul);
        int sideTopColor = withAlphaMul(baseColor, 0.05F * alphaMul);
        int annulusColor = withAlphaMul(baseColor, 0.18F * alphaMul);

        // Плотность сегментов от радиуса: маленькие кольца не тратят вершины.
        int segments = MathHelper.clamp((int) (radius * 6.0F), 24, 64);
        float thickness = 0.18F;
        float height = 1.0F;
        float rOuter = radius;
        float rInner = Math.max(0.05F, radius - thickness);

        for (int i = 0; i < segments; i++) {
            double a0 = i / (double) segments * Math.PI * 2.0D;
            double a1 = (i + 1) / (double) segments * Math.PI * 2.0D;
            float c0 = (float) Math.cos(a0);
            float s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1);
            float s1 = (float) Math.sin(a1);

            float x0o = ox + c0 * rOuter, z0o = oz + s0 * rOuter;
            float x1o = ox + c1 * rOuter, z1o = oz + s1 * rOuter;
            float x0i = ox + c0 * rInner, z0i = oz + s0 * rInner;
            float x1i = ox + c1 * rInner, z1i = oz + s1 * rInner;

            consumer.vertex(matrix, x0o, oy, z0o).color(sideColor);
            consumer.vertex(matrix, x1o, oy, z1o).color(sideColor);
            consumer.vertex(matrix, x1o, oy + height, z1o).color(sideTopColor);
            consumer.vertex(matrix, x0o, oy + height, z0o).color(sideTopColor);

            consumer.vertex(matrix, x0o, oy + 0.01F, z0o).color(annulusColor);
            consumer.vertex(matrix, x1o, oy + 0.01F, z1o).color(annulusColor);
            consumer.vertex(matrix, x1i, oy + 0.01F, z1i).color(annulusColor);
            consumer.vertex(matrix, x0i, oy + 0.01F, z0i).color(annulusColor);
        }
    }

    private static final float[][] PLAST_DIRS = {
            { 0.0F, 0.0F,  1.0F},
            {-1.0F, 0.0F,  1.0F},
            {-1.0F, 0.0F,  0.0F},
            {-1.0F, 0.0F, -1.0F},
            { 0.0F, 0.0F, -1.0F},
            { 1.0F, 0.0F, -1.0F},
            { 1.0F, 0.0F,  0.0F},
            { 1.0F, 0.0F,  1.0F}
    };

    private static void renderVizSidePlast(VertexConsumer consumer, MatrixStack matrices, Vec3d cameraPos,
                                           Vec3d center, float yaw, float pitch, int baseColor, float alphaMul) {
        Matrix4f matrix = matrices.peek().getPositionMatrix();
        float ox = (float) (center.x - cameraPos.x);
        float oy = (float) (center.y - cameraPos.y);
        float oz = (float) (center.z - cameraPos.z);

        float dx;
        float dy;
        float dz;
        if (pitch > 60.0F) {
            dx = 0.0F; dy = -1.0F; dz = 0.0F;
        } else if (pitch < -60.0F) {
            dx = 0.0F; dy = 1.0F; dz = 0.0F;
        } else {
            int sector = Math.floorMod(Math.round(MathHelper.wrapDegrees(yaw) / 45.0F), 8);
            float[] d = PLAST_DIRS[sector];
            float len = MathHelper.sqrt(d[0] * d[0] + d[2] * d[2]);
            dx = len > 0.0F ? d[0] / len : 0.0F;
            dy = 0.0F;
            dz = len > 0.0F ? d[2] / len : 0.0F;
        }

        float dist = 1.0F;
        float halfW = 2.5F;
        float halfH = 1.5F;
        float cx = ox + dx * dist;
        float cy = oy + 1.0F + dy * dist;
        float cz = oz + dz * dist;

        float rx;
        float ry = 0.0F;
        float rz;
        float ux;
        float uy;
        float uz;
        if (Math.abs(dy) > 0.9F) {
            rx = 1.0F; rz = 0.0F;
            ux = 0.0F; uy = 0.0F; uz = dy > 0.0F ? -1.0F : 1.0F;
        } else {
            rx = -dz; rz = dx;
            float rl = MathHelper.sqrt(rx * rx + rz * rz);
            if (rl > 0.0F) { rx /= rl; rz /= rl; }
            ux = 0.0F; uy = 1.0F; uz = 0.0F;
        }

        int fill = withAlphaMul(baseColor, 0.30F * alphaMul);
        int edge = withAlphaMul(baseColor, 0.85F * alphaMul);

        float ax = cx - rx * halfW - ux * halfH, ay = cy - ry * halfW - uy * halfH, az = cz - rz * halfW - uz * halfH;
        float bx = cx + rx * halfW - ux * halfH, by = cy + ry * halfW - uy * halfH, bz = cz + rz * halfW - uz * halfH;
        float ccx = cx + rx * halfW + ux * halfH, ccy = cy + ry * halfW + uy * halfH, ccz = cz + rz * halfW + uz * halfH;
        float ddx = cx - rx * halfW + ux * halfH, ddy = cy - ry * halfW + uy * halfH, ddz = cz - rz * halfW + uz * halfH;

        // Двусторонняя заливка (culling выключен, но порядок вершин важен для blending).
        quad(consumer, matrix, ax, ay, az, bx, by, bz, ccx, ccy, ccz, ddx, ddy, ddz, fill);
        quad(consumer, matrix, ddx, ddy, ddz, ccx, ccy, ccz, bx, by, bz, ax, ay, az, fill);

        float t = 0.04F;
        edgeStrip(consumer, matrix, ax, ay, az, bx, by, bz, ux, uy, uz, t, edge);
        edgeStrip(consumer, matrix, ddx, ddy, ddz, ccx, ccy, ccz, -ux, -uy, -uz, t, edge);
        edgeStrip(consumer, matrix, ax, ay, az, ddx, ddy, ddz, rx, ry, rz, t, edge);
        edgeStrip(consumer, matrix, bx, by, bz, ccx, ccy, ccz, -rx, -ry, -rz, t, edge);
    }

    private static void edgeStrip(VertexConsumer c, Matrix4f m,
                                  float ax, float ay, float az,
                                  float bx, float by, float bz,
                                  float nx, float ny, float nz,
                                  float thickness, int color) {
        float ox = nx * thickness;
        float oy = ny * thickness;
        float oz = nz * thickness;
        c.vertex(m, ax, ay, az).color(color);
        c.vertex(m, bx, by, bz).color(color);
        c.vertex(m, bx + ox, by + oy, bz + oz).color(color);
        c.vertex(m, ax + ox, ay + oy, az + oz).color(color);
    }

    private static void renderStunCube(VertexConsumer consumer, MatrixStack matrices,
                                       Vec3d cameraPos, Vec3d center, float fade, float pulse) {
        Matrix4f matrix = matrices.peek().getPositionMatrix();
        double half = STUN_AREA_SIZE * 0.5D;

        double minX = center.x - half, minY = center.y - half, minZ = center.z - half;
        double maxX = center.x + half, maxY = center.y + half, maxZ = center.z + half;

        Vec3d[] corners = {
                new Vec3d(minX, minY, minZ), new Vec3d(maxX, minY, minZ),
                new Vec3d(minX, minY, maxZ), new Vec3d(maxX, minY, maxZ),
                new Vec3d(minX, maxY, minZ), new Vec3d(maxX, maxY, minZ),
                new Vec3d(minX, maxY, maxZ), new Vec3d(maxX, maxY, maxZ)
        };
        int[][] edges = {
                {0, 1}, {2, 3}, {0, 2}, {1, 3},
                {4, 5}, {6, 7}, {4, 6}, {5, 7},
                {0, 4}, {1, 5}, {2, 6}, {3, 7}
        };

        drawAaBox(consumer, matrix,
                (float) (minX - cameraPos.x), (float) (minY - cameraPos.y), (float) (minZ - cameraPos.z),
                (float) (maxX - cameraPos.x), (float) (maxY - cameraPos.y), (float) (maxZ - cameraPos.z),
                withAlphaMul(STUN_FILL_COLOR, fade * 0.85F));

        int glowOuter = withAlphaMul(STUN_GLOW_COLOR, fade * 0.50F * pulse);
        int glowInner = withAlphaMul(STUN_GLOW_COLOR, fade * 0.85F * pulse);
        int edgeColor = withAlphaMul(STUN_EDGE_COLOR, fade);

        for (int[] e : edges) {
            drawEdgeRibbon(consumer, matrix, cameraPos, corners[e[0]], corners[e[1]], 3.20F, glowOuter);
        }
        for (int[] e : edges) {
            drawEdgeRibbon(consumer, matrix, cameraPos, corners[e[0]], corners[e[1]], 1.95F, glowInner);
        }
        for (int[] e : edges) {
            drawEdgeRibbon(consumer, matrix, cameraPos, corners[e[0]], corners[e[1]], 1.00F, edgeColor);
        }
    }

    private static void drawEdgeRibbon(VertexConsumer consumer, Matrix4f matrix, Vec3d cameraPos,
                                       Vec3d a, Vec3d b, float widthMul, int color) {
        Vec3d tangent = b.subtract(a);
        if (tangent.lengthSquared() <= 1.0E-8D) {
            return;
        }
        tangent = tangent.normalize();

        Vec3d sideA = ribbonSide(cameraPos, a, tangent);
        Vec3d sideB = ribbonSide(cameraPos, b, tangent);

        double halfWA = MathHelper.clamp(cameraPos.distanceTo(a) * LINE_WIDTH_SCALE * widthMul,
                MIN_LINE_WIDTH, MAX_LINE_WIDTH);
        double halfWB = MathHelper.clamp(cameraPos.distanceTo(b) * LINE_WIDTH_SCALE * widthMul,
                MIN_LINE_WIDTH, MAX_LINE_WIDTH);

        addVertex(consumer, matrix, a.add(sideA.multiply(halfWA)).subtract(cameraPos), color);
        addVertex(consumer, matrix, b.add(sideB.multiply(halfWB)).subtract(cameraPos), color);
        addVertex(consumer, matrix, b.subtract(sideB.multiply(halfWB)).subtract(cameraPos), color);
        addVertex(consumer, matrix, a.subtract(sideA.multiply(halfWA)).subtract(cameraPos), color);
    }

    private static Vec3d ribbonSide(Vec3d cameraPos, Vec3d point, Vec3d tangent) {
        Vec3d side = tangent.crossProduct(cameraPos.subtract(point));
        if (side.lengthSquared() <= 1.0E-8D) {
            side = tangent.crossProduct(new Vec3d(0.0D, 1.0D, 0.0D));
            if (side.lengthSquared() <= 1.0E-8D) {
                side = new Vec3d(1.0D, 0.0D, 0.0D);
            }
        }
        return side.normalize();
    }

    private static void addVertex(VertexConsumer c, Matrix4f m, Vec3d offset, int color) {
        c.vertex(m, (float) offset.x, (float) offset.y, (float) offset.z).color(color);
    }

    // ------------------------------------------------------------------
    // Битмап-таймер стана (3x5)
    // ------------------------------------------------------------------

    private static final int GLYPH_ROWS = 5;
    private static final int GLYPH_COLS = 3;

    private static final int GLYPH_0   = 0b111_101_101_101_111;
    private static final int GLYPH_1   = 0b010_110_010_010_111;
    private static final int GLYPH_2   = 0b111_001_111_100_111;
    private static final int GLYPH_3   = 0b111_001_111_001_111;
    private static final int GLYPH_4   = 0b101_101_111_001_001;
    private static final int GLYPH_5   = 0b111_100_111_001_111;
    private static final int GLYPH_6   = 0b111_100_111_101_111;
    private static final int GLYPH_7   = 0b111_001_001_001_001;
    private static final int GLYPH_8   = 0b111_101_111_101_111;
    private static final int GLYPH_9   = 0b111_101_111_001_111;
    private static final int GLYPH_DOT = 0b000_000_000_000_010;

    private static int glyphFor(char c) {
        return switch (c) {
            case '0' -> GLYPH_0;
            case '1' -> GLYPH_1;
            case '2' -> GLYPH_2;
            case '3' -> GLYPH_3;
            case '4' -> GLYPH_4;
            case '5' -> GLYPH_5;
            case '6' -> GLYPH_6;
            case '7' -> GLYPH_7;
            case '8' -> GLYPH_8;
            case '9' -> GLYPH_9;
            case '.' -> GLYPH_DOT;
            default -> 0;
        };
    }

    private static void renderStunTimer(VertexConsumer consumer, MatrixStack matrices, Camera camera,
                                        Vec3d cameraPos, Vec3d center, float remaining, float fade) {
        // Locale.ROOT: иначе в русской локали получится запятая, для которой нет глифа.
        String text = remaining >= 10.0F
                ? Integer.toString((int) Math.ceil(remaining))
                : String.format(Locale.ROOT, "%.1f", remaining);

        int rgb = remaining <= 3.0F ? STUN_TEXT_URGENT_COLOR : STUN_TEXT_COLOR;
        int alpha = MathHelper.clamp((int) (fade * 255.0F), 0, 255);
        int color = (rgb & 0x00FFFFFF) | (alpha << 24);

        double dx = center.x - cameraPos.x;
        double dy = center.y - cameraPos.y;
        double dz = center.z - cameraPos.z;
        float pixel = (float) MathHelper.clamp(Math.sqrt(dx * dx + dy * dy + dz * dz) * 0.018D, 0.12D, 0.85D);

        int totalCols = 0;
        for (int i = 0; i < text.length(); i++) {
            totalCols += glyphWidth(text.charAt(i));
            if (i < text.length() - 1) {
                totalCols++;
            }
        }

        matrices.push();
        matrices.translate(dx, dy, dz);
        matrices.multiply(camera.getRotation());
        // После поворота на камеру: +X вправо, +Y вверх. Строки идём сверху вниз
        // вычитанием, поэтому дополнительный scale(1,-1,1) не нужен.
        Matrix4f matrix = matrices.peek().getPositionMatrix();

        float cursorX = -totalCols * pixel * 0.5F;
        float topY = GLYPH_ROWS * pixel * 0.5F;

        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            int bits = glyphFor(ch);
            int charW = glyphWidth(ch);

            for (int row = 0; row < GLYPH_ROWS; row++) {
                for (int col = 0; col < charW; col++) {
                    int idx = row * GLYPH_COLS + col;
                    if (((bits >> (GLYPH_ROWS * GLYPH_COLS - 1 - idx)) & 1) == 0) {
                        continue;
                    }
                    float px = cursorX + col * pixel;
                    float py = topY - (row + 1) * pixel;
                    consumer.vertex(matrix, px, py, 0.0F).color(color);
                    consumer.vertex(matrix, px + pixel, py, 0.0F).color(color);
                    consumer.vertex(matrix, px + pixel, py + pixel, 0.0F).color(color);
                    consumer.vertex(matrix, px, py + pixel, 0.0F).color(color);
                }
            }
            cursorX += (charW + 1) * pixel;
        }

        matrices.pop();
    }

    private static int glyphWidth(char c) {
        // Точка занимает одну колонку, но её бит стоит в средней колонке,
        // поэтому её рисуем как отдельный узкий глиф.
        return c == '.' ? 1 : GLYPH_COLS;
    }

    // ------------------------------------------------------------------
    // Примитивы
    // ------------------------------------------------------------------

    private static void renderStyledCube(VertexConsumer consumer, Matrix4f matrix,
                                         float minX, float minY, float minZ,
                                         float sx, float sy, float sz,
                                         int fill, int glow, int edge, float pulse) {
        float maxX = minX + sx;
        float maxY = minY + sy;
        float maxZ = minZ + sz;
        float maxSide = Math.max(sx, Math.max(sy, sz));

        // Пропорционально размеру: ореол не должен быть больше самого куба.
        float haloRadius = MathHelper.clamp(maxSide * 0.05F, 0.03F, 1.10F) * pulse;
        float edgeWidth = MathHelper.clamp(maxSide * 0.004F, 0.004F, 0.05F);

        drawGlowShell(consumer, matrix, minX, minY, minZ, maxX, maxY, maxZ, haloRadius, glow);
        drawAaBox(consumer, matrix, minX, minY, minZ, maxX, maxY, maxZ, fill);
        drawBoxFrame(consumer, matrix, minX, minY, minZ, maxX, maxY, maxZ, edgeWidth, edge);
    }

    private static void drawGlowShell(VertexConsumer c, Matrix4f m,
                                      float x1, float y1, float z1,
                                      float x2, float y2, float z2,
                                      float r, int innerColor) {
        if (r <= 0.0F) {
            return;
        }
        int outer = innerColor & 0x00FFFFFF;

        skirt(c, m, x1, y1, z1, x1, y2, z1, x1 - r, y2, z1, x1 - r, y1, z1, innerColor, outer);
        skirt(c, m, x1, y1, z2, x1, y2, z2, x1 - r, y2, z2, x1 - r, y1, z2, innerColor, outer);
        skirt(c, m, x1, y1, z1, x1, y1, z2, x1 - r, y1, z2, x1 - r, y1, z1, innerColor, outer);
        skirt(c, m, x1, y2, z1, x1, y2, z2, x1 - r, y2, z2, x1 - r, y2, z1, innerColor, outer);

        skirt(c, m, x2, y1, z1, x2, y2, z1, x2 + r, y2, z1, x2 + r, y1, z1, innerColor, outer);
        skirt(c, m, x2, y1, z2, x2, y2, z2, x2 + r, y2, z2, x2 + r, y1, z2, innerColor, outer);
        skirt(c, m, x2, y1, z1, x2, y1, z2, x2 + r, y1, z2, x2 + r, y1, z1, innerColor, outer);
        skirt(c, m, x2, y2, z1, x2, y2, z2, x2 + r, y2, z2, x2 + r, y2, z1, innerColor, outer);

        skirt(c, m, x1, y1, z1, x2, y1, z1, x2, y1 - r, z1, x1, y1 - r, z1, innerColor, outer);
        skirt(c, m, x1, y1, z2, x2, y1, z2, x2, y1 - r, z2, x1, y1 - r, z2, innerColor, outer);
        skirt(c, m, x1, y1, z1, x1, y1, z2, x1, y1 - r, z2, x1, y1 - r, z1, innerColor, outer);
        skirt(c, m, x2, y1, z1, x2, y1, z2, x2, y1 - r, z2, x2, y1 - r, z1, innerColor, outer);

        skirt(c, m, x1, y2, z1, x2, y2, z1, x2, y2 + r, z1, x1, y2 + r, z1, innerColor, outer);
        skirt(c, m, x1, y2, z2, x2, y2, z2, x2, y2 + r, z2, x1, y2 + r, z2, innerColor, outer);
        skirt(c, m, x1, y2, z1, x1, y2, z2, x1, y2 + r, z2, x1, y2 + r, z1, innerColor, outer);
        skirt(c, m, x2, y2, z1, x2, y2, z2, x2, y2 + r, z2, x2, y2 + r, z1, innerColor, outer);

        skirt(c, m, x1, y1, z1, x2, y1, z1, x2, y1, z1 - r, x1, y1, z1 - r, innerColor, outer);
        skirt(c, m, x1, y2, z1, x2, y2, z1, x2, y2, z1 - r, x1, y2, z1 - r, innerColor, outer);
        skirt(c, m, x1, y1, z1, x1, y2, z1, x1, y2, z1 - r, x1, y1, z1 - r, innerColor, outer);
        skirt(c, m, x2, y1, z1, x2, y2, z1, x2, y2, z1 - r, x2, y1, z1 - r, innerColor, outer);

        skirt(c, m, x1, y1, z2, x2, y1, z2, x2, y1, z2 + r, x1, y1, z2 + r, innerColor, outer);
        skirt(c, m, x1, y2, z2, x2, y2, z2, x2, y2, z2 + r, x1, y2, z2 + r, innerColor, outer);
        skirt(c, m, x1, y1, z2, x1, y2, z2, x1, y2, z2 + r, x1, y1, z2 + r, innerColor, outer);
        skirt(c, m, x2, y1, z2, x2, y2, z2, x2, y2, z2 + r, x2, y1, z2 + r, innerColor, outer);

        float a = r * 0.18F;
        drawAaBox(c, m, x1 - a, y1 - a, z1 - a, x2 + a, y2 + a, z2 + a,
                withAlphaMul(innerColor, 0.55F));
    }

    private static void skirt(VertexConsumer c, Matrix4f m,
                              float x1, float y1, float z1,
                              float x2, float y2, float z2,
                              float x3, float y3, float z3,
                              float x4, float y4, float z4,
                              int innerColor, int outerColor) {
        c.vertex(m, x1, y1, z1).color(innerColor);
        c.vertex(m, x2, y2, z2).color(innerColor);
        c.vertex(m, x3, y3, z3).color(outerColor);
        c.vertex(m, x4, y4, z4).color(outerColor);
    }

    /** Каркас куба: 12 «палок» плюс 8 угловых кубиков для стыков. */
    private static void drawBoxFrame(VertexConsumer c, Matrix4f m,
                                     float x1, float y1, float z1,
                                     float x2, float y2, float z2,
                                     float w, int color) {
        drawAaBox(c, m, x1 - w, y1 + w, z1 - w, x1 + w, y2 - w, z1 + w, color);
        drawAaBox(c, m, x2 - w, y1 + w, z1 - w, x2 + w, y2 - w, z1 + w, color);
        drawAaBox(c, m, x1 - w, y1 + w, z2 - w, x1 + w, y2 - w, z2 + w, color);
        drawAaBox(c, m, x2 - w, y1 + w, z2 - w, x2 + w, y2 - w, z2 + w, color);

        drawAaBox(c, m, x1 + w, y1 - w, z1 - w, x2 - w, y1 + w, z1 + w, color);
        drawAaBox(c, m, x1 + w, y1 - w, z2 - w, x2 - w, y1 + w, z2 + w, color);
        drawAaBox(c, m, x1 - w, y1 - w, z1 + w, x1 + w, y1 + w, z2 - w, color);
        drawAaBox(c, m, x2 - w, y1 - w, z1 + w, x2 + w, y1 + w, z2 - w, color);

        drawAaBox(c, m, x1 + w, y2 - w, z1 - w, x2 - w, y2 + w, z1 + w, color);
        drawAaBox(c, m, x1 + w, y2 - w, z2 - w, x2 - w, y2 + w, z2 + w, color);
        drawAaBox(c, m, x1 - w, y2 - w, z1 + w, x1 + w, y2 + w, z2 - w, color);
        drawAaBox(c, m, x2 - w, y2 - w, z1 + w, x2 + w, y2 + w, z2 - w, color);

        for (float x : new float[]{x1, x2}) {
            for (float y : new float[]{y1, y2}) {
                for (float z : new float[]{z1, z2}) {
                    drawAaBox(c, m, x - w, y - w, z - w, x + w, y + w, z + w, color);
                }
            }
        }
    }

    private static void drawAaBox(VertexConsumer c, Matrix4f m,
                                  float x1, float y1, float z1,
                                  float x2, float y2, float z2, int color) {
        quad(c, m, x1, y1, z1, x2, y1, z1, x2, y1, z2, x1, y1, z2, color);
        quad(c, m, x1, y2, z2, x2, y2, z2, x2, y2, z1, x1, y2, z1, color);
        quad(c, m, x1, y1, z1, x1, y2, z1, x2, y2, z1, x2, y1, z1, color);
        quad(c, m, x2, y1, z2, x2, y2, z2, x1, y2, z2, x1, y1, z2, color);
        quad(c, m, x1, y1, z2, x1, y2, z2, x1, y2, z1, x1, y1, z1, color);
        quad(c, m, x2, y1, z1, x2, y2, z1, x2, y2, z2, x2, y1, z2, color);
    }

    private static void quad(VertexConsumer c, Matrix4f m,
                             float x1, float y1, float z1,
                             float x2, float y2, float z2,
                             float x3, float y3, float z3,
                             float x4, float y4, float z4, int color) {
        c.vertex(m, x1, y1, z1).color(color);
        c.vertex(m, x2, y2, z2).color(color);
        c.vertex(m, x3, y3, z3).color(color);
        c.vertex(m, x4, y4, z4).color(color);
    }

    /** Единый помощник умножения альфы (раньше было два расходящихся варианта). */
    private static int withAlphaMul(int color, float mul) {
        int alpha = MathHelper.clamp(Math.round(((color >>> 24) & 0xFF) * mul), 0, 255);
        return (alpha << 24) | (color & 0x00FFFFFF);
    }
}