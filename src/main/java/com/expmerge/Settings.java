package com.expmerge;

import org.bukkit.configuration.file.FileConfiguration;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** config.yml 中的全部可调参数，reload 时整体重建。 */
public final class Settings {

    /** 分组方式 */
    public enum Mode {
        RADIUS, CHUNK, WORLD
    }

    public Mode mode = Mode.RADIUS;
    public double radius = 5.0;
    public int minOrbs = 2;
    public int minOrbExp = 1;
    public int maxOrbExp = 0;
    public int maxGroupSize = 128;
    public int maxGroupsPerCycle = 200;
    public long maxMillisPerCycle = 8L;
    public int checkInterval = 20;
    public boolean skipEmptyWorlds = true;

    public boolean animation = true;
    public double animationSpeed = 0.2;
    public int maxAnimationTicks = 60;

    public int maxSingleOrbExp = 32767;

    public String effect = "PARTICLE";
    public int particleCount = 8;
    public String soundKey = "entity.experience_orb.pickup";
    public float soundVolume = 0.3f;
    public float soundPitch = 1.4f;
    public boolean notifyPlayer = true;
    public String notifyMessage = "&b+{exp} XP";
    public boolean ignoreCustomName = true;

    public final Set<String> enabledWorlds = new HashSet<>();
    public final Set<String> disabledWorlds = new HashSet<>();

    public void load(FileConfiguration config) {
        try {
            mode = Mode.valueOf(config.getString("merge-mode", "RADIUS").trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            mode = Mode.RADIUS;
        }

        radius = Math.max(0.5, config.getDouble("merge-radius", 5.0));
        minOrbs = Math.max(2, config.getInt("min-orbs", 2));
        minOrbExp = Math.max(0, config.getInt("min-orb-exp", 1));
        maxOrbExp = Math.max(0, config.getInt("max-orb-exp", 0));
        maxGroupSize = Math.max(2, config.getInt("max-group-size", 128));
        maxGroupsPerCycle = Math.max(1, config.getInt("max-groups-per-cycle", 200));
        maxMillisPerCycle = Math.max(1L, config.getLong("max-millis-per-cycle", 8L));
        checkInterval = Math.max(1, config.getInt("check-interval", 20));
        skipEmptyWorlds = config.getBoolean("skip-empty-worlds", true);

        animation = config.getBoolean("enable-animation", true);
        animationSpeed = Math.max(0.0, config.getDouble("animation-speed", 0.2));
        maxAnimationTicks = Math.max(1, config.getInt("max-animation-tick", 60));

        maxSingleOrbExp = Math.max(0, config.getInt("max-single-orb-exp", 32767));

        effect = config.getString("merge-effect", "PARTICLE").trim().toUpperCase(Locale.ROOT);
        particleCount = Math.max(0, Math.min(100, config.getInt("particle-count", 8)));
        soundKey = config.getString("sound", "entity.experience_orb.pickup");
        soundVolume = (float) Math.max(0.0, Math.min(4.0, config.getDouble("sound-volume", 0.3)));
        soundPitch = (float) Math.max(0.1, Math.min(4.0, config.getDouble("sound-pitch", 1.4)));
        notifyPlayer = config.getBoolean("notify-player", true);
        notifyMessage = config.getString("notify-message", "&b+{exp} XP");
        ignoreCustomName = config.getBoolean("ignore-custom-name", true);

        enabledWorlds.clear();
        for (String name : config.getStringList("enabled-worlds")) {
            if (name != null && !name.isBlank()) {
                enabledWorlds.add(name.trim().toLowerCase(Locale.ROOT));
            }
        }
        disabledWorlds.clear();
        for (String name : config.getStringList("disabled-worlds")) {
            if (name != null && !name.isBlank()) {
                disabledWorlds.add(name.trim().toLowerCase(Locale.ROOT));
            }
        }
    }

    /** 黑名单优先；白名单为空时表示所有世界都启用 */
    public boolean isWorldEnabled(String worldName) {
        String key = worldName.toLowerCase(Locale.ROOT);
        if (disabledWorlds.contains(key)) {
            return false;
        }
        return enabledWorlds.isEmpty() || enabledWorlds.contains(key);
    }
}
