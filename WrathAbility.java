package dev.netherking.shard;

import dev.netherking.NetherKingPlugin;
import dev.netherking.fx.FakeBlocks;
import dev.netherking.fx.GodModel;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.Light;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Wrath of the Fallen God.
 *
 * Everything the players see is made of BLOCKS (client-side fake blocks) and particles, never of
 * Java-only display entities, so Java and Bedrock (Geyser) players see exactly the same thing:
 * the cracked ground, the crimson skeletal god clawing out of the earth, both hands rising to the sky,
 * the energy orb, the beam and the impact.
 */
final class WrathAbility {

    private final NetherKingPlugin plugin;
    private final ShardManager shard;
    private final Player caster;
    private final UUID casterId;
    private final World world;
    private final Random rnd = new Random();
    private final int chargeTicks;
    private final double kingDistance;
    private final double viewRadius;
    private final Set<UUID> vignetted = new HashSet<>();
    private final Set<UUID> struck = new HashSet<>();
    private final Map<Material, BlockData> data = new HashMap<>();

    private GodModel model;
    private FakeBlocks blocks;
    private double scale;
    private int ax, ay, az;
    private int fwdX, fwdZ, rightX, rightZ;
    private Vector forward;
    private Location anchor;
    private Location orb;
    private Location lastEye;
    private Location impact;
    private Vector beamDir;
    private double beamLen;
    private double orbRadius;
    private double beamRadius;
    private double blastRadius;
    private double curU;
    private double curArm;
    private List<Long> godKeys = new ArrayList<>();
    private Map<Long, BlockData> godCells = new HashMap<>();
    private Map<Long, BlockData> craterCells = new HashMap<>();
    private Map<Long, BlockData> orbCells = new HashMap<>();
    private Map<Long, BlockData> beamCells = new HashMap<>();
    private Map<Long, BlockData> blastCells = new HashMap<>();
    private BukkitTask task;
    private int tick;
    private boolean ended;

    WrathAbility(NetherKingPlugin plugin, ShardManager shard, Player caster) {
        this.plugin = plugin;
        this.shard = shard;
        this.caster = caster;
        this.casterId = caster.getUniqueId();
        this.world = caster.getWorld();
        this.chargeTicks = Math.max(100, plugin.getConfig().getInt("wrath.charge-seconds", 20) * 20);
        this.kingDistance = plugin.getConfig().getDouble("wrath.king-distance", 38.0);
        this.viewRadius = plugin.getConfig().getDouble("wrath.view-radius", 192.0);
    }

    float progress() {
        return Math.min(1f, tick / (float) chargeTicks);
    }

    int secondsLeft() {
        return Math.max(0, (chargeTicks - tick + 19) / 20);
    }

    // ------------------------------------------------------------------ setup

