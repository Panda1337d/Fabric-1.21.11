package ru.arizona.util;

import java.util.HashMap;
import java.util.Map;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

/**
 * Слой перевода интерфейса на русский язык.
 *
 * Переводит только то, что показывается на экране. Внутренние имена модулей,
 * настроек и режимов не меняются, поэтому конфиги и сравнения строк в коде
 * (например modeSetting.is("Grim")) продолжают работать как раньше.
 */
@Environment(EnvType.CLIENT)
public final class Lang {
   private static final Map<String, String> RU = new HashMap<>();

   private Lang() {
   }

   /** Возвращает русский перевод строки, либо саму строку, если перевода нет. */
   public static String tr(String key) {
      if (key == null || key.isEmpty()) {
         return key;
      }

      String value = RU.get(key);
      if (value != null) {
         return value;
      }

      String trimmed = key.trim();
      value = RU.get(trimmed);
      return value != null ? value : key;
   }

   /** true, если строка или её перевод содержит запрос (для поиска в ClickGUI). */
   public static boolean matches(String key, String query) {
      if (key == null) {
         return false;
      }

      String lowerQuery = query.toLowerCase();
      return key.toLowerCase().contains(lowerQuery) || tr(key).toLowerCase().contains(lowerQuery);
   }

   private static void put(String en, String ru) {
      RU.put(en, ru);
   }

