package ru.arizona.module.impl.visuals;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.PotionContentsComponent;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import ru.arizona.Arizona;
import ru.arizona.event.EventInit;
import ru.arizona.event.impl.EventScreen;
import ru.arizona.event.player.EventMotion;
import ru.arizona.module.api.Category;
import ru.arizona.module.api.IModule;
import ru.arizona.module.api.Module;
import ru.arizona.module.api.setting.Setting;
import ru.arizona.module.api.setting.impl.SliderSetting;

@IModule(
        name = "Funtime Cooldowns",
        description = "Shows FunTime item cooldowns on screen",
        category = Category.Visuals,
        bind = -1
)
@Environment(EnvType.CLIENT)
public class FuntimeCooldowns extends Module {
    private static final int GREEN = 0xFF55FF55;
    private static final int YELLOW = 0xFFFFD447;
    private static final int RED = 0xFFFF5555;

    private static final float MIN_SECONDS = 0.0F;
    private static final float MAX_SECONDS = 300.0F;
    private static final float STEP_SECONDS = 0.5F;

    public static SliderSetting goldenAppleCd = new SliderSetting("Золотое яблоко", 30.0F, MIN_SECONDS, MAX_SECONDS, STEP_SECONDS, false);
    public static SliderSetting enchantedAppleCd = new SliderSetting("Зачар. яблоко", 180.0F, MIN_SECONDS, MAX_SECONDS, STEP_SECONDS, false);
    public static SliderSetting chorusFruitCd = new SliderSetting("Плод хоруса", 20.0F, MIN_SECONDS, MAX_SECONDS, STEP_SECONDS, false);
    public static SliderSetting trapkaCd = new SliderSetting("Трапка", 15.0F, MIN_SECONDS, MAX_SECONDS, STEP_SECONDS, false);
    public static SliderSetting healingPotionCd = new SliderSetting("Зелье исцеления", 18.5F, MIN_SECONDS, MAX_SECONDS, STEP_SECONDS, false);
    public static SliderSetting disorientationCd = new SliderSetting("Дезориентация", 60.0F, MIN_SECONDS, MAX_SECONDS, STEP_SECONDS, false);
    public static SliderSetting godAuraCd = new SliderSetting("Божья аура", 15.0F, MIN_SECONDS, MAX_SECONDS, STEP_SECONDS, false);
    public static SliderSetting enderPearlCd = new SliderSetting("Эндер-жемчуг", 60.0F, MIN_SECONDS, MAX_SECONDS, STEP_SECONDS, false);
    public static SliderSetting explicitDustCd = new SliderSetting("Явная пыль", 60.0F, MIN_SECONDS, MAX_SECONDS, STEP_SECONDS, false);
    public static SliderSetting plastCd = new SliderSetting("Пласт", 25.0F, MIN_SECONDS, MAX_SECONDS, STEP_SECONDS, false);
    public static SliderSetting snowballCd = new SliderSetting("Снежок", 20.0F, MIN_SECONDS, MAX_SECONDS, STEP_SECONDS, false);
    public static SliderSetting windChargeCd = new SliderSetting("Заряд ветра", 20.0F, MIN_SECONDS, MAX_SECONDS, STEP_SECONDS, false);
    public static SliderSetting fireTornadoCd = new SliderSetting("Огненный смерч", 60.0F, MIN_SECONDS, MAX_SECONDS, STEP_SECONDS, false);

