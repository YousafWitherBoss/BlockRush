package me.yousafwitherboss.blockrush;

import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.plugin.Plugin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.IntFunction;

public final class Floor {

    private static final BlockData AIR = Material.AIR.createBlockData();

    private final Region region;
    private final World world;
    private final int width;
    private final int[] order;
    private final BlockData[] original;
    private final Pattern pattern;

    private List<Material> used = List.of();
    private List<BlockData> usedData = List.of();

    private IntFunction<BlockData> job;
    private int position;

    Floor(Region region) {
        this.region = region;
        this.world = region.bukkitWorld();
        this.width = region.width();
        this.order = chunkOrder(region);
        this.original = new BlockData[order.length];
        this.pattern = new Pattern(region.width(), region.length());
        for (int cell : order) {
            original[cell] = world.getBlockAt(x(cell), region.minY(), z(cell)).getBlockData();
        }
    }

    private static int[] chunkOrder(Region region) {
        int[] order = new int[(int) region.area()];
        int next = 0;
        for (int chunkX = region.minX() >> 4; chunkX <= region.maxX() >> 4; chunkX++) {
            for (int chunkZ = region.minZ() >> 4; chunkZ <= region.maxZ() >> 4; chunkZ++) {
                int fromX = Math.max(region.minX(), chunkX << 4);
                int toX = Math.min(region.maxX(), (chunkX << 4) + 15);
                int fromZ = Math.max(region.minZ(), chunkZ << 4);
                int toZ = Math.min(region.maxZ(), (chunkZ << 4) + 15);
                for (int x = fromX; x <= toX; x++) {
                    for (int z = fromZ; z <= toZ; z++) {
                        order[next++] = (z - region.minZ()) * region.width() + x - region.minX();
                    }
                }
            }
        }
        return order;
    }

    static Set<Long> chunks(Region region) {
        Set<Long> chunks = new HashSet<>();
        for (int x = region.minX() >> 4; x <= region.maxX() >> 4; x++) {
            for (int z = region.minZ() >> 4; z <= region.maxZ() >> 4; z++) {
                chunks.add(Chunk.getChunkKey(x, z));
            }
        }
        return chunks;
    }

    static boolean hasContainers(Region region) {
        World world = region.bukkitWorld();
        for (long key : chunks(region)) {
            Chunk chunk = world.getChunkAt((int) key, (int) (key >> 32));
            if (!chunk.getTileEntities(region::contains, false).isEmpty()) {
                return true;
            }
        }
        return false;
    }

    void backup(Path file) throws IOException {
        List<String> lines = new ArrayList<>();
        lines.add(region.world());
        lines.add(region.minX() + " " + region.minY() + " " + region.minZ() + " " + region.maxX() + " " + region.maxZ());
        int from = 0;
        for (int cell = 1; cell <= original.length; cell++) {
            if (cell == original.length || !original[cell].equals(original[from])) {
                lines.add((cell - from) + " " + original[from].getAsString());
                from = cell;
            }
        }
        Files.write(file, lines);
    }

    static boolean recover(Path file) throws IOException {
        List<String> lines = Files.readAllLines(file);
        World world = Bukkit.getWorld(lines.get(0));
        if (world == null) {
            return false;
        }
        int[] corners = Arrays.stream(lines.get(1).split(" ")).mapToInt(Integer::parseInt).toArray();
        int width = corners[3] - corners[0] + 1;
        int cell = 0;
        for (String line : lines.subList(2, lines.size())) {
            String[] run = line.split(" ", 2);
            BlockData data = Bukkit.createBlockData(run[1]);
            for (int end = cell + Integer.parseInt(run[0]); cell < end; cell++) {
                world.getBlockAt(corners[0] + cell % width, corners[1], corners[2] + cell / width).setBlockData(data, false);
            }
        }
        return true;
    }

    void keepLoaded(Plugin plugin, boolean keep) {
        for (long key : chunks(region)) {
            int x = (int) key;
            int z = (int) (key >> 32);
            if (keep) {
                world.addPluginChunkTicket(x, z, plugin);
            } else {
                world.removePluginChunkTicket(x, z, plugin);
            }
        }
    }

    private int x(int cell) {
        return region.minX() + cell % width;
    }

    private int z(int cell) {
        return region.minZ() + cell / width;
    }

    void shuffle(Stage stage, List<Material> pool) {
        used = pick(pool, Math.min(stage.blocks(), order.length), stage.lookalikes());
        usedData = used.stream().map(Material::createBlockData).toList();

        pattern.shuffle(used.size(), stage.group());
        begin(cell -> usedData.get(pattern.kindAt(cell)));
    }

    private static List<Material> pick(List<Material> pool, int amount, boolean lookalikes) {
        List<Material> shuffled = new ArrayList<>(pool);
        Collections.shuffle(shuffled);
        List<Material> picked = new ArrayList<>();
        Set<String> colours = new HashSet<>();
        for (Material material : shuffled) {
            if (picked.size() == amount) {
                break;
            }
            if (lookalikes || colours.add(Names.colour(material))) {
                picked.add(material);
            }
        }
        return picked;
    }

    Material randomBlock(Material last) {
        List<Material> options = new ArrayList<>();
        for (int kind = 0; kind < used.size(); kind++) {
            if (pattern.has(kind)) {
                options.add(used.get(kind));
            }
        }
        if (options.size() > 1) {
            options.remove(last);
        }
        return options.get(ThreadLocalRandom.current().nextInt(options.size()));
    }

    void dropAllExcept(Material safe) {
        int keep = used.indexOf(safe);
        begin(cell -> pattern.kindAt(cell) == keep ? null : AIR);
    }

    void restore() {
        begin(cell -> original[cell]);
    }

    private void begin(IntFunction<BlockData> next) {
        job = next;
        position = 0;
    }

    boolean work(int limit) {
        if (job == null) {
            return true;
        }
        int end = (int) Math.min(order.length, (long) position + limit);
        while (position < end) {
            int cell = order[position++];
            BlockData data = job.apply(cell);
            if (data != null) {
                world.getBlockAt(x(cell), region.minY(), z(cell)).setBlockData(data, false);
            }
        }
        if (position == order.length) {
            job = null;
        }
        return job == null;
    }

    Location spot(int index, int total) {
        int perRow = (int) Math.ceil(Math.sqrt((double) total * width / region.length()));
        int rows = (int) Math.ceil((double) total / perRow);
        double x = region.minX() + (index % perRow + 0.5) * width / perRow;
        double z = region.minZ() + (index / perRow + 0.5) * region.length() / rows;
        return new Location(world, x, region.minY() + 1, z);
    }
}
