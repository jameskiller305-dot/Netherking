package dev.netherking.shard;

import dev.netherking.NetherKingPlugin;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Color;
import org.bukkit.ExplosionResult;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Level;

final class Corruption {

    private record Plan(int x, int z, int surf, int top, double dist) {
    }

    private final NetherKingPlugin plugin;
    private final World world;
    private final int cx;
    private final int cz;
    private final int radius;
    private final int spreadTicks;
    private final int atmosphereTicks;
    private final boolean respect;
    private final Set<Material> natural = EnumSet.noneOf(Material.class);
    private final Set<Material> shielded = EnumSet.noneOf(Material.class);
    private final Random rnd = new Random();
    private final List<int[]> cols = new ArrayList<>();
    private final List<Chunk> held = new ArrayList<>();
    private final Set<UUID> timeSet = new HashSet<>();
    private BlockDisplay source;
    private BukkitTask task;
    private int next;
    private int tick;
    private boolean finished;

    Corruption(NetherKingPlugin plugin, World world, int cx, int cz, UUID caster) {
        this.plugin = plugin;
        this.world = world;
        this.cx = cx;
        this.cz = cz;
        this.radius = Math.max(8, plugin.getConfig().getInt("corruption.diameter", 100) / 2);
        this.spreadTicks = Math.max(20, plugin.getConfig().getInt("corruption.spread-seconds", 20) * 20);
        this.atmosphereTicks = Math.max(0, plugin.getConfig().getInt("wrath.atmosphere-seconds", 120) * 20);
        this.respect = plugin.getConfig().getBoolean("corruption.respect-protection", true);
        load(plugin.getConfig().getStringList("corruption.replace-natural"), natural);
        load(plugin.getConfig().getStringList("corruption.protected-materials"), shielded);
    }

    private static void load(List<String> names, Set<Material> out) {
        for (String n : names) {
            Material m = Material.matchMaterial(n);
            if (m != null) out.add(m);
        }
    }

    void start() {
        for (int dx = -radius; dx <= radius; dx++)
            for (int dz = -radius; dz <= radius; dz++) {
                int d2 = dx * dx + dz * dz;
                if (d2 <= radius * radius) cols.add(new int[]{cx + dx, cz + dz, d2});
            }
        cols.sort(Comparator.comparingInt(a -> a[2]));
        List<CompletableFuture<Chunk>> futures = new ArrayList<>();
        for (int x = (cx - radius) >> 4; x <= (cx + radius) >> 4; x++)
            for (int z = (cz - radius) >> 4; z <= (cz + radius) >> 4; z++) {
                futures.add(world.getChunkAtAsync(x, z, true).thenApply(c -> {
                    c.addPluginChunkTicket(plugin);
                    synchronized (held) {
                        held.add(c);
                    }
                    return c;
                }));
            }
        CompletableFuture.allOf(futures.toArray(new CompletableFuture[0]))
                .thenRun(() -> Bukkit.getScheduler().runTask(plugin, this::begin));
    }

