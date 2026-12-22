package com.expmerge;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;

/** 合并统计：本次运行的计数 + 跨重启累计（stats.yml）。 */
public final class Stats {

    private final JavaPlugin plugin;
    private final File file;

    private long sessionMerges;
    private long sessionOrbs;
    private long sessionExp;

    private long totalMerges;
    private long totalOrbs;
    private long totalExp;

    private long cycles;
    private long lastCycleMillis;
    private boolean dirty;

    Stats(JavaPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "stats.yml");
        load();
    }

    private void load() {
        if (!file.isFile()) {
            return;
        }
        YamlConfiguration data = YamlConfiguration.loadConfiguration(file);
        totalMerges = data.getLong("total-merges", 0L);
        totalOrbs = data.getLong("total-orbs", 0L);
        totalExp = data.getLong("total-exp", 0L);
    }

    /** 记录一次合并：absorbed 为被吸收的球数，exp 为转移的经验值 */
    void recordMerge(int absorbed, int exp) {
        sessionMerges++;
        sessionOrbs += absorbed;
        sessionExp += exp;
        totalMerges++;
        totalOrbs += absorbed;
        totalExp += exp;
        dirty = true;
    }

    void addCycle(long millis) {
        cycles++;
        lastCycleMillis = millis;
    }

    /** 有变化时才写盘 */
    void save() {
        if (!dirty) {
            return;
        }
        File folder = plugin.getDataFolder();
        if (!folder.isDirectory() && !folder.mkdirs()) {
            return;
        }
        YamlConfiguration data = new YamlConfiguration();
        data.set("total-merges", totalMerges);
        data.set("total-orbs", totalOrbs);
        data.set("total-exp", totalExp);
        try {
            data.save(file);
            dirty = false;
        } catch (IOException e) {
            plugin.getLogger().warning("保存统计失败: " + e.getMessage());
        }
    }

    public long sessionMerges() {
        return sessionMerges;
    }

    public long sessionOrbs() {
        return sessionOrbs;
    }

    public long sessionExp() {
        return sessionExp;
    }

    public long totalMerges() {
        return totalMerges;
    }

    public long totalOrbs() {
        return totalOrbs;
    }

    public long totalExp() {
        return totalExp;
    }

    public long cycles() {
        return cycles;
    }

    public long lastCycleMillis() {
        return lastCycleMillis;
    }
}