    private static final List<CooldownItem> ITEMS = List.of(
            new CooldownItem("golden_apple", "Золотое яблоко", new ItemStack(Items.GOLDEN_APPLE), goldenAppleCd, stack -> stack.isOf(Items.GOLDEN_APPLE)),
            new CooldownItem("enchanted_golden_apple", "Зачарованное яблоко", new ItemStack(Items.ENCHANTED_GOLDEN_APPLE), enchantedAppleCd, stack -> stack.isOf(Items.ENCHANTED_GOLDEN_APPLE)),
            new CooldownItem("chorus_fruit", "Плод хоруса", new ItemStack(Items.CHORUS_FRUIT), chorusFruitCd, stack -> stack.isOf(Items.CHORUS_FRUIT)),
            new CooldownItem("trapka", "Трапка", new ItemStack(Items.NETHERITE_SCRAP), trapkaCd, stack -> stack.isOf(Items.NETHERITE_SCRAP)),
            new CooldownItem("healing_potion", "Зелье исцеления", new ItemStack(Items.SPLASH_POTION), healingPotionCd, FuntimeCooldowns::isHealingPotion),
            new CooldownItem("disorientation", "Дезориентация", new ItemStack(Items.ENDER_EYE), disorientationCd, stack -> stack.isOf(Items.ENDER_EYE)),
            new CooldownItem("god_aura", "Божья аура", new ItemStack(Items.PHANTOM_MEMBRANE), godAuraCd, stack -> stack.isOf(Items.PHANTOM_MEMBRANE)),
            new CooldownItem("ender_pearl", "Эндер-жемчуг", new ItemStack(Items.ENDER_PEARL), enderPearlCd, stack -> stack.isOf(Items.ENDER_PEARL)),
            new CooldownItem("explicit_dust", "Явная пыль", new ItemStack(Items.SUGAR), explicitDustCd, stack -> stack.isOf(Items.SUGAR)),
            new CooldownItem("plast", "Пласт", new ItemStack(Items.DRIED_KELP), plastCd, stack -> stack.isOf(Items.DRIED_KELP)),
            new CooldownItem("snowball", "Снежок", new ItemStack(Items.SNOWBALL), snowballCd, stack -> stack.isOf(Items.SNOWBALL)),
            new CooldownItem("wind_charge", "Заряд ветра", new ItemStack(Items.WIND_CHARGE), windChargeCd, stack -> stack.isOf(Items.WIND_CHARGE)),
            new CooldownItem("fire_tornado", "Огненный смерч", new ItemStack(Items.FIRE_CHARGE), fireTornadoCd, stack -> stack.isOf(Items.FIRE_CHARGE))
    );

    private final Map<CooldownItem, CooldownState> cooldowns = new LinkedHashMap<>();

    // --- Отслеживание длительного использования (еда / питьё) ---
    private ItemStack pendingUseStack = ItemStack.EMPTY;
    private int pendingInitialTicks = -1;
    private int pendingLastTicksLeft = -1;
    private long pendingStartMs;
    private boolean wasUsingItem;

    public FuntimeCooldowns() {
        this.addSettings(new Setting[]{
                goldenAppleCd,
                enchantedAppleCd,
                chorusFruitCd,
                trapkaCd,
                healingPotionCd,
                disorientationCd,
                godAuraCd,
                enderPearlCd,
                explicitDustCd,
                plastCd,
                snowballCd,
                windChargeCd,
                fireTornadoCd
        });
    }

    @Override
    public void onDisable() {
        this.cooldowns.clear();
        this.resetUseTracking();
        super.onDisable();
    }

    /**
     * Вызывается из ClientPlayerInteractionManagerMixin в момент нажатия.
     * Мгновенные предметы — кулдаун сразу, еда и питьё — только после завершения.
     */
    public void trackItemUse(ItemStack stack) {
        if (!this.enable || stack == null || stack.isEmpty()) {
            return;
        }

        if (isUsedOverTime(stack)) {
            return;
        }

        this.startCooldown(stack);
    }

    /** Ставит кулдаун. Активный кулдаун НЕ перезапускается. */
    private void startCooldown(ItemStack stack) {
        if (!this.enable || stack == null || stack.isEmpty()) {
            return;
        }

        CooldownItem item = findItem(stack);
        if (item == null) {
            return;
        }

        long now = System.currentTimeMillis();

        CooldownState active = this.cooldowns.get(item);
        if (active != null && active.remainingSeconds(now) > 0.0F) {
            return;
        }

        float seconds = clampSeconds(item.setting().get());
        if (seconds <= 0.0F) {
            return;
        }

        this.cooldowns.put(item, new CooldownState(now, now + (long) (seconds * 1000.0F), seconds));
    }