    private void begin() {
        source = world.spawn(new Location(world, cx + 0.5, world.getHighestBlockYAt(cx, cz) + 1, cz + 0.5), BlockDisplay.class, e -> {
            e.setBlock(Material.AIR.createBlockData());
            e.setPersistent(false);
        });
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::run, 1L, 1L);
    }

    private void run() {
        try {
            tick++;
            if (!finished) spread();
            if (tick % 10 == 0) rim();
            if (finished && tick % 20 == 0) atmosphere();
            if (finished && tick >= spreadTicks + atmosphereTicks) end();
        } catch (Throwable t) {
            plugin.getLogger().log(Level.SEVERE, "Corruption failed", t);
            end();
        }
    }

    private double front() {
        return radius * Math.min(1.0, tick / (double) spreadTicks);
    }

    private void spread() {
        double r = front();
        double r2 = r * r;
        List<Plan> plans = new ArrayList<>();
        int budget = 500;
        while (next < cols.size() && cols.get(next)[2] <= r2 && budget-- > 0) {
            int[] c = cols.get(next++);
            Plan p = plan(c[0], c[1], Math.sqrt(c[2]));
            if (p != null) plans.add(p);
        }
        if (!plans.isEmpty()) apply(filter(plans));
        int pts = 70;
        Particle.DustOptions dust = new Particle.DustOptions(Color.fromRGB(170, 0, 20), 2.5f);
        for (int i = 0; i < pts; i++) {
            double a = i * 2 * Math.PI / pts;
            int x = cx + (int) Math.round(Math.cos(a) * r);
            int z = cz + (int) Math.round(Math.sin(a) * r);
            world.spawnParticle(Particle.DUST, new Location(world, x + 0.5, world.getHighestBlockYAt(x, z) + 1.5, z + 0.5), 2, 0.3, 0.5, 0.3, 0, dust);
        }
        if (next >= cols.size() && tick >= spreadTicks) finished = true;
    }

    private Plan plan(int x, int z, double dist) {
        int surf = world.getHighestBlockYAt(x, z);
        int y = surf;
        int guard = 0;
        while (y > world.getMinHeight() && guard++ < 48) {
            Material m = world.getBlockAt(x, y, z).getType();
            if (m == Material.WATER || m == Material.LAVA || shielded.contains(m)) return null;
            if (m.isAir() || Tag.LEAVES.isTagged(m) || Tag.LOGS.isTagged(m) || Tag.REPLACEABLE.isTagged(m) || Tag.FLOWERS.isTagged(m)) {
                y--;
                continue;
            }
            if (natural.contains(m)) return new Plan(x, z, y, surf, dist);
            return null;
        }
        return null;
    }

    private List<Plan> filter(List<Plan> plans) {
        if (!respect) return plans;
        List<Block> blocks = new ArrayList<>();
        for (Plan p : plans) blocks.add(world.getBlockAt(p.x(), p.surf(), p.z()));
        EntityExplodeEvent ev = new EntityExplodeEvent(source, new Location(world, cx, plans.get(0).surf(), cz), blocks, 0f, ExplosionResult.DESTROY);
        Bukkit.getPluginManager().callEvent(ev);
        if (ev.isCancelled()) return List.of();
        Set<Long> allowed = new HashSet<>();
        for (Block b : ev.blockList()) allowed.add(key(b.getX(), b.getZ()));
        List<Plan> out = new ArrayList<>();
        for (Plan p : plans) if (allowed.contains(key(p.x(), p.z()))) out.add(p);
        return out;
    }

    private static long key(int x, int z) {
        return ((long) x << 32) ^ (z & 0xFFFFFFFFL);
    }

    private Material surfaceFor(double dist) {
        double q = dist / radius;
        double v = rnd.nextDouble();
        if (q > 0.92 && rnd.nextDouble() < (q - 0.92) / 0.08) return null;
        if (q < 0.12) return v < 0.35 ? Material.MAGMA_BLOCK : v < 0.75 ? Material.BLACKSTONE : Material.CRYING_OBSIDIAN;
        if (((int) (dist / 5)) % 2 == 0)
            return v < 0.7 ? Material.CRIMSON_NYLIUM : v < 0.85 ? Material.NETHERRACK : v < 0.95 ? Material.BLACKSTONE : Material.MAGMA_BLOCK;
        return v < 0.55 ? Material.NETHERRACK : v < 0.8 ? Material.CRIMSON_NYLIUM : v < 0.9 ? Material.NETHER_WART_BLOCK : Material.BLACKSTONE;
    }

    private void apply(List<Plan> plans) {
        for (Plan p : plans) {
            for (int y = p.top(); y > p.surf(); y--) {
                Block b = world.getBlockAt(p.x(), y, p.z());
                Material m = b.getType();
                if (m.isAir()) continue;
                if (Tag.LEAVES.isTagged(m)) b.setType(rnd.nextDouble() < 0.08 ? Material.SHROOMLIGHT : Material.NETHER_WART_BLOCK, false);
                else if (Tag.LOGS.isTagged(m)) b.setType(Material.CRIMSON_STEM, false);
                else b.setType(Material.AIR, false);
            }
            Material sm = surfaceFor(p.dist());
            if (sm == null) continue;
            Block top = world.getBlockAt(p.x(), p.surf(), p.z());
            top.setType(sm, false);
            for (int d = 1; d <= 2; d++) {
                Block under = world.getBlockAt(p.x(), p.surf() - d, p.z());
                if (natural.contains(under.getType())) under.setType(Material.NETHERRACK, false);
            }
            Block above = world.getBlockAt(p.x(), p.surf() + 1, p.z());
            double roll = rnd.nextDouble();
            if (above.getType().isAir()) {
                if (sm == Material.CRIMSON_NYLIUM && roll < 0.07) above.setType(roll < 0.02 ? Material.CRIMSON_FUNGUS : Material.CRIMSON_ROOTS, false);
                else if (roll > 0.994) {
                    int h = 3 + rnd.nextInt(6);
                    for (int i = 1; i <= h; i++) world.getBlockAt(p.x(), p.surf() + i, p.z()).setType(i % 3 == 0 ? Material.BLACKSTONE : Material.BASALT, false);
                }
            }
        }
    }

    private void rim() {
        double r = finished ? radius : front();
        Particle.DustOptions dust = new Particle.DustOptions(Color.fromRGB(190, 0, 25), 3.5f);
        for (int i = 0; i < 24; i++) {
            double a = i * 2 * Math.PI / 24;
            int x = cx + (int) Math.round(Math.cos(a) * r);
            int z = cz + (int) Math.round(Math.sin(a) * r);
            int gy = world.getHighestBlockYAt(x, z);
            for (int h = 0; h < 40; h += 2)
                world.spawnParticle(Particle.DUST, new Location(world, x + 0.5, gy + h, z + 0.5), 1, 0.2, 0, 0.2, 0, dust);
        }
    }

    private void atmosphere() {
        Set<UUID> inside = new HashSet<>();
        for (Player p : world.getPlayers()) {
            double dx = p.getLocation().getX() - cx;
            double dz = p.getLocation().getZ() - cz;
            if (dx * dx + dz * dz > (radius + 10) * (radius + 10)) continue;
            inside.add(p.getUniqueId());
            p.setPlayerTime(18000, false);
            timeSet.add(p.getUniqueId());
            world.spawnParticle(Particle.CRIMSON_SPORE, p.getLocation().add(0, 2, 0), 30, 8, 4, 8, 0);
            world.spawnParticle(Particle.ASH, p.getLocation().add(0, 3, 0), 30, 10, 5, 10, 0);
        }
        for (UUID id : new ArrayList<>(timeSet)) {
            if (inside.contains(id)) continue;
            Player p = Bukkit.getPlayer(id);
            if (p != null) p.resetPlayerTime();
            timeSet.remove(id);
        }
    }

    private void end() {
        if (task != null) task.cancel();
        task = null;
        for (UUID id : timeSet) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) p.resetPlayerTime();
        }
        timeSet.clear();
        if (source != null && source.isValid()) source.remove();
        synchronized (held) {
            for (Chunk c : held) c.removePluginChunkTicket(plugin);
            held.clear();
        }
    }
}
