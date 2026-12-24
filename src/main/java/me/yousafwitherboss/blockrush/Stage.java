package me.yousafwitherboss.blockrush;

import org.bukkit.configuration.ConfigurationSection;

public record Stage(String name, int fromRound, double seconds, double dropSeconds, int blocks, int group, boolean lookalikes) {

    static Stage read(ConfigurationSection section) {
        return new Stage(
                section.getName(),
                section.getInt("from-round", 1),
                Math.max(0.5, section.getDouble("seconds", 5)),
                Math.max(1, section.getDouble("drop-seconds", 3)),
                Math.max(2, section.getInt("blocks", 15)),
                Math.max(1, section.getInt("group", 5)),
                section.getBoolean("lookalikes", true));
    }
}