    void start() {
        Location loc = caster.getLocation();
        Vector d = loc.getDirection().setY(0);
        if (d.lengthSquared() < 1e-4) d = new Vector(0, 0, 1);
        d.normalize();
        forward = d;
        if (Math.abs(d.getX()) > Math.abs(d.getZ())) {
            fwdX = d.getX() > 0 ? 1 : -1;
            fwdZ = 0;
        } else {
            fwdX = 0;
            fwdZ = d.getZ() > 0 ? 1 : -1;
        }
        rightX = -fwdZ;
        rightZ = fwdX;
        lastEye = caster.getEyeLocation();
        ax = (int) Math.floor(loc.getX() - d.getX() * kingDistance);
        az = (int) Math.floor(loc.getZ() - d.getZ() * kingDistance);
        ay = groundAt(ax, az, loc.getBlockY());
        anchor = new Location(world, ax + 0.5, ay, az + 0.5);
        double maxH = world.getMaxHeight() - ay - 6;
        double cfg = plugin.getConfig().getDouble("wrath.king-scale", 0.8);
        scale = Math.max(0.35, Math.min(cfg, maxH / 104.0));
        model = new GodModel(scale);
        int[] oc = model.orbCell();
        orb = cell(oc[0], oc[1], oc[2]);
        blocks = new FakeBlocks(world);
        blocks.setViewers(viewers());
        world.playSound(anchor, Sound.ENTITY_GENERIC_EXPLODE, SoundCategory.HOSTILE, 6f, 0.4f);
        world.playSound(anchor, Sound.ENTITY_WARDEN_EMERGE, SoundCategory.HOSTILE, 6f, 0.5f);
        for (Player p : near(anchor, 90)) {
            p.showTitle(Title.title(Component.text("THE EARTH SPLITS", NamedTextColor.DARK_RED),
                    Component.text("Something ancient claws its way up...", NamedTextColor.RED),
                    Title.Times.times(Duration.ofMillis(300), Duration.ofMillis(2200), Duration.ofMillis(600))));
        }
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::run, 1L, 1L);
    }

    private int groundAt(int x, int z, int fallbackY) {
        if (world.getEnvironment() != World.Environment.NORMAL) return fallbackY;
        int y = world.getHighestBlockYAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES) + 1;
        if (Math.abs(y - fallbackY) > 14) return fallbackY;
        return y;
    }

    private BlockData bd(Material m) {
        return data.computeIfAbsent(m, Material::createBlockData);
    }

    /** World location (block centre) of a model cell. */
    private Location cell(int mx, int my, int mz) {
        int wx = ax + mx * rightX + mz * fwdX;
        int wz = az + mx * rightZ + mz * fwdZ;
        return new Location(world, wx + 0.5, ay + my + 0.5, wz + 0.5);
    }

    private Location modelPoint(double mx, double my, double mz) {
        double wx = ax + 0.5 + mx * rightX + mz * fwdX;
        double wz = az + 0.5 + mx * rightZ + mz * fwdZ;
        return new Location(world, wx, ay + my, wz);
    }

    private List<Player> viewers() {
        List<Player> out = new ArrayList<>();
        for (Player p : world.getPlayers()) {
            if (p.getUniqueId().equals(casterId)) {
                out.add(p);
                continue;
            }
            Location l = p.getLocation();
            boolean ok = l.distanceSquared(anchor) <= viewRadius * viewRadius;
            if (!ok && orb != null) ok = l.distanceSquared(orb) <= viewRadius * viewRadius;
            if (!ok && impact != null) ok = l.distanceSquared(impact) <= viewRadius * viewRadius;
            if (ok) out.add(p);
        }
        return out;
    }

    private List<Player> near(Location c, double radius) {
        List<Player> out = new ArrayList<>();
        for (Player p : world.getPlayers()) if (p.getLocation().distanceSquared(c) <= radius * radius) out.add(p);
        return out;
    }

    private static double clamp(double v) {
        return v < 0 ? 0 : (v > 1 ? 1 : v);
    }

    private static double smooth(double t) {
        t = clamp(t);
        return t * t * (3 - 2 * t);
    }

    // ------------------------------------------------------------------ block sets

    private Material boneFor(int wx, int wz) {
        int h = Math.floorMod(wx * 7 + wz * 13, 4);
        return h < 2 ? Material.RED_NETHER_BRICKS : h == 2 ? Material.NETHER_WART_BLOCK : Material.RED_TERRACOTTA;
    }

    private void updateGod(double u, double arm) {
        curU = u;
        curArm = arm;
        Map<Long, Byte> cells = model.build(u, arm);
        Map<Long, BlockData> out = new HashMap<>(cells.size() * 2);
        List<Long> keys = new ArrayList<>(cells.size());
        for (Map.Entry<Long, Byte> en : cells.entrySet()) {
            int mx = GodModel.kx(en.getKey());
            int my = GodModel.ky(en.getKey());
            int mz = GodModel.kz(en.getKey());
            int wx = ax + mx * rightX + mz * fwdX;
            int wz = az + mx * rightZ + mz * fwdZ;
            int wy = ay + my;
            BlockData b;
            switch (en.getValue()) {
                case GodModel.BONE -> b = bd(boneFor(wx, wz));
                case GodModel.JOINT -> b = bd(Material.BLACKSTONE);
                case GodModel.TOOTH -> b = bd(Material.BONE_BLOCK);
                case GodModel.EYE -> b = bd(Material.REDSTONE_BLOCK);
                case GodModel.DARK -> b = bd(Material.BLACK_CONCRETE);
                case GodModel.HORN -> b = bd(Material.POLISHED_BLACKSTONE);
                case GodModel.CORE -> b = bd(Material.MAGMA_BLOCK);
                case GodModel.LIGHT -> {
                    Light l = (Light) Material.LIGHT.createBlockData();
                    l.setLevel(15);
                    b = l;
                }
                default -> b = bd(Material.RED_NETHER_BRICKS);
            }
            long k = FakeBlocks.pos(wx, wy, wz);
            out.put(k, b);
            if (en.getValue() == GodModel.BONE || en.getValue() == GodModel.JOINT) keys.add(k);
        }
        godCells = out;
        godKeys = keys;
    }

    private void updateCrater(double t) {
        Map<Long, BlockData> out = new HashMap<>();
        double radius = 15 * scale * smooth(t);
        int r = (int) Math.ceil(radius);
        for (int dx = -r; dx <= r; dx++)
            for (int dz = -r; dz <= r; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz);
                if (d > radius || d < 1.0) continue;
                int wx = ax + dx, wz = az + dz;
                if (!world.isChunkLoaded(wx >> 4, wz >> 4)) continue;
                if (!world.getBlockAt(wx, ay - 1, wz).getType().isSolid()) continue;
                double ang = Math.atan2(dz, dx);
                boolean crack = Math.abs(Math.sin(ang * 5 + d * 0.35)) < 0.16 && d > 3;
                double v = Math.floorMod(wx * 31 + wz * 17, 100) / 100.0;
                Material m;
                if (d < 3 * scale + 1) m = Material.BLACKSTONE;
                else if (crack) m = Material.MAGMA_BLOCK;
                else m = v < 0.45 ? Material.COBBLED_DEEPSLATE : v < 0.75 ? Material.NETHERRACK : Material.BLACKSTONE;
                out.put(FakeBlocks.pos(wx, ay - 1, wz), bd(m));
                if (!crack && d > 3 * scale && v > 0.93 && curU < 0.95) out.put(FakeBlocks.pos(wx, ay, wz), bd(Material.COBBLED_DEEPSLATE));
            }
        craterCells = out;
    }

    private void updateOrb(double radius) {
        orbRadius = radius;
        Map<Long, BlockData> out = new HashMap<>();
        if (radius > 0.4) {
            int ox = orb.getBlockX(), oy = orb.getBlockY(), oz = orb.getBlockZ();
            int r = (int) Math.ceil(radius);
            BlockData glass = bd(Material.RED_STAINED_GLASS);
            Light light = (Light) Material.LIGHT.createBlockData();
            light.setLevel(15);
            for (int dx = -r; dx <= r; dx++)
                for (int dy = -r; dy <= r; dy++)
                    for (int dz = -r; dz <= r; dz++) {
                        double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
                        if (d > radius) continue;
                        double v = Math.floorMod((ox + dx) * 73 + (oy + dy) * 31 + (oz + dz) * 17 + tick / 6, 100) / 100.0;
                        BlockData b;
                        if (radius < 2.5) b = bd(Material.MAGMA_BLOCK);
                        else if (d < radius * 0.22) b = light;
                        else if (d > radius - 1.4) b = v < 0.18 ? bd(Material.REDSTONE_BLOCK) : glass;
                        else b = v < 0.10 ? bd(Material.MAGMA_BLOCK) : v < 0.16 ? bd(Material.SHROOMLIGHT) : glass;
                        out.put(FakeBlocks.pos(ox + dx, oy + dy, oz + dz), b);
                    }
        }
        orbCells = out;
    }

    private void updateBeam(double grow, double radius) {
        beamRadius = radius;
        Map<Long, BlockData> out = new HashMap<>();
        if (radius > 0.3 && grow > 0) {
            double len = beamLen * grow;
            BlockData outer = bd(Material.RED_STAINED_GLASS);
            BlockData mid = bd(Material.RED_CONCRETE);
            BlockData core = bd(Material.REDSTONE_BLOCK);
            double ox = orb.getX(), oy = orb.getY(), oz = orb.getZ();
            int r = (int) Math.ceil(radius);
            for (double t = 0; t <= len; t += 1.0) {
                double px = ox + beamDir.getX() * t, py = oy + beamDir.getY() * t, pz = oz + beamDir.getZ() * t;
                int bx = (int) Math.floor(px), by = (int) Math.floor(py), bz = (int) Math.floor(pz);
                for (int dx = -r; dx <= r; dx++)
                    for (int dy = -r; dy <= r; dy++)
                        for (int dz = -r; dz <= r; dz++) {
                            double cx = bx + dx + 0.5 - ox, cy = by + dy + 0.5 - oy, cz = bz + dz + 0.5 - oz;
                            double along = cx * beamDir.getX() + cy * beamDir.getY() + cz * beamDir.getZ();
                            double qx = cx - beamDir.getX() * along, qy = cy - beamDir.getY() * along, qz = cz - beamDir.getZ() * along;
                            double dist = Math.sqrt(qx * qx + qy * qy + qz * qz);
                            if (dist > radius || along < -0.5 || along > len + 0.5) continue;
                            out.put(FakeBlocks.pos(bx + dx, by + dy, bz + dz), dist > radius * 0.62 ? outer : dist > radius * 0.28 ? mid : core);
                        }
            }
        }
        beamCells = out;
    }

    private void updateBlast(double radius) {
        blastRadius = radius;
        Map<Long, BlockData> out = new HashMap<>();
        if (radius > 0.5 && impact != null) {
            int ix = impact.getBlockX(), iy = impact.getBlockY() + 2, iz = impact.getBlockZ();
            int r = (int) Math.ceil(radius);
            BlockData glass = bd(Material.RED_STAINED_GLASS);
            BlockData hot = bd(Material.REDSTONE_BLOCK);
            for (int dx = -r; dx <= r; dx++)
                for (int dy = -r; dy <= r; dy++)
                    for (int dz = -r; dz <= r; dz++) {
                        double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
                        if (d > radius || d < radius - 2.0) continue;
                        out.put(FakeBlocks.pos(ix + dx, iy + dy, iz + dz), ((dx + dy + dz) & 3) == 0 ? hot : glass);
                    }
        }
        blastCells = out;
    }

    private void push() {
        Map<Long, BlockData> all = new HashMap<>(craterCells.size() + godCells.size() + orbCells.size() + beamCells.size() + blastCells.size());
        all.putAll(craterCells);
        all.putAll(godCells);
        all.putAll(orbCells);
        all.putAll(beamCells);
        all.putAll(blastCells);
        blocks.apply(all);
    }

    // ------------------------------------------------------------------ main loop

    private void run() {
        try {
            if (ended) return;
            Player online = Bukkit.getPlayer(casterId);
            if (online != null && online.isOnline() && online.getWorld().equals(world)) lastEye = online.getEyeLocation();
            if (tick % 20 == 0) blocks.setViewers(viewers());
            if (tick < chargeTicks) charge();
            else if (tick == chargeTicks) fire();
            else afterFire(tick - chargeTicks);
            blocks.refresh(120);
            blocks.flush(2600);
            tick++;
        } catch (Throwable t) {
            plugin.getLogger().log(Level.SEVERE, "Wrath of the Fallen God failed", t);
            abort();
        }
    }

    private void charge() {
        double T = chargeTicks;
        double riseStart = 0.07 * T, riseEnd = 0.42 * T, raiseStart = 0.40 * T, raiseEnd = 0.57 * T;
        double u = smooth((tick - riseStart) / (riseEnd - riseStart));
        double arm = smooth((tick - raiseStart) / (raiseEnd - raiseStart));
        double p = clamp((tick - raiseEnd) / (T - raiseEnd));
        boolean moving = tick <= raiseEnd + 2;
        boolean dirty = false;
        if (tick >= riseStart && ((moving && tick % 2 == 0) || tick % 10 == 0)) {
            updateGod(u, arm);
            dirty = true;
        }
        if (tick % 4 == 0 && tick <= 0.2 * T) {
            updateCrater(tick / (0.1 * T));
            dirty = true;
        }
        if (tick > raiseEnd && tick % 4 == 0) {
            updateOrb((0.8 + 9.5 * scale * Math.pow(p, 1.5)) * (0.97 + 0.05 * Math.sin(tick * 0.6)));
            dirty = true;
        }
        if (dirty) push();
        phaseEffects(u, arm, p, riseStart, riseEnd, raiseStart, raiseEnd);
    }

    private void phaseEffects(double u, double arm, double p, double riseStart, double riseEnd, double raiseStart, double raiseEnd) {
        double T = chargeTicks;
        Particle.DustOptions dark = new Particle.DustOptions(Color.fromRGB(70, 0, 10), 2.6f);
        Particle.DustOptions red = new Particle.DustOptions(Color.fromRGB(255, 20, 25), 2.0f);
        double base = 2.5 + 11 * scale;
        // rumble and ground effects while the god climbs out
        if (tick < riseEnd + 20) {
            if (tick % 12 == 0) world.playSound(anchor, Sound.BLOCK_DEEPSLATE_BREAK, SoundCategory.HOSTILE, 6f, 0.5f);
            if (tick % 30 == 0) world.playSound(anchor, Sound.ENTITY_WARDEN_DIG, SoundCategory.HOSTILE, 6f, 0.5f);
            for (int i = 0; i < 14; i++) {
                double a = rnd.nextDouble() * Math.PI * 2;
                double r = (1.5 + rnd.nextDouble() * base) * (tick < riseStart ? 0.6 : 1);
                Location l = new Location(world, ax + 0.5 + Math.cos(a) * r, ay + 0.3, az + 0.5 + Math.sin(a) * r);
                world.spawnParticle(Particle.BLOCK, l, 4, 0.4, 0.2, 0.4, 0.1, bd(Material.NETHERRACK));
                if (i % 3 == 0) world.spawnParticle(Particle.LAVA, l, 1, 0.3, 0.1, 0.3, 0);
                if (i % 5 == 0) world.spawnParticle(Particle.LARGE_SMOKE, l, 1, 0.3, 0.5, 0.3, 0.02);
            }
        }
        if (tick == (int) riseStart) world.playSound(anchor, Sound.ENTITY_WARDEN_ROAR, SoundCategory.HOSTILE, 7f, 0.5f);
        if (tick == (int) riseEnd) {
            world.playSound(anchor, Sound.ENTITY_ENDER_DRAGON_GROWL, SoundCategory.HOSTILE, 8f, 0.4f);
            for (Player pl : near(anchor, 120)) pl.sendHurtAnimation(0f);
        }
        if (tick == (int) raiseStart) world.playSound(anchor, Sound.ENTITY_WITHER_SPAWN, SoundCategory.HOSTILE, 8f, 0.5f);
        if (tick == (int) raiseEnd) {
            world.playSound(anchor, Sound.BLOCK_END_PORTAL_SPAWN, SoundCategory.HOSTILE, 8f, 0.6f);
            for (Player pl : near(anchor, 120)) {
                pl.showTitle(Title.title(Component.text("THE FALLEN NETHER GOD", NamedTextColor.DARK_RED),
                        Component.text("Hands to the sky. The sky begins to burn.", NamedTextColor.RED),
                        Title.Times.times(Duration.ofMillis(300), Duration.ofMillis(2600), Duration.ofMillis(800))));
            }
        }
        // dark crimson energy clinging to the bones
        if (!godKeys.isEmpty()) {
            int n = (int) (10 + 28 * Math.min(1, u));
            for (int i = 0; i < n; i++) {
                long k = godKeys.get(rnd.nextInt(godKeys.size()));
                Location l = new Location(world, FakeBlocks.px(k) + 0.5, FakeBlocks.py(k) + 0.5, FakeBlocks.pz(k) + 0.5);
                world.spawnParticle(Particle.DUST, l, 1, 0.8, 0.8, 0.8, 0, dark);
                if (i % 6 == 0) world.spawnParticle(Particle.SOUL_FIRE_FLAME, l, 1, 0.5, 0.8, 0.5, 0.02);
                if (i % 9 == 0) world.spawnParticle(Particle.CRIMSON_SPORE, l, 2, 1.2, 1.2, 1.2, 0);
            }
        }
        // glowing eyes
        if (u > 0.55 && tick % 2 == 0) {
            for (int sx = -1; sx <= 1; sx += 2) {
                Location e = modelPoint(sx * 2.5 * scale, 52.6 * scale - (1 - u) * 70 * scale, 5.6 * scale);
                world.spawnParticle(Particle.DUST, e, 2, 0.2, 0.2, 0.2, 0, red);
            }
        }
        // hands feed energy into the orb
        if (arm > 0.9 && p > 0) {
            double radius = orbRadius;
            for (int sx = -1; sx <= 1; sx += 2) {
                Location hand = modelPoint(sx * 17 * scale, 74 * scale, 6 * scale);
                for (int i = 0; i <= 8; i++) {
                    double f = i / 8.0;
                    Location l = hand.clone().add(orb.clone().subtract(hand).toVector().multiply(f));
                    world.spawnParticle(Particle.DUST, l, 1, 0.2, 0.2, 0.2, 0, red);
                }
            }
            for (int i = 0; i < (int) (8 + 30 * p); i++) {
                Vector dir = new Vector(rnd.nextGaussian(), rnd.nextGaussian(), rnd.nextGaussian()).normalize();
                world.spawnParticle(Particle.DUST, orb.clone().add(dir.multiply(radius + 1 + rnd.nextDouble() * 14)), 1, 0, 0, 0, 0, red);
            }
            if (rnd.nextDouble() < p) {
                Vector dir = new Vector(rnd.nextGaussian(), rnd.nextGaussian(), rnd.nextGaussian()).normalize().multiply(radius);
                world.spawnParticle(Particle.ELECTRIC_SPARK, orb.clone().add(dir), 4, 0.3, 0.3, 0.3, 0.1);
            }
            world.spawnParticle(Particle.FLAME, orb, 6, radius * 0.4, radius * 0.4, radius * 0.4, 0.02);
        }
        if (arm > 0.9 && tick % 20 == 0) {
            world.playSound(orb, Sound.BLOCK_BEACON_AMBIENT, SoundCategory.HOSTILE, 5f, (float) (0.5 + p));
            world.playSound(anchor, Sound.AMBIENT_BASALT_DELTAS_LOOP, SoundCategory.AMBIENT, 5f, 0.5f);
        }
        if (tick > riseStart && tick % 40 == 0) world.playSound(anchor, Sound.ENTITY_WARDEN_HEARTBEAT, SoundCategory.HOSTILE, 6f, 0.5f);
        if (tick > raiseEnd && tick % 60 == 0) world.playSound(anchor, Sound.ENTITY_ENDER_DRAGON_GROWL, SoundCategory.HOSTILE, 5f, 0.5f);
        if (tick == chargeTicks - 60) world.playSound(orb, Sound.ENTITY_WARDEN_SONIC_CHARGE, SoundCategory.HOSTILE, 8f, 0.6f);
        // shaking and vignette for everyone nearby
        double shakeRadius = plugin.getConfig().getDouble("wrath.shake-radius", 80);
        boolean shake = plugin.getConfig().getBoolean("wrath.shake", true);
        double inten = tick < riseEnd ? 0.25 + 0.5 * u : 0.5 + 0.5 * p;
        int shakeEvery = (int) Math.max(2, Math.round(14 * (1 - inten)));
        for (Player pl : near(anchor, shakeRadius)) {
            if (shake && tick > 10 && tick % shakeEvery == 0) pl.sendHurtAnimation((float) (rnd.nextDouble() * 360));
            if (tick % 20 == 0) {
                vignette(pl, 0.1 + 0.8 * inten);
                pl.sendActionBar(Component.text("The Nether God rises... " + secondsLeft() + "s", NamedTextColor.DARK_RED));
            }
        }
    }

    private void vignette(Player p, double intensity) {
        WorldBorder b = Bukkit.createWorldBorder();
        Location l = p.getLocation();
        b.setCenter(l.getX(), l.getZ());
        b.setSize(2000);
        b.setWarningDistance((int) Math.min(25_000_000, 1000 / Math.max(0.02, 1.0 - intensity * 0.95)));
        b.setSize(1999.9, 100000);
        p.setWorldBorder(b);
        vignetted.add(p.getUniqueId());
    }

    // ------------------------------------------------------------------ the beam

    private void fire() {
        Location eye = lastEye;
        Vector dir = eye.getDirection();
        double range = plugin.getConfig().getDouble("wrath.beam-range", 160);
        RayTraceResult rr = world.rayTraceBlocks(eye, dir, range, FluidCollisionMode.NEVER, true);
        if (rr != null) {
            impact = rr.getHitPosition().toLocation(world);
        } else {
            Location far = eye.clone().add(dir.clone().multiply(range));
            RayTraceResult down = world.rayTraceBlocks(far, new Vector(0, -1, 0), 256, FluidCollisionMode.NEVER, true);
            impact = down != null ? down.getHitPosition().toLocation(world) : far.clone();
        }
        Vector to = impact.toVector().subtract(orb.toVector());
        if (to.length() < 10) {
            impact = orb.clone().add(forward.clone().multiply(14)).subtract(0, 10, 0);
            to = impact.toVector().subtract(orb.toVector());
        }
        beamLen = to.length();
        beamDir = to.clone().normalize();
        blocks.setViewers(viewers());
        world.playSound(orb, Sound.ENTITY_WARDEN_SONIC_BOOM, SoundCategory.HOSTILE, 10f, 0.5f);
        world.playSound(orb, Sound.ENTITY_ENDER_DRAGON_GROWL, SoundCategory.HOSTILE, 10f, 0.4f);
        world.playSound(orb, Sound.ITEM_TRIDENT_THUNDER, SoundCategory.HOSTILE, 10f, 0.5f);
        for (Player pl : near(anchor, 120)) vignette(pl, 0.95);
    }

    private void afterFire(int rel) {
        double th = plugin.getConfig().getDouble("wrath.beam-thickness", 7.0) / 2.0;
        Particle.DustOptions dust = new Particle.DustOptions(Color.fromRGB(255, 10, 25), 3f);
        // orb collapses into the beam
        if (rel <= 8) {
            updateOrb(Math.max(0, orbRadius * (1 - rel / 8.0)));
        }
        // beam shoots out from the orb, then pulses
        if (rel <= 10) {
            updateBeam(rel / 10.0, th * Math.min(1, 0.4 + rel / 6.0));
            push();
        } else if (rel < 100 && rel % 2 == 0) {
            updateBeam(1.0, th * (0.92 + 0.12 * Math.sin(rel * 0.7)));
            push();
        } else if (rel >= 100 && rel < 114) {
            updateBeam(1.0, th * Math.max(0, 1 - (rel - 100) / 12.0));
            push();
        }
        if (rel < 100) {
            for (double d = 0; d < beamLen; d += 4) {
                Location l = orb.clone().add(beamDir.clone().multiply(d));
                world.spawnParticle(Particle.DUST, l, 2, th * 0.7, th * 0.7, th * 0.7, 0, dust);
            }
            world.spawnParticle(Particle.FLAME, impact, 20, 3, 0.5, 3, 0.1);
        }
        if (rel == 8) impactBlast();
        if (rel >= 9 && rel < 70) {
            double radius = (rel - 8) * 1.2;
            Particle.DustOptions ring = new Particle.DustOptions(Color.fromRGB(180, 0, 15), 2.5f);
            for (int i = 0; i < 90; i++) {
                double a = i * 2 * Math.PI / 90;
                world.spawnParticle(Particle.DUST, impact.clone().add(Math.cos(a) * radius, 0.6, Math.sin(a) * radius), 1, 0, 0, 0, 0, ring);
            }
            if (rel % 4 == 0) world.spawnParticle(Particle.EXPLOSION_EMITTER, impact.clone().add(rnd.nextGaussian() * 6, 1, rnd.nextGaussian() * 6), 1);
            world.spawnParticle(Particle.LAVA, impact, 6, 5, 1, 5, 0);
        }
        // blast bubble: grows, then collapses
        if (rel >= 8 && rel <= 44 && rel % 2 == 0) {
            double t = (rel - 8) / 36.0;
            updateBlast(t < 0.5 ? 17 * smooth(t / 0.5) : 17 * (1 - smooth((t - 0.5) / 0.5)));
            push();
        }
        // the god sinks back into the earth with his hands still raised
        if (rel >= 100 && rel < 160 && rel % 2 == 0) {
            if (rel == 100) world.playSound(anchor, Sound.ENTITY_WARDEN_DIG, SoundCategory.HOSTILE, 8f, 0.5f);
            double u = 1 - smooth((rel - 100) / 56.0);
            updateGod(u, 1.0);
            if (u < 0.02) godCells = new HashMap<>();
            if (rel % 6 == 0) world.spawnParticle(Particle.BLOCK, anchor.clone().add(0, 0.4, 0), 40, 6, 0.3, 6, 0.1, bd(Material.NETHERRACK));
            push();
        }
        if (rel == 160) {
            craterCells = new HashMap<>();
            push();
        }
        if (rel >= 168) end();
    }

    private void impactBlast() {
        world.spawnParticle(Particle.EXPLOSION_EMITTER, impact, 12, 5, 1, 5, 0);
        world.spawnParticle(Particle.LARGE_SMOKE, impact, 150, 8, 3, 8, 0.1);
        world.spawnParticle(Particle.FLAME, impact, 300, 10, 3, 10, 0.2);
        world.spawnParticle(Particle.SOUL_FIRE_FLAME, impact, 120, 8, 2, 8, 0.15);
        world.playSound(impact, Sound.ENTITY_GENERIC_EXPLODE, SoundCategory.HOSTILE, 10f, 0.5f);
        world.playSound(impact, Sound.ENTITY_WITHER_BREAK_BLOCK, SoundCategory.HOSTILE, 10f, 0.5f);
        world.playSound(impact, Sound.ENTITY_ENDER_DRAGON_DEATH, SoundCategory.HOSTILE, 6f, 0.5f);
        applyEffects();
        if (plugin.getConfig().getBoolean("corruption.enabled", true)) {
            new Corruption(plugin, world, impact.getBlockX(), impact.getBlockZ(), casterId).start();
        }
    }

    private boolean nearBeam(Location l) {
        double hit = plugin.getConfig().getDouble("wrath.beam-hit-radius", 6.0);
        Vector a = orb.toVector();
        Vector ab = impact.toVector().subtract(a);
        double len2 = ab.lengthSquared();
        double t = len2 == 0 ? 0 : Math.max(0, Math.min(1, l.toVector().subtract(a).dot(ab) / len2));
        return a.clone().add(ab.multiply(t)).distanceSquared(l.toVector()) <= hit * hit;
    }

    private void applyEffects() {
        double radius = plugin.getConfig().getDouble("wrath.effect-radius", 50);
        double damage = plugin.getConfig().getDouble("wrath.damage", 20.0);
        int fire = plugin.getConfig().getInt("wrath.fire-seconds", 6);
        double pct = plugin.getConfig().getDouble("wrath.armor-durability-percent", 40);
        boolean allowBreak = plugin.getConfig().getBoolean("wrath.allow-armor-break", false);
        ConfigurationSection eff = plugin.getConfig().getConfigurationSection("wrath.effects");
        Player online = Bukkit.getPlayer(casterId);
        for (Player v : world.getPlayers()) {
            if (v.getUniqueId().equals(casterId) || struck.contains(v.getUniqueId())) continue;
            if (v.isDead() || v.getGameMode() == org.bukkit.GameMode.SPECTATOR) continue;
            double dx = v.getLocation().getX() - impact.getX();
            double dz = v.getLocation().getZ() - impact.getZ();
            if (dx * dx + dz * dz > radius * radius && !nearBeam(v.getLocation())) continue;
            struck.add(v.getUniqueId());
            double before = v.getHealth() + v.getAbsorptionAmount();
            if (online != null) v.damage(damage, online);
            else v.damage(damage);
            double after = v.getHealth() + v.getAbsorptionAmount();
            if (!v.isDead() && after >= before) continue;
            if (v.isDead()) continue;
            if (eff != null) {
                for (String name : eff.getKeys(false)) {
                    PotionEffectType type = Registry.EFFECT.get(NamespacedKey.minecraft(name.toLowerCase()));
                    if (type == null) continue;
                    v.addPotionEffect(new PotionEffect(type, eff.getInt(name + ".seconds", 5) * 20, eff.getInt(name + ".amplifier", 0)));
                }
            }
            if (fire > 0) v.setFireTicks(fire * 20);
            damageArmor(v, pct, allowBreak);
        }
    }

    private void damageArmor(Player v, double pct, boolean allowBreak) {
        PlayerInventory inv = v.getInventory();
        ItemStack[] armor = inv.getArmorContents();
        for (int i = 0; i < armor.length; i++) {
            ItemStack it = armor[i];
            if (it == null || it.getType().getMaxDurability() <= 0) continue;
            ItemMeta meta = it.getItemMeta();
            if (!(meta instanceof Damageable d) || meta.isUnbreakable()) continue;
            int max = it.getType().getMaxDurability();
            int nd = d.getDamage() + (int) (max * pct / 100.0);
            if (nd >= max) {
                if (allowBreak) {
                    armor[i] = null;
                    v.playSound(v.getLocation(), Sound.ENTITY_ITEM_BREAK, 1f, 1f);
                    continue;
                }
                nd = max - 1;
            }
            d.setDamage(nd);
            it.setItemMeta(meta);
        }
        inv.setArmorContents(armor);
    }

    private void end() {
        if (ended) return;
        ended = true;
        if (task != null) task.cancel();
        cleanup();
        shard.finished(casterId);
    }

    void abort() {
        if (ended) return;
        ended = true;
        if (task != null) task.cancel();
        cleanup();
        shard.finished(casterId);
    }

    private void cleanup() {
        if (blocks != null) blocks.clear();
        for (UUID id : vignetted) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) p.setWorldBorder(null);
        }
        vignetted.clear();
    }
}
