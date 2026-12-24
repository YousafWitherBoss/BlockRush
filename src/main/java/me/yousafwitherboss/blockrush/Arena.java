package me.yousafwitherboss.blockrush;

import org.bukkit.Location;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.logging.Level;

public final class Arena {

    private final BlockRush plugin;
    private final File file;

    private Region floor;
    private Region out;
    private Spot spectate;

    Arena(BlockRush plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "arena.yml");
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        floor = Region.read(yaml.getConfigurationSection("floor"));
        out = Region.read(yaml.getConfigurationSection("out"));
        spectate = Spot.parse(yaml.getString("spectate"));
    }

    Region floor() {
        return floor;
    }

    Region out() {
        return out;
    }

    Location spectate() {
        Location saved = spectate == null ? null : spectate.location();
        if (saved != null) {
            return saved;
        }
        return new Location(floor.bukkitWorld(),
                floor.minX() + floor.width() / 2.0,
                floor.minY() + 10,
                floor.minZ() + floor.length() / 2.0);
    }

    void setFloor(Region region) {
        floor = region;
        save();
    }

    void setOut(Region region) {
        out = region;
        save();
    }

    void setSpectate(Location location) {
        spectate = Spot.of(location);
        save();
    }

    private void save() {
        YamlConfiguration yaml = new YamlConfiguration();
        if (floor != null) {
            floor.write(yaml.createSection("floor"));
        }
        if (out != null) {
            out.write(yaml.createSection("out"));
        }
        yaml.set("spectate", spectate == null ? null : spectate.toString());
        try {
            yaml.save(file);
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Could not save arena.yml", e);
        }
    }
}
