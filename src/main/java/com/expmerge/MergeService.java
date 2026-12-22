package com.expmerge;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ExperienceOrb;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 经验球的分组、合并与吸附动画。
 *
 * <p>每次扫描按时间/组数预算分批处理，保证不会因为球太多而卡服；
 * 正在合并的球会进入 busy 集合，避免下一轮重复选中。</p>
 */
public final class MergeService {

    /** 一次正在进行的吸附动画 */
    private static final class Pull {
        final UUID target;
        final List<UUID> sources = new ArrayList<>();
        int exp;
        int absorbed;
        int ticks;

        Pull(UUID target) {
            this.target = target;
        }
    }

    private final ExpMergePlugin plugin;
    private final Map<UUID, Pull> pulls = new HashMap<>();
    private final Map<UUID, Long> splitGuard = new HashMap<>();
    private final Set<UUID> busy = new HashSet<>();

    private boolean enabled = true;
    private double lastScanMillis;

    MergeService(ExpMergePlugin plugin) {
        this.plugin = plugin;
    }

    public boolean isEnabled() {
        return enabled;
    }

    /** 开关自动合并；关闭时取消所有进行中的动画（经验值先落到目标球上，不会丢失） */
    public void setEnabled(boolean value) {
        enabled = value;
        if (!value) {
            finishAllPulls();
        }
    }

    public int pendingPulls() {
        return pulls.size();
    }

    public double lastScanMillis() {
        return lastScanMillis;
    }

    /** 全量扫描一轮（受 enabled 控制），返回合并组数 */
    public int scan() {
        if (!enabled) {
            return 0;
        }
        Settings settings = plugin.getSettings();
        long start = System.nanoTime();
        int groups = 0;
        for (World world : Bukkit.getWorlds()) {
            if (groups >= settings.maxGroupsPerCycle) {
                break;
            }
            if (!settings.isWorldEnabled(world.getName())) {
                continue;
            }
            if (settings.skipEmptyWorlds && world.getPlayers().isEmpty()) {
                continue;
            }
            groups += mergeWorld(world, settings, start, settings.maxGroupsPerCycle - groups);
            if (elapsed(start) > settings.maxMillisPerCycle) {
                break;
            }
        }
        lastScanMillis = elapsed(start);
        plugin.getStats().addCycle(Math.round(lastScanMillis));
        return groups;
    }

    /** 手动合并指定世界（或全部世界），返回 {组数, 吸收球数} */
    public int[] mergeNow(World world) {
        long before = plugin.getStats().sessionOrbs();
        int groups;
        if (world == null) {
            groups = scan();
        } else {
            Settings settings = plugin.getSettings();
            long start = System.nanoTime();
            groups = mergeWorld(world, settings, start, settings.maxGroupsPerCycle);
            lastScanMillis = elapsed(start);
            plugin.getStats().addCycle(Math.round(lastScanMillis));
        }
        return new int[]{groups, (int) (plugin.getStats().sessionOrbs() - before)};
    }

    private int mergeWorld(World world, Settings settings, long start, int budget) {
        List<ExperienceOrb> orbs = new ArrayList<>();
        for (ExperienceOrb orb : world.getEntitiesByClass(ExperienceOrb.class)) {
            if (eligible(orb, settings)) {
                orbs.add(orb);
            }
        }
        if (orbs.size() < settings.minOrbs) {
            return 0;
        }

        if (settings.mode == Settings.Mode.WORLD) {
            return mergeGroup(orbs, settings) ? 1 : 0;
        }

        int merged = 0;
        if (settings.mode == Settings.Mode.CHUNK) {
            Map<Long, List<ExperienceOrb>> chunks = new HashMap<>();
            for (ExperienceOrb orb : orbs) {
                Location loc = orb.getLocation();
                long key = pack(loc.getBlockX() >> 4, loc.getBlockZ() >> 4);
                chunks.computeIfAbsent(key, ignored -> new ArrayList<>()).add(orb);
            }
            for (List<ExperienceOrb> group : chunks.values()) {
                if (merged >= budget || elapsed(start) > settings.maxMillisPerCycle) {
                    break;
                }
                if (group.size() < settings.minOrbs) {
                    continue;
                }
                if (mergeGroup(group, settings)) {
                    merged++;
                }
            }
            return merged;
        }

        // RADIUS：以半径作为网格边长，只需检查相邻 3x3 个格子
        Map<Long, List<ExperienceOrb>> grid = new HashMap<>();
        for (ExperienceOrb orb : orbs) {
            Location loc = orb.getLocation();
            long key = pack(cell(loc.getX(), settings.radius), cell(loc.getZ(), settings.radius));
            grid.computeIfAbsent(key, ignored -> new ArrayList<>()).add(orb);
        }

        double radiusSq = settings.radius * settings.radius;
        Set<UUID> used = new HashSet<>();
        for (ExperienceOrb orb : orbs) {
            if (merged >= budget || elapsed(start) > settings.maxMillisPerCycle) {
                break;
            }
            if (used.contains(orb.getUniqueId())) {
                continue;
            }
            List<ExperienceOrb> group = collect(orb, grid, used, settings, radiusSq);
            if (group.size() < settings.minOrbs) {
                continue;
            }
            for (ExperienceOrb member : group) {
                used.add(member.getUniqueId());
            }
            if (mergeGroup(group, settings)) {
                merged++;
            }
        }
        return merged;
    }