    /**
     * Опрос состояния использования предмета.
     * Вызывается И из тика, И из кадра — кадр даёт больше выборок,
     * поэтому момент завершения ловится надёжно.
     */
    private void pollItemUse() {
        if (!this.enable || mc.player == null || mc.world == null) {
            this.resetUseTracking();
            return;
        }

        if (mc.player.isUsingItem()) {
            ItemStack active = mc.player.getActiveItem();
            if (active == null || active.isEmpty() || !isUsedOverTime(active)) {
                this.resetUseTracking();
                return;
            }

            int left = mc.player.getItemUseTimeLeft();

            if (!this.wasUsingItem) {
                this.wasUsingItem = true;
                this.pendingUseStack = active.copy();
                this.pendingInitialTicks = left;
                this.pendingStartMs = System.currentTimeMillis();
            }

            this.pendingLastTicksLeft = left;
            return;
        }

        if (!this.wasUsingItem) {
            return;
        }

        // Признак 1: на последней выборке оставалось не больше пары тиков.
        boolean finished = this.pendingLastTicksLeft >= 0 && this.pendingLastTicksLeft <= 2;

        // Признак 2: реально прошло почти всё требуемое время.
        if (!finished && this.pendingInitialTicks > 0) {
            long requiredMs = this.pendingInitialTicks * 50L;
            finished = System.currentTimeMillis() - this.pendingStartMs >= requiredMs - 150L;
        }

        if (finished && !this.pendingUseStack.isEmpty()) {
            this.startCooldown(this.pendingUseStack);
        }

        this.resetUseTracking();
    }

    private void resetUseTracking() {
        this.pendingUseStack = ItemStack.EMPTY;
        this.pendingInitialTicks = -1;
        this.pendingLastTicksLeft = -1;
        this.pendingStartMs = 0L;
        this.wasUsingItem = false;
    }

    /** Предметы, которые используются не мгновенно, а с зажатием ПКМ. */
    private static boolean isUsedOverTime(ItemStack stack) {
        return stack.isOf(Items.GOLDEN_APPLE)
                || stack.isOf(Items.ENCHANTED_GOLDEN_APPLE)
                || stack.isOf(Items.CHORUS_FRUIT)
                || stack.isOf(Items.POTION);
    }

    @EventInit
    public void onTick(EventMotion event) {
        this.pollItemUse();
    }

    @EventInit
    public void onRender(EventScreen event) {
        // ВАЖНО: опрос делаем до любых ранних выходов.
        this.pollItemUse();

        if (mc.player == null || mc.world == null || this.cooldowns.isEmpty()) {
            return;
        }

        // Пока открыт контейнер, цифры рисует HandledScreenMixin по слотам.
        if (mc.currentScreen != null) {
            return;
        }

        DrawContext context = event.drawContext();
        if (context == null) {
            return;
        }

        long now = System.currentTimeMillis();

        int screenWidth = mc.getWindow().getScaledWidth();
        int screenHeight = mc.getWindow().getScaledHeight();

        int hotbarX = screenWidth / 2 - 91;
        int hotbarY = screenHeight - 22;

        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = mc.player.getInventory().getStack(slot);
            int itemX = hotbarX + slot * 20 + 3;
            int itemY = hotbarY + 3;

            this.renderCooldownOnItem(context, stack, itemX, itemY, now);
        }

