package me.yousafwitherboss.blockrush;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;

public record Region(String world, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {

    static Region between(Location a, Location b) {
        return new Region(a.getWorld().getName(),
                Math.min(a.getBlockX(), b.getBlockX()),
                Math.min(a.getBlockY(), b.getBlockY()),
                Math.min(a.getBlockZ(), b.getBlockZ()),
                Math.max(a.getBlockX(), b.getBlockX()),
                Math.max(a.getBlockY(), b.getBlockY()),
                Math.max(a.getBlockZ(), b.getBlockZ()));
    }

    static Region read(ConfigurationSection section) {
        if (section == null || section.getString("world") == null) {
            return null;
        }
        return new Region(section.getString("world"),
                section.getInt("min.x"), section.getInt("min.y"), section.getInt("min.z"),
                section.getInt("max.x"), section.getInt("max.y"), section.getInt("max.z"));
    }

    void write(ConfigurationSection section) {
        section.set("world", world);
        section.set("min.x", minX);
        section.set("min.y", minY);
        section.set("min.z", minZ);
        section.set("max.x", maxX);
        section.set("max.y", maxY);
        section.set("max.z", maxZ);
    }

    World bukkitWorld() {
        return Bukkit.getWorld(world);
    }

    int width() {
        return maxX - minX + 1;
    }

    int length() {
        return maxZ - minZ + 1;
    }

    long area() {
        return (long) width() * length();
    }

    boolean contains(Location location) {
        return covers(location) && location.getY() >= minY && location.getY() < maxY + 1;
    }

    boolean covers(Location location) {
        return location.getX() >= minX && location.getX() < maxX + 1
                && location.getZ() >= minZ && location.getZ() < maxZ + 1;
    }

    boolean contains(Block block) {
        return block.getX() >= minX && block.getX() <= maxX
                && block.getY() >= minY && block.getY() <= maxY
                && block.getZ() >= minZ && block.getZ() <= maxZ
                && block.getWorld().getName().equals(world);
    }
}
