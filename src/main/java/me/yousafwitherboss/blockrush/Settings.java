package me.yousafwitherboss.blockrush;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public final class Settings {

    private final ConfigurationSection messages;
    private final Component prefix;

    final List<Material> blocks;
    final List<Stage> stages = new ArrayList<>();
    final List<String> winCommands;
    final int minPlayers;
    final int countdown;
    final int fallTicks;
    final int maxReplays;
    final int blocksPerTick;
    final int teleportsPerTick;
    final int maxFloorBlocks;

    Settings(BlockRush plugin) {
        FileConfiguration config = plugin.getConfig();
        messages = config.getConfigurationSection("messages");
        prefix = text("prefix");
        blocks = readBlocks(plugin, config.getStringList("blocks"));

        ConfigurationSection section = config.getConfigurationSection("stages");
        if (section != null) {
            for (String key : section.getKeys(false)) {
                ConfigurationSection stage = section.getConfigurationSection(key);
                if (stage != null) {
                    stages.add(Stage.read(stage));
                }
            }
        }
        if (stages.isEmpty()) {
            stages.add(new Stage("easy", 1, 5, 3, 15, 5, false));
        }
        stages.sort(Comparator.comparingInt(Stage::fromRound));

        winCommands = config.getStringList("win-commands");
        minPlayers = Math.max(1, config.getInt("min-players", 2));
        countdown = Math.max(1, config.getInt("countdown", 10));
        fallTicks = (int) Math.max(1, config.getDouble("fall-seconds", 2.5) * 20);
        maxReplays = Math.max(0, config.getInt("max-replays", 3));
        blocksPerTick = Math.max(500, config.getInt("performance.blocks-per-tick", 2000));
        teleportsPerTick = Math.max(1, config.getInt("performance.teleports-per-tick", 5));
        maxFloorBlocks = Math.max(100, config.getInt("performance.max-floor-blocks", 40000));
    }

    private static List<Material> readBlocks(BlockRush plugin, List<String> names) {
        Set<Material> found = new LinkedHashSet<>();
        for (String name : names) {
            if (name.equalsIgnoreCase("ALL_WOOL")) {
                found.addAll(Tag.WOOL.getValues());
            } else if (name.equalsIgnoreCase("ALL_CONCRETE")) {
                for (Material wool : Tag.WOOL.getValues()) {
                    Material concrete = Material.getMaterial(wool.name().replace("_WOOL", "_CONCRETE"));
                    if (concrete != null) {
                        found.add(concrete);
                    }
                }
            } else {
                Material material = Material.matchMaterial(name);
                if (material == null || !material.isSolid()) {
                    plugin.getLogger().warning("Skipping '" + name + "' in blocks, it is not a solid block");
                    continue;
                }
                if (material.hasGravity()) {
                    plugin.getLogger().warning("Skipping '" + name + "' in blocks, it would fall");
                    continue;
                }
                found.add(material);
            }
        }
        if (found.size() < 2) {
            plugin.getLogger().warning("Not enough blocks in the config, using wool");
            found.addAll(Tag.WOOL.getValues());
        }
        return List.copyOf(found);
    }

    Stage stageFor(int round) {
        Stage current = stages.getFirst();
        for (Stage stage : stages) {
            if (stage.fromRound() <= round) {
                current = stage;
            }
        }
        return current;
    }

    Stage stage(String name) {
        for (Stage stage : stages) {
            if (stage.name().equalsIgnoreCase(name)) {
                return stage;
            }
        }
        return null;
    }

    Component text(String key, TagResolver... tags) {
        String raw = messages == null ? null : messages.getString(key);
        return raw == null ? Component.text(key) : MiniMessage.miniMessage().deserialize(raw, tags);
    }

    Component chat(String key, TagResolver... tags) {
        return prefix.append(text(key, tags));
    }
}
