package ru.arizona.commands;

import java.util.List;
import java.util.Locale;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import ru.arizona.party.PartyManager;

@Environment(EnvType.CLIENT)
public final class PartyCommand implements Command {
   private static final PartyCommand INSTANCE = new PartyCommand();

   public static PartyCommand getInstance() {
      return INSTANCE;
   }

   private PartyCommand() {
   }

   @Override
   public String name() {
      return "party";
   }

   @Override
   public List<String> aliases() {
      return List.of(".party", ".pt");
   }

   @Override
   public String usage() {
      return ".party <create|join <код>|leave|info|endpoint <url>|auth <token>|status>";
   }

   @Override
   public String description() {
      return "Пати-радар: синхронизация позиций союзников";
   }

   @Override
   public void execute(CommandContext context, String arguments) throws CommandException {
      PartyManager party = PartyManager.getInstance();
      String[] parts = arguments == null || arguments.isBlank() ? new String[0] : arguments.trim().split("\\s+");
      String sub = parts.length > 0 ? parts[0].toLowerCase(Locale.ROOT) : "";

      switch (sub) {
         case "create", "new" -> {
            String code = party.create();
            context.sendSuccess("Пати создана. Код: " + code);
         }
         case "join", "j" -> {
            if (parts.length < 2) {
               throw new CommandException("Использование: .party join <код>");
            }

            party.join(parts[1]);
            context.sendSuccess("Вошли в пати " + parts[1]);
         }
         case "leave", "l", "quit" -> {
            if (!party.isInParty()) {
               throw new CommandException("Вы не в пати");
            }

            party.leave();
            context.sendSuccess("Вы вышли из пати");
         }
         case "info", "list", "i" -> {
            if (!party.isInParty()) {
               throw new CommandException("Вы не в пати");
            }

            List<PartyManager.Member> members = party.onlineMembers();
            if (members.isEmpty()) {
               context.sendInfo("В пати никого нет в сети");
            } else {
               StringBuilder sb = new StringBuilder("В пати (" + members.size() + "): ");
               for (int i = 0; i < members.size(); i++) {
                  if (i > 0) {
                     sb.append(", ");
                  }

                  sb.append(members.get(i).name);
               }

               context.sendInfo(sb.toString());
            }
         }
         case "endpoint", "url" -> {
            if (parts.length < 2) {
               throw new CommandException("Использование: .party endpoint <url>");
            }

            party.setEndpoint(parts[1]);
            context.sendSuccess("Эндпоинт изменён: " + party.getDatabaseUrl());
         }
         case "auth" -> {
            if (parts.length < 2) {
               throw new CommandException("Использование: .party auth <token> (- чтобы убрать)");
            }

            String token = parts[1].equals("-") ? "" : parts[1];
            party.setAuth(token);
            context.sendSuccess(token.isEmpty() ? "Токен очищен" : "Токен установлен");
         }
         case "status" -> {
            String endpoint = party.getDatabaseUrl().isBlank() ? "не задан" : party.getDatabaseUrl();
            String state = party.isInParty() ? ("в пати " + party.getCode()) : "не в пати";
            int online = party.isInParty() ? party.onlineMembers().size() : 0;
            context.sendInfo("Эндпоинт: " + endpoint);
            context.sendInfo("Состояние: " + state + " | онлайн: " + online);
            if (party.getLastError() != null) {
               context.sendError("Последняя ошибка: " + party.getLastError());
            }
         }
         default -> context.sendInfo("Использование: " + this.usage());
      }
   }
}
