package com.expmerge;

import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

/**
 * ExpMerge 2.0：把附近的经验球合并成一个，总经验值不变。
 *
 * <p>相对 1.x 的主要增强：三种分组模式（半径 / 区块 / 全世界）、单轮扫描的
 * 时间与组数预算、世界黑白名单、合并特效与动作栏提示、超过单球上限的经验拆分、
 * 会话与累计统计、/xpm 子命令与中英文语言文件。</p>
 */
public final class ExpMergePlugin extends JavaPlugin {

    private Settings settings;
    private Stats stats;
    private MergeService service;

    private BukkitTask scanTask;
    private BukkitTask animationTask;
    private BukkitTask saveTask;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        settings = new Settings();
        settings.load(getConfig());
        Lang.load(this, getConfig().getString("language", "zh"));
        stats = new Stats(this);
        service = new MergeService(this);

        PluginCommand command = getCommand("xpm");
        if (command != null) {
            ExpCommand executor = new ExpCommand(this);
            command.setExecutor(executor);
            command.setTabCompleter(executor);
        }

        startTasks();
        getLogger().info("ExpMerge " + getPluginMeta().getVersion() + " 已启用：模式 " + settings.mode
                + "，半径 " + settings.radius + "，间隔 " + settings.checkInterval + " tick");
    }

    @Override
    public void onDisable() {
        stopTasks();
        if (service != null) {
            service.setEnabled(false);
        }
        if (stats != null) {
            stats.save();
        }
    }

    /** 按最新配置重建全部定时任务 */
    private void startTasks() {
        stopTasks();
        scanTask = Bukkit.getScheduler().runTaskTimer(this, service::scan,
                40L, Math.max(1, settings.checkInterval));
        animationTask = Bukkit.getScheduler().runTaskTimer(this, service::animationTick, 1L, 1L);
        saveTask = Bukkit.getScheduler().runTaskTimer(this, stats::save, 6000L, 6000L);
    }

    private void stopTasks() {
        if (scanTask != null) {
            scanTask.cancel();
            scanTask = null;
        }
        if (animationTask != null) {
            animationTask.cancel();
            animationTask = null;
        }
        if (saveTask != null) {
            saveTask.cancel();
            saveTask = null;
        }
    }

    /** /xpm reload：重新读取 config.yml 与语言文件，并按新间隔重建任务 */
    public void reloadAll() {
        reloadConfig();
        settings.load(getConfig());
        Lang.load(this, getConfig().getString("language", "zh"));
        startTasks();
    }

    public Settings getSettings() {
        return settings;
    }

    public Stats getStats() {
        return stats;
    }

    public MergeService getService() {
        return service;
    }
}