    /** 从 seed 出发做广度优先扩散，收集半径内（传递可达）的所有球 */
    private List<ExperienceOrb> collect(ExperienceOrb seed, Map<Long, List<ExperienceOrb>> grid,
                                        Set<UUID> used, Settings settings, double radiusSq) {
        List<ExperienceOrb> group = new ArrayList<>();
        ArrayDeque<ExperienceOrb> queue = new ArrayDeque<>();
        Set<UUID> seen = new HashSet<>();
        group.add(seed);
        queue.add(seed);
        seen.add(seed.getUniqueId());

        while (!queue.isEmpty() && group.size() < settings.maxGroupSize) {
            ExperienceOrb current = queue.poll();
            Location currentLoc = current.getLocation();
            int cx = cell(currentLoc.getX(), settings.radius);
            int cz = cell(currentLoc.getZ(), settings.radius);
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    List<ExperienceOrb> neighbors = grid.get(pack(cx + dx, cz + dz));
                    if (neighbors == null) {
                        continue;
                    }
                    for (ExperienceOrb other : neighbors) {
                        if (group.size() >= settings.maxGroupSize) {
                            break;
                        }
                        if (!seen.add(other.getUniqueId()) || used.contains(other.getUniqueId())) {
                            continue;
                        }
                        if (other.getWorld() != current.getWorld()) {
                            continue;
                        }
                        if (other.getLocation().distanceSquared(currentLoc) > radiusSq) {
                            continue;
                        }
                        group.add(other);
                        queue.add(other);
                    }
                }
            }
        }
        return group;
    }

    /** 把一组球合并成一个：经验值累加到最大的一颗上，其余被吸收 */
    private boolean mergeGroup(List<ExperienceOrb> group, Settings settings) {
        if (group.size() < settings.minOrbs) {
            return false;
        }
        ExperienceOrb target = group.get(0);
        int total = 0;
        for (ExperienceOrb orb : group) {
            if (!orb.isValid()) {
                total = -1;
                break;
            }
            total += orb.getExperience();
            if (orb.getExperience() > target.getExperience()) {
                target = orb;
            }
        }
        if (total < 0) {
            return false;
        }
        List<ExperienceOrb> sources = new ArrayList<>(group.size());
        for (ExperienceOrb orb : group) {
            if (orb != target) {
                sources.add(orb);
            }
        }
        if (sources.isEmpty()) {
            return false;
        }

        int moved = total - target.getExperience();
        if (enabled && settings.animation && settings.animationSpeed > 0 && sources.size() <= 32) {
            Pull pull = new Pull(target.getUniqueId());
            pull.exp = moved;
            busy.add(pull.target);
            for (ExperienceOrb source : sources) {
                pull.sources.add(source.getUniqueId());
                busy.add(source.getUniqueId());
            }
            pulls.put(pull.target, pull);
            return true;
        }
        absorb(target, sources, moved, settings);
        return true;
    }

    /** 立即吸收：移除其余球，把经验值写到目标球（超过上限时拆分） */
    private void absorb(ExperienceOrb target, List<ExperienceOrb> sources, int exp, Settings settings) {
        Location loc = target.getLocation();
        int count = 0;
        for (ExperienceOrb source : sources) {
            if (source.isValid()) {
                source.remove();
                count++;
            }
            busy.remove(source.getUniqueId());
        }
        if (count == 0) {
            return;
        }
        applyExperience(target, target.getExperience() + exp, settings);
        plugin.getStats().recordMerge(count, exp);
        playEffect(loc, exp, settings);
    }

    /** 吸附动画：每 tick 把源球以固定速度推向目标球，靠近后吸收 */
    public void animationTick() {
        if (pulls.isEmpty()) {
            return;
        }
        Settings settings = plugin.getSettings();
        Iterator<Map.Entry<UUID, Pull>> iterator = pulls.entrySet().iterator();
        while (iterator.hasNext()) {
            Pull pull = iterator.next().getValue();
            Entity entity = Bukkit.getEntity(pull.target);
            if (!(entity instanceof ExperienceOrb target) || !target.isValid()) {
                release(pull);
                iterator.remove();
                continue;
            }

            pull.ticks++;
            Location targetLoc = target.getLocation();
            Iterator<UUID> sources = pull.sources.iterator();
            while (sources.hasNext()) {
                UUID id = sources.next();
                Entity sourceEntity = Bukkit.getEntity(id);
                if (!(sourceEntity instanceof ExperienceOrb source) || !source.isValid()) {
                    sources.remove();
                    busy.remove(id);
                    continue;
                }
                Location sourceLoc = source.getLocation();
                double distance = sourceLoc.distance(targetLoc);
                if (distance <= 1.0 || pull.ticks > settings.maxAnimationTicks) {
                    source.remove();
                    sources.remove();
                    busy.remove(id);
                    pull.absorbed++;
                    continue;
                }
                Vector direction = targetLoc.toVector().subtract(sourceLoc.toVector());
                if (direction.lengthSquared() < 1.0E-4) {
                    source.remove();
                    sources.remove();
                    busy.remove(id);
                    pull.absorbed++;
                    continue;
                }
                source.setVelocity(direction.normalize().multiply(settings.animationSpeed * 2.0));
            }

            if (pull.sources.isEmpty()) {
                if (pull.absorbed > 0) {
                    applyExperience(target, target.getExperience() + pull.exp, settings);
                    plugin.getStats().recordMerge(pull.absorbed, pull.exp);
                    playEffect(target.getLocation(), pull.exp, settings);
                }
                busy.remove(pull.target);
                iterator.remove();
            }
        }
    }

    /** 关服 / 关闭功能时把动画中的球立即结算，避免经验值丢失 */
    private void finishAllPulls() {
        Settings settings = plugin.getSettings();
        for (Pull pull : pulls.values()) {
            Entity entity = Bukkit.getEntity(pull.target);
            int absorbed = 0;
            for (UUID id : pull.sources) {
                Entity sourceEntity = Bukkit.getEntity(id);
                if (sourceEntity instanceof ExperienceOrb source && source.isValid()) {
                    source.remove();
                    absorbed++;
                }
                busy.remove(id);
            }
            if (entity instanceof ExperienceOrb target && target.isValid() && absorbed > 0) {
                applyExperience(target, target.getExperience() + pull.exp, settings);
                plugin.getStats().recordMerge(absorbed, pull.exp);
            }
            busy.remove(pull.target);
        }
        pulls.clear();
    }

    private void release(Pull pull) {
        for (UUID id : pull.sources) {
            busy.remove(id);
        }
        busy.remove(pull.target);
    }

    /** 写入经验值；超过单球上限时拆成多个球，并短暂保护新球不被立刻重新合并 */
    private void applyExperience(ExperienceOrb target, int total, Settings settings) {
        int cap = settings.maxSingleOrbExp;
        if (cap <= 0 || total <= cap) {
            target.setExperience(total);
            return;
        }
        World world = target.getWorld();
        Location loc = target.getLocation();
        target.setExperience(cap);
        int remaining = total - cap;
        long now = System.currentTimeMillis();
        while (remaining > 0) {
            int part = Math.min(cap, remaining);
            remaining -= part;
            int value = part;
            ExperienceOrb extra = world.spawn(loc.clone(), ExperienceOrb.class, orb -> orb.setExperience(value));
            splitGuard.put(extra.getUniqueId(), now + 60_000L);
        }
    }

    private boolean eligible(ExperienceOrb orb, Settings settings) {
        if (!orb.isValid()) {
            return false;
        }
        UUID id = orb.getUniqueId();
        if (busy.contains(id) || guarded(id)) {
            return false;
        }
        int exp = orb.getExperience();
        if (exp < settings.minOrbExp) {
            return false;
        }
        if (settings.maxOrbExp > 0 && exp > settings.maxOrbExp) {
            return false;
        }
        if (settings.ignoreCustomName && orb.getCustomName() != null) {
            return false;
        }
        return settings.isWorldEnabled(orb.getWorld().getName());
    }

    private boolean guarded(UUID id) {
        Long until = splitGuard.get(id);
        if (until == null) {
            return false;
        }
        if (until < System.currentTimeMillis()) {
            splitGuard.remove(id);
            return false;
        }
        return true;
    }

    private void playEffect(Location loc, int exp, Settings settings) {
        World world = loc.getWorld();
        if (world == null) {
            return;
        }
        if ("PARTICLE".equals(settings.effect) || "BOTH".equals(settings.effect)) {
            if (settings.particleCount > 0) {
                world.spawnParticle(Particle.HAPPY_VILLAGER, loc.clone().add(0.0, 0.3, 0.0),
                        settings.particleCount, 0.4, 0.4, 0.4, 0.0);
            }
        }
        if ("SOUND".equals(settings.effect) || "BOTH".equals(settings.effect)) {
            world.playSound(loc, settings.soundKey, settings.soundVolume, settings.soundPitch);
        }
        if (settings.notifyPlayer) {
            Component message = LegacyComponentSerializer.legacyAmpersand()
                    .deserialize(settings.notifyMessage.replace("{exp}", String.valueOf(exp)));
            for (Player player : world.getPlayers()) {
                if (player.getLocation().distanceSquared(loc) <= 64.0) {
                    player.sendActionBar(message);
                }
            }
        }
    }

    private static int cell(double coordinate, double size) {
        return (int) Math.floor(coordinate / size);
    }

    private static long pack(int a, int b) {
        return ((long) a << 32) ^ (b & 0xFFFFFFFFL);
    }

    private static double elapsed(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000.0;
    }
}
