


Значок JAVA
OpRestrictPlugin
package gg.chaossmp.oprestrict;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerCommandSendEvent;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

public final class OpRestrictPlugin extends JavaPlugin implements Listener, CommandExecutor, TabCompleter {

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacySection();

    private final Set<String> restrictedBan = ConcurrentHashMap.newKeySet();
    private final Set<String> restrictedMute = ConcurrentHashMap.newKeySet();
    private final Set<String> restrictedKick = ConcurrentHashMap.newKeySet();
    private final Set<String> restrictedCreative = ConcurrentHashMap.newKeySet();
    private final Set<String> restrictedGive = ConcurrentHashMap.newKeySet();
    private final Set<String> restrictedNoOp = ConcurrentHashMap.newKeySet();

    private final Set<String> banCommands = new HashSet<>();
    private final Set<String> muteCommands = new HashSet<>();
    private final Set<String> kickCommands = new HashSet<>();
    private final Set<String> creativeCommands = new HashSet<>();
    private final Set<String> giveCommands = new HashSet<>();
    private final Set<String> opCommands = new HashSet<>();

    private String msgBanDenied;
    private String msgMuteDenied;
    private String msgKickDenied;
    private String msgCreativeDenied;
    private String msgGiveDenied;
    private String msgOpDenied;

    private boolean blockOpForAllRestricted = true;
    private boolean blockOpCommands = true;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        loadSettings();

        PluginCommand cmd = getCommand("oprestrict");
        if (cmd != null) {
            cmd.setExecutor(this);
            cmd.setTabCompleter(this);
        } else {
            getLogger().warning("Команда 'oprestrict' не найдена в plugin.yml!");
        }

