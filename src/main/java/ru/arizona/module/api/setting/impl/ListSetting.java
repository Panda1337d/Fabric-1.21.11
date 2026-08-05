package ru.arizona.module.api.setting.impl;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import ru.arizona.module.api.setting.Setting;

@Environment(EnvType.CLIENT)
public class ListSetting extends Setting {
   public List<String> list;
   public boolean opened;
   public String description = "";
   public List<String> selected = new ArrayList<>();

   public ListSetting(String name, String... settings) {
      this.name = name;
      this.list = Arrays.asList(settings);
   }

   public ListSetting hidden(Supplier<Boolean> hidden) {
      this.hidden = hidden == null ? () -> false : hidden;
      return this;
   }

   public boolean isSelected(String element) {
      return this.selected.contains(element);
   }

   public void setSelected(String element, boolean state) {
      if (element == null || !this.list.contains(element)) {
         return;
      }

      if (state) {
         if (!this.selected.contains(element)) {
            this.selected.add(element);
         }
      } else {
         this.selected.remove(element);
      }
   }

   public void toggle(String element) {
      setSelected(element, !isSelected(element));
   }

   public String getFormattedList() {
      if (this.selected.isEmpty()) {
         return "None";
      }

      StringBuilder sb = new StringBuilder();

      for (int i = 0; i < this.selected.size(); i++) {
         sb.append(this.selected.get(i));

         if (i == 2 && this.selected.size() > 3) {
            sb.append("...");
            break;
         }

         if (i < this.selected.size() - 1) {
            sb.append(", ");
         }
      }

      return sb.toString();
   }
}