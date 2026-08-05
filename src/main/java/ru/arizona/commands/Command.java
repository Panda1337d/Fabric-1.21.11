package ru.arizona.commands;

import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

@Environment(EnvType.CLIENT)
public interface Command {
   String name();

   List<String> aliases();

   String usage();

   String description();

   void execute(CommandContext context, String input) throws CommandException;
}
