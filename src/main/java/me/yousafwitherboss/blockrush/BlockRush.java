package me.yousafwitherboss.blockrush;

import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.logging.Level;

public final class BlockRush extends JavaPlugin {

    private Settings settings;
    private Arena arena;
    private Game game;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        settings = new Settings(this);
        arena = new Arena(this);
        game = new Game(this);

        Wand wand = new Wand(this);
        getServer().getPluginManager().registerEvents(wand, this);
        getServer().getPluginManager().registerEvents(new GameListener(game), this);

        PluginCommand wandCommand = getCommand("blockwand");
        wandCommand.setExecutor(wand);
        wandCommand.setTabCompleter(wand);

        EventCommand eventCommand = new EventCommand(this);
        PluginCommand command = getCommand("blockevent");
        command.setExecutor(eventCommand);
        command.setTabCompleter(eventCommand);

        getServer().getScheduler().runTask(this, this::recoverFloor);
        getServer().getScheduler().runTaskTimer(this, game::tick, 1L, 1L);
    }

    @Override
    public void onDisable() {
        if (game != null) {
            game.shutdown();
            deleteBackup();
        }
    }

    private Path backupFile() {
        return getDataPath().resolve("floor-backup.txt");
    }

    void backup(Floor floor) {
        try {
            floor.backup(backupFile());
        } catch (IOException e) {
            getLogger().log(Level.WARNING, "Could not back up the floor", e);
        }
    }

    private void recoverFloor() {
        if (!Files.exists(backupFile())) {
            return;
        }
        try {
            if (Floor.recover(backupFile())) {
                getLogger().info("The server did not stop properly last time, the event floor was put back");
            }
        } catch (IOException | RuntimeException e) {
            getLogger().log(Level.WARNING, "Could not put the event floor back", e);
        }
    }

    private void deleteBackup() {
        try {
            Files.deleteIfExists(backupFile());
        } catch (IOException e) {
            getLogger().log(Level.WARNING, "Could not delete the floor backup", e);
        }
    }

    public void reload() {
        reloadConfig();
        settings = new Settings(this);
    }

    public Settings settings() {
        return settings;
    }

    public Arena arena() {
        return arena;
    }

    public Game game() {
        return game;
    }
}