        Bukkit.getPluginManager().registerEvents(this, this);
        refreshAllOnlinePlayers();
        getLogger().info("OpRestrict успешно включен.");
    }

    @Override
    public void onDisable() {
        saveSettingsToConfig();
        getLogger().info("OpRestrict выключен.");
    }

    public void loadSettings() {
        reloadConfig();
        FileConfiguration cfg = getConfig();

        loadNameSet(cfg, "ban", restrictedBan);
        loadNameSet(cfg, "mute", restrictedMute);
        loadNameSet(cfg, "kick", restrictedKick);
        loadNameSet(cfg, "creative", restrictedCreative);
        loadNameSet(cfg, "give", restrictedGive);
        loadNameSet(cfg, "no-op", restrictedNoOp);

        loadCommandSet(cfg, "commands.ban", banCommands);
        loadCommandSet(cfg, "commands.mute", muteCommands);
        loadCommandSet(cfg, "commands.kick", kickCommands);
        loadCommandSet(cfg, "commands.creative", creativeCommands);
        loadCommandSet(cfg, "commands.give", giveCommands);
        loadCommandSet(cfg, "commands.op", opCommands);

        if (opCommands.isEmpty()) {
            opCommands.addAll(List.of("op", "minecraft:op", "deop", "minecraft:deop", "eop", "edeop"));
        }

        blockOpForAllRestricted = cfg.getBoolean("settings.block-op-for-all-restricted", true);
        blockOpCommands = cfg.getBoolean("settings.block-op-commands", true);

        msgBanDenied = cfg.getString("messages.ban-denied", "&cВам запрещено использовать команды бана!");
        msgMuteDenied = cfg.getString("messages.mute-denied", "&cВам запрещено использовать команды мута!");
        msgKickDenied = cfg.getString("messages.kick-denied", "&cВам запрещено использовать команды кика!");
        msgCreativeDenied = cfg.getString("messages.creative-denied", "&cВам запрещено использовать креатив!");
        msgGiveDenied = cfg.getString("messages.give-denied", "&cВам запрещено использовать выдачу предметов (/give)!");
        msgOpDenied = cfg.getString("messages.op-denied", "&cВам запрещено выдавать или снимать OP другим игрокам и твинкам!");
    }

    private void loadNameSet(FileConfiguration cfg, String path, Set<String> target) {
        target.clear();
        for (String name : cfg.getStringList(path)) {
            if (name != null && !name.isBlank()) {
                target.add(name.trim().toLowerCase(Locale.ROOT));
            }
        }
    }

    private void loadCommandSet(FileConfiguration cfg, String path, Set<String> target) {
        target.clear();
        for (String c : cfg.getStringList(path)) {
            if (c != null && !c.isBlank()) {
                target.add(normalizeCommandName(c));
            }
        }
    }

    public void saveSettingsToConfig() {
        FileConfiguration cfg = getConfig();
        cfg.set("ban", new ArrayList<>(restrictedBan));
        cfg.set("mute", new ArrayList<>(restrictedMute));
        cfg.set("kick", new ArrayList<>(restrictedKick));
        cfg.set("creative", new ArrayList<>(restrictedCreative));
        cfg.set("give", new ArrayList<>(restrictedGive));
        cfg.set("no-op", new ArrayList<>(restrictedNoOp));
        saveConfig();
    }

    private boolean isOpGrantBlockedFor(String playerLower) {
        if (!blockOpCommands) {
            return false;
        }
        if (restrictedNoOp.contains(playerLower)) {
            return true;
        }
        if (!blockOpForAllRestricted) {
            return false;
        }
        return restrictedBan.contains(playerLower)
                || restrictedMute.contains(playerLower)
                || restrictedKick.contains(playerLower)
                || restrictedCreative.contains(playerLower)
                || restrictedGive.contains(playerLower);
    }

    private void refreshAllOnlinePlayers() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            enforceCreativeState(player);
            player.updateCommands();
        }
    }

    private void enforceCreativeState(Player player) {
        String low = player.getName().toLowerCase(Locale.ROOT);
        if (restrictedCreative.contains(low) && player.getGameMode() == GameMode.CREATIVE) {
            GameMode fallback = GameMode.SURVIVAL;
            try {
                fallback = GameMode.valueOf(
                        getConfig().getString("settings.creative-fallback-gamemode", "SURVIVAL")
                                .toUpperCase(Locale.ROOT)
                );
            } catch (IllegalArgumentException ignored) {
            }
            player.setGameMode(fallback);
            player.sendMessage(color(msgCreativeDenied));
        }
    }

    private String normalizeCommandName(String raw) {
        String clean = raw.trim().toLowerCase(Locale.ROOT);
        if (clean.startsWith("/")) {
            clean = clean.substring(1);
        }
        int colonIdx = clean.indexOf(':');
        if (colonIdx >= 0 && colonIdx + 1 < clean.length()) {
            clean = clean.substring(colonIdx + 1);
        }
        return clean;
    }

    private boolean matchesCommandSet(String fullMessage, Set<String> baseNames) {
        String trimmed = fullMessage.trim();
        if (trimmed.startsWith("/")) {
            trimmed = trimmed.substring(1);
        }
        if (trimmed.isEmpty()) {
            return false;
        }
        String[] parts = trimmed.split("\\s+");
        String label = normalizeCommandName(parts[0]);

        if (baseNames.contains(label)) {
            return true;
        }

        if (baseNames == creativeCommands && (label.equals("gamemode") || label.equals("gm"))) {
            if (parts.length >= 2) {
                String arg = parts[1].toLowerCase(Locale.ROOT);
                return arg.equals("creative") || arg.equals("1") || arg.equals("c");
            }
        }
        return false;
    }

    private boolean shouldHideCommandFromTab(String rawCmd, String playerLower) {
        String label = normalizeCommandName(rawCmd);
        if (restrictedBan.contains(playerLower) && banCommands.contains(label)) {
            return true;
        }
        if (restrictedMute.contains(playerLower) && muteCommands.contains(label)) {
            return true;
        }
        if (restrictedKick.contains(playerLower) && kickCommands.contains(label)) {
            return true;
        }
        if (restrictedGive.contains(playerLower) && giveCommands.contains(label)) {
            return true;
        }
        if (isOpGrantBlockedFor(playerLower) && opCommands.contains(label)) {
            return true;
        }
        if (restrictedCreative.contains(playerLower)) {
            if (creativeCommands.contains(label) && !label.equals("gamemode") && !label.equals("gm")) {
                return true;
            }
            if (getConfig().getBoolean("settings.hide-gamemode-command-completely", false)
                    && (label.equals("gamemode") || label.equals("gm"))) {
                return true;
            }
        }
        return false;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlayerCommandSend(PlayerCommandSendEvent event) {
        Player player = event.getPlayer();
        String low = player.getName().toLowerCase(Locale.ROOT);
        event.getCommands().removeIf(cmd -> shouldHideCommandFromTab(cmd, low));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCommandPreprocess(PlayerCommandPreprocessEvent event) {
        Player player = event.getPlayer();
        String low = player.getName().toLowerCase(Locale.ROOT);
        String msg = event.getMessage();

        if (restrictedBan.contains(low) && matchesCommandSet(msg, banCommands)) {
            event.setCancelled(true);
            player.sendMessage(color(msgBanDenied));
            return;
        }
        if (restrictedMute.contains(low) && matchesCommandSet(msg, muteCommands)) {
            event.setCancelled(true);
            player.sendMessage(color(msgMuteDenied));
            return;
        }
        if (restrictedKick.contains(low) && matchesCommandSet(msg, kickCommands)) {
            event.setCancelled(true);
            player.sendMessage(color(msgKickDenied));
            return;
        }
        if (restrictedGive.contains(low) && matchesCommandSet(msg, giveCommands)) {
            event.setCancelled(true);
            player.sendMessage(color(msgGiveDenied));
            return;
        }
        if (isOpGrantBlockedFor(low) && matchesCommandSet(msg, opCommands)) {
            event.setCancelled(true);
            player.sendMessage(color(msgOpDenied));
            getLogger().warning("Игрок " + player.getName() + " пытался выполнить команду OP: " + msg);
            return;
        }
        if (restrictedCreative.contains(low) && matchesCommandSet(msg, creativeCommands)) {
            event.setCancelled(true);
            player.sendMessage(color(msgCreativeDenied));
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onGameModeChange(PlayerGameModeChangeEvent event) {
        Player player = event.getPlayer();
        String low = player.getName().toLowerCase(Locale.ROOT);
        if (event.getNewGameMode() == GameMode.CREATIVE && restrictedCreative.contains(low)) {
            event.setCancelled(true);
            player.sendMessage(color(msgCreativeDenied));
        }
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        enforceCreativeState(player);
        Bukkit.getScheduler().runTaskLater(this, player::updateCommands, 2L);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("oprestrict.admin")) {
            sender.sendMessage(color("&cУ вас нет прав для управления ограничениями OP."));
            return true;
        }

        if (args.length == 0) {
            sendHelp(sender);
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        if (sub.equals("reload")) {
            loadSettings();
            refreshAllOnlinePlayers();
            sender.sendMessage(color("&aКонфигурация OpRestrict перезагружена, команды игроков обновлены."));
            return true;
        }

        if (sub.equals("list")) {
            sender.sendMessage(color("&8&m--- &cОГРАНИЧЕНИЯ OP &8&m---"));
            sender.sendMessage(color("&7ban: &f" + formatSet(restrictedBan)));
            sender.sendMessage(color("&7mute: &f" + formatSet(restrictedMute)));
            sender.sendMessage(color("&7kick: &f" + formatSet(restrictedKick)));
            sender.sendMessage(color("&7creative: &f" + formatSet(restrictedCreative)));
            sender.sendMessage(color("&7give: &f" + formatSet(restrictedGive)));
            sender.sendMessage(color("&7no-op: &f" + formatSet(restrictedNoOp)));
            return true;
        }

        if ((sub.equals("add") || sub.equals("remove")) && args.length >= 3) {
            String category = args[1].toLowerCase(Locale.ROOT);
            String targetName = args[2];
            String targetLow = targetName.toLowerCase(Locale.ROOT);

            Set<String> targetSet = getCategorySet(category);
            if (targetSet == null) {
                sender.sendMessage(color("&cНеизвестная категория. Доступны: &eban, mute, kick, creative, give, no-op"));
                return true;
            }

            if (sub.equals("add")) {
                targetSet.add(targetLow);
                saveSettingsToConfig();
                Player online = Bukkit.getPlayerExact(targetName);
                if (online != null) {
                    enforceCreativeState(online);
                    online.updateCommands();
                }
                sender.sendMessage(color("&aИгрок &f" + targetName + " &aдобавлен в ограничение &e" + category + "&a."));
            } else {
                targetSet.remove(targetLow);
                saveSettingsToConfig();
                Player online = Bukkit.getPlayerExact(targetName);
                if (online != null) {
                    online.updateCommands();
                }
                sender.sendMessage(color("&aИгрок &f" + targetName + " &aудалён из ограничения &e" + category + "&a."));
            }
            return true;
        }

        sendHelp(sender);
        return true;
    }

    private Set<String> getCategorySet(String category) {
        return switch (category) {
            case "ban" -> restrictedBan;
            case "mute" -> restrictedMute;
            case "kick" -> restrictedKick;
            case "creative" -> restrictedCreative;
            case "give" -> restrictedGive;
            case "no-op", "noop", "op" -> restrictedNoOp;
            default -> null;
        };
    }

    private String formatSet(Set<String> set) {
        return set.isEmpty() ? "пусто" : String.join(", ", set);
    }

    private void sendHelp(CommandSender sender) {
        sender.sendMessage(color("&8&m--- &cКОМАНДЫ OPRESTRICT &8&m---"));
        sender.sendMessage(color("&e/oprestrict add <ban|mute|kick|creative|give|no-op> <ник> &7— ограничить игрока"));
        sender.sendMessage(color("&e/oprestrict remove <ban|mute|kick|creative|give|no-op> <ник> &7— снять ограничение"));
        sender.sendMessage(color("&e/oprestrict list &7— показать списки ограничений"));
        sender.sendMessage(color("&e/oprestrict reload &7— перезагрузить config.yml"));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission("oprestrict.admin")) {
            return Collections.emptyList();
        }
        if (args.length == 1) {
            return filter(List.of("add", "remove", "list", "reload"), args[0]);
        }
        if (args.length == 2 && (args[0].equalsIgnoreCase("add") || args[0].equalsIgnoreCase("remove"))) {
            return filter(List.of("ban", "mute", "kick", "creative", "give", "no-op"), args[1]);
        }
        if (args.length == 3 && (args[0].equalsIgnoreCase("add") || args[0].equalsIgnoreCase("remove"))) {
            if (args[0].equalsIgnoreCase("remove")) {
                Set<String> set = getCategorySet(args[1].toLowerCase(Locale.ROOT));
                if (set != null) {
                    return filter(new ArrayList<>(set), args[2]);
                }
            }
            return filter(Bukkit.getOnlinePlayers().stream().map(Player::getName).collect(Collectors.toList()), args[2]);
        }
        return Collections.emptyList();
    }

    private List<String> filter(List<String> list, String prefix) {
        String low = prefix.toLowerCase(Locale.ROOT);
        return list.stream().filter(s -> s.toLowerCase(Locale.ROOT).startsWith(low)).sorted().collect(Collectors.toList());
    }

    private Component color(String text) {
        return LEGACY.deserialize(text.replace('&', '§'));
    }
}
Аналіз