        this.cleanupExpired(now);
    }

    /** Точка входа для отрисовки в слотах инвентаря (HandledScreenMixin). */
    public static void renderSlotCooldown(DrawContext context, ItemStack stack, int x, int y) {
        if (context == null || stack == null || stack.isEmpty()) {
            return;
        }
        if (Arizona.get == null || Arizona.get.manager == null) {
            return;
        }

        FuntimeCooldowns module = Arizona.get.manager.get(FuntimeCooldowns.class);
        if (module == null || !module.enable) {
            return;
        }

        long now = System.currentTimeMillis();
        module.renderCooldownOnItem(context, stack, x, y, now);
        module.cleanupExpired(now);
    }

    private void cleanupExpired(long now) {
        this.cooldowns.entrySet().removeIf(entry -> entry.getValue().remainingSeconds(now) <= 0.0F);
    }

    public boolean isOnCooldown(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        CooldownItem item = findItem(stack);
        if (item == null) {
            return false;
        }
        CooldownState state = this.cooldowns.get(item);
        return state != null && state.remainingSeconds(System.currentTimeMillis()) > 0.0F;
    }

    private void renderCooldownOnItem(
            DrawContext context,
            ItemStack stack,
            int x,
            int y,
            long now
    ) {
        if (stack == null || stack.isEmpty()) {
            return;
        }

        CooldownItem item = findItem(stack);
        if (item == null) {
            return;
        }

        CooldownState state = this.cooldowns.get(item);
        if (state == null) {
            return;
        }

        float remaining = state.remainingSeconds(now);
        if (remaining <= 0.0F) {
            return;
        }

        String text = formatSeconds(remaining);
        int color = colorFor(remaining);

        float scale = text.length() >= 3 ? 0.60F : 0.75F;

        float textX = x + 1.0F;
        float textY = y + 1.0F;

        context.getMatrices().pushMatrix();
        context.getMatrices().translate(textX, textY);
        context.getMatrices().scale(scale, scale);

        context.drawText(mc.textRenderer, text, 0, 0, color, true);
        context.drawText(mc.textRenderer, text, 1, 0, color, false);

        context.getMatrices().popMatrix();
    }

    private static CooldownItem findItem(ItemStack stack) {
        for (CooldownItem item : ITEMS) {
            if (item.matcher().test(stack)) {
                return item;
            }
        }
        return null;
    }

    private static boolean isHealingPotion(ItemStack stack) {
        boolean isPotion = stack.isOf(Items.POTION)
                || stack.isOf(Items.SPLASH_POTION)
                || stack.isOf(Items.LINGERING_POTION);

        // 1) Надёжный путь: реальный эффект зелья.
        if (isPotion && hasInstantHealth(stack)) {
            return true;
        }

        // 2) Запасной путь: имя (в т.ч. кастомное серверное).
        String name = stack.getName().getString().toLowerCase(Locale.ROOT);
        boolean nameMatches = name.contains("исцел")
                || name.contains("лечен")
                || name.contains("хилк")
                || name.contains("healing")
                || name.contains("instant health")
                || name.contains("heal");

        if (!nameMatches) {
            return false;
        }

        return isPotion
                || stack.isOf(Items.GLASS_BOTTLE)
                || stack.contains(DataComponentTypes.CUSTOM_NAME);
    }

    private static boolean hasInstantHealth(ItemStack stack) {
        try {
            PotionContentsComponent contents = stack.get(DataComponentTypes.POTION_CONTENTS);
            if (contents == null) {
                return false;
            }
            for (StatusEffectInstance effect : contents.getEffects()) {
                if (effect.getEffectType().equals(StatusEffects.INSTANT_HEALTH)) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static float clampSeconds(float value) {
        if (!Float.isFinite(value)) {
            return 0.0F;
        }

        return Math.max(MIN_SECONDS, Math.min(MAX_SECONDS, value));
    }

    private static int colorFor(float seconds) {
        if (seconds > 100.0F) {
            return RED;
        }

        if (seconds > 25.0F) {
            return YELLOW;
        }

        return GREEN;
    }

    private static String formatSeconds(float seconds) {
        return String.valueOf((int) Math.ceil(Math.max(0.0F, seconds)));
    }

    private record CooldownItem(
            String id,
            String name,
            ItemStack iconStack,
            SliderSetting setting,
            Predicate<ItemStack> matcher
    ) {
    }

    private record CooldownState(long startTimeMs, long endTimeMs, float fullSeconds) {
        private float remainingSeconds(long nowMs) {
            return Math.max(0.0F, (this.endTimeMs - nowMs) / 1000.0F);
        }
    }
}