   static {
      // ---------- Категории и интерфейс ----------
      put("Combat", "Бой");
      put("Movement", "Передвижение");
      put("Visuals", "Визуал");
      put("Player", "Игрок");
      put("Misc", "Разное");
      put("Search", "Поиск");
      put("Enter text", "Введите текст");
      put("KEY", "КЛАВИША");
      put("None", "Нет");
      put("Default", "Стандарт");
      put("Custom", "Свой");
      put("Off", "Выкл");
      put("Disable", "Отключить");
      put("Reset", "Сброс");
      put("Normal", "Обычный");
      put("Instant", "Мгновенно");
      put("Smooth", "Плавно");
      put("Legit", "Легит");
      put("Rage", "Рейдж");

      // ---------- Названия модулей ----------
      put("Air Stuck", "Застревание в воздухе");
      put("Arrows", "Стрелы");
      put("Aspect Ratio", "Соотношение сторон");
      put("Assist", "Ассист");
      put("Custom World", "Свой мир");
      put("ESP", "Обводка");
      put("Elytra Booster", "Ускоритель элитр");
      put("Elytra Helper", "Помощник элитр");
      put("Funtime Cooldowns", "Откаты Funtime");
      put("Gamma", "Яркость");
      put("Glow Cubes", "Светящиеся кубы");
      put("Hat", "Шляпа");
      put("Hud", "Интерфейс");
      put("Inv Move", "Движение в инвентаре");
      put("Item ESP", "Обводка предметов");
      put("Jump Circle", "Круг прыжка");
      put("Middle Click", "Средняя кнопка");
      put("NameTags", "Ники");
      put("No Delay", "Без задержки");
      put("No Push", "Без толкания");
      put("No Render", "Без отрисовки");
      put("No Slow", "Без замедления");
      put("No Web", "Без паутины");
      put("Particles", "Частицы");
      put("Projectile Prediction", "Предсказание снарядов");
      put("SP Joiner", "Вход в одиночный мир");
      put("Skin Manager", "Менеджер скинов");
      put("Sprint", "Спринт");
      put("Swing Animation", "Анимация удара");
      put("TargetESP", "Обводка цели");
      put("Timer", "Таймер");
      put("Trails", "Следы");

      // ---------- Названия настроек ----------
      put("Animation Mode", "Режим анимации");
      put("Armor Stands", "Стойки для брони");
      put("ArrayList", "Список модулей");
      put("Aura Only", "Только с аурой");
      put("Bad Effects", "Плохие эффекты");
      put("Block Count", "Кол-во блоков");
      put("Block Delay", "Задержка блока");
      put("Block Destroy", "Ломание блоков");
      put("Block Overlay", "Подсветка блока");
      put("Blocks", "Блоки");
      put("Cube Mode", "Режим кубов");
      put("Custom Hand View", "Своё положение руки");
      put("Custom Value", "Своё значение");
      put("Delay", "Задержка");
      put("Ender Pearl", "Эндер-жемчуг");
      put("Fall Check", "Проверка падения");
      put("Fire", "Огонь");
      put("Firework Rocket", "Фейерверк");
      put("FirstPerson", "От первого лица");
      put("Friend", "Друг");
      put("Friend Key", "Клавиша друга");
      put("GUI", "Меню");
      put("Ghost Mode", "Режим призрака");
      put("HUD", "Интерфейс");
      put("Head Anchor", "Привязка к голове");
      put("Hotbar Binds", "Бинды хотбара");
      put("Image Mode", "Режим картинки");
      put("Information", "Информация");
      put("Item", "Предмет");
      put("Items", "Предметы");
      put("Jump", "Прыжок");
      put("Jump Delay", "Задержка прыжка");
      put("Keep Sprint", "Сохранять спринт");
      put("Keybind List", "Список биндов");
      put("LClick Delay", "Задержка ЛКМ");
      put("Left Click", "Левая кнопка");
      put("Left X", "Левая рука X");
      put("Left Y", "Левая рука Y");
      put("Left Z", "Левая рука Z");
      put("Low Durability", "Низкая прочность");
      put("Low Health", "Низкое здоровье");
      put("Main Hand", "Основная рука");
      put("Mobs", "Мобы");
      put("Mode", "Режим");
      put("Modules", "Модули");
      put("Notifications", "Уведомления");
      put("Offhand", "Вторая рука");
      put("Other", "Прочее");
      put("Pearl", "Жемчуг");
      put("Pearl Key", "Клавиша жемчуга");
      put("Pitch", "Наклон");
      put("Players", "Игроки");
      put("Potion List", "Список зелий");
      put("Potion radius", "Радиус зелий");
      put("RClick Delay", "Задержка ПКМ");
      put("Rain", "Дождь");
      put("Render Armor", "Отрисовка брони");
      put("Right Click", "Правая кнопка");
      put("Right X", "Правая рука X");
      put("Right Y", "Правая рука Y");
      put("Right Z", "Правая рука Z");
      put("Set skin", "Установить скин");
      put("Size", "Размер");
      put("Staff List", "Список модераторов");
      put("Strength", "Сила");
      put("Swap Elytra", "Смена элитр");
      put("Swing Scale", "Масштаб замаха");
      put("Swing Speed", "Скорость замаха");
      put("Sync Both Hands", "Синхронизировать руки");
      put("TargetHUD", "Инфо о цели");
      put("Targets", "Цели");
      put("Time Enabled", "Своё время");
      put("Time Mode", "Время суток");
      put("Trident", "Трезубец");
      put("Type", "Тип");
      put("Warden Darkness", "Тьма Хранителя");
      put("Watermark", "Водяной знак");

      // ---------- Значения режимов ----------
      put("Type 1", "Тип 1");
      put("Type 2", "Тип 2");
      put("New", "Новый");
      put("Old", "Старый");
      put("Client", "Клиент");
      put("Image", "Картинка");
      put("Ghosts", "Призраки");
      put("Ring", "Кольцо");
      put("Cubes", "Кубы");
      put("Diamond", "Ромб");
      put("Diamond 2", "Ромб 2");
      put("Rhombus", "Ромб");
      put("Triangle", "Треугольник");
      put("Star", "Звезда");
      put("Heart", "Сердце");
      put("Dollar", "Доллар");
      put("Cross", "Крест");
      put("China Hat", "Китайская шляпа");
      put("Snow", "Снег");
      put("Bloom", "Свечение");
      put("Effect", "Эффект");
      put("Night", "Ночь");
      put("Day", "День");
      put("Sunset", "Закат");
      put("Sunrise", "Рассвет");
      put("Midnight", "Полночь");
      put("Noon", "Полдень");
      put("Screen Ratio", "Соотношение экрана");
      put("CustomPitch", "Свой наклон");
      put("Shift", "Шифт");
      put("Down", "Вниз");
      put("Power", "Сила");
      put("Feast", "Пир");
      put("Stab", "Укол");
      put("Overhead", "Сверху");
      put("Slash", "Рассечение");
      put("Thrust", "Выпад");
      put("Lunge", "Рывок");
      put("Combo", "Комбо");
      put("Flux", "Флакс");
      put("Swipe", "Взмах");
      put("Grim Tick", "Grim (тик)");
      put("TriggerBot", "Триггербот");
   }
}
