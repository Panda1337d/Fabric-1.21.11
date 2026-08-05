package ru.arizona.commands.suggestions;

import java.util.List;
import java.util.Locale;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

@Environment(EnvType.CLIENT)
public interface CommandSuggestionProvider {
   List<String> aliases();

   boolean supportsInput(String input);

   CommandSuggestions.SuggestionSet collect(String input);

   List<CommandSuggestions.SuggestionEntry> collectAliasSuggestions(String input);

   default boolean matchesAliasPrefix(String input) {
      if (input != null && !input.isEmpty()) {
         String normalized = input.toLowerCase(Locale.ROOT);

         for (String alias : this.aliases()) {
            if (alias.toLowerCase(Locale.ROOT).startsWith(normalized)) {
               return true;
            }
         }

         return false;
      } else {
         return false;
      }
   }
}
