package dev.netherking.build;

import org.bukkit.Axis;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Directional;
import org.bukkit.block.data.Orientable;
import org.bukkit.block.data.type.Bed;
import org.bukkit.block.data.type.Door;
import org.bukkit.block.data.type.Lantern;
import org.bukkit.block.data.type.Slab;
import org.bukkit.block.data.type.Stairs;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

public final class Editor {

    @FunctionalInterface
    public interface Pick {
        Material at(int x, int y, int z);
    }

    static final class Buf {
        long[] a = new long[32];
        int n;

        void add(long v) {
            if (n == a.length) a = Arrays.copyOf(a, n << 1);
            a[n++] = v;
        }
    }

    public final World world;
    public final Random rnd;
    public final int minY;
    public final int maxY;
    final Map<Long, Buf> ops = new HashMap<>();
    final Map<Long, List<Runnable>> post = new HashMap<>();
    final List<BlockData> palette = new ArrayList<>();
    private final Map<BlockData, Integer> index = new HashMap<>();
    private final EnumMap<Material, BlockData> cache = new EnumMap<>(Material.class);
    private int ox;
    private int oz;
    private long count;

    public Editor(World world, long seed) {
        this.world = world;
        this.rnd = new Random(seed);
        this.minY = world.getMinHeight();
        this.maxY = world.getMaxHeight();
    }

    public void origin(int x, int z) {
        ox = x;
        oz = z;
    }

    public long count() {
        return count;
    }

    static long key(int cx, int cz) {
        return ((long) cz << 32) | (cx & 0xFFFFFFFFL);
    }

    public static Pick m(Material mat) {
        return (x, y, z) -> mat;
    }

    public static Pick mix(Random r, Material a, Material b, double chanceB) {
        return (x, y, z) -> r.nextDouble() < chanceB ? b : a;
    }

    public BlockData data(Material m) {
        return cache.computeIfAbsent(m, Material::createBlockData);
    }

    public void set(int x, int y, int z, BlockData d) {
        x += ox;
        z += oz;
        int yy = y - minY;
        if (yy < 0 || yy >= 512 || y >= maxY) return;
        Integer pi = index.get(d);
        if (pi == null) {
            pi = palette.size();
            palette.add(d);
            index.put(d, pi);
        }
        long packed = ((long) pi << 17) | ((long) yy << 8) | ((long) (x & 15) << 4) | (long) (z & 15);
        ops.computeIfAbsent(key(x >> 4, z >> 4), k -> new Buf()).add(packed);
        count++;
    }

    public void set(int x, int y, int z, Material m) {
        set(x, y, z, data(m));
    }

    public void box(int x1, int y1, int z1, int x2, int y2, int z2, Material m) {
        BlockData d = data(m);
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++)
            for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++)
                for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++)
                    set(x, y, z, d);
    }

    public void boxP(int x1, int y1, int z1, int x2, int y2, int z2, Pick p) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++)
            for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++)
                for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++)
                    set(x, y, z, data(p.at(x, y, z)));
    }

    public void walls(int x1, int y1, int z1, int x2, int y2, int z2, Pick p) {
        int ax = Math.min(x1, x2), bx = Math.max(x1, x2), az = Math.min(z1, z2), bz = Math.max(z1, z2);
        for (int x = ax; x <= bx; x++)
            for (int z = az; z <= bz; z++) {
                if (x != ax && x != bx && z != az && z != bz) continue;
                for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++)
                    set(x, y, z, data(p.at(x, y, z)));
            }
    }

    public void cyl(int cx, int cz, int r, int y1, int y2, Pick p) {
        int rr = r * r + r;
        for (int dx = -r; dx <= r; dx++)
            for (int dz = -r; dz <= r; dz++) {
                if (dx * dx + dz * dz > rr) continue;
                for (int y = y1; y <= y2; y++)
                    set(cx + dx, y, cz + dz, data(p.at(cx + dx, y, cz + dz)));
            }
    }

    public void cyl(int cx, int cz, int r, int y1, int y2, Material m) {
        cyl(cx, cz, r, y1, y2, m(m));
    }

    public void ring(int cx, int cz, int r, int y1, int y2, Pick p) {
        int rr = r * r + r;
        int ri = r - 1;
        int rri = ri * ri + ri;
        for (int dx = -r; dx <= r; dx++)
            for (int dz = -r; dz <= r; dz++) {
                int d2 = dx * dx + dz * dz;
                if (d2 > rr || d2 <= rri) continue;
                for (int y = y1; y <= y2; y++)
                    set(cx + dx, y, cz + dz, data(p.at(cx + dx, y, cz + dz)));
            }
    }

    public void cone(int cx, int cz, int r, int y, int h, Pick p) {
        for (int i = 0; i < h; i++) {
            double rad = r * (h - i) / (double) h;
            int ri = (int) Math.ceil(rad);
            for (int dx = -ri; dx <= ri; dx++)
                for (int dz = -ri; dz <= ri; dz++)
                    if (dx * dx + dz * dz <= rad * rad + 0.5)
                        set(cx + dx, y + i, cz + dz, data(p.at(cx + dx, y + i, cz + dz)));
        }
    }

    public void line(int x1, int y1, int z1, int x2, int y2, int z2, Material m) {
        BlockData d = data(m);
        int n = Math.max(Math.abs(x2 - x1), Math.max(Math.abs(y2 - y1), Math.abs(z2 - z1)));
        for (int i = 0; i <= n; i++) {
            double t = n == 0 ? 0 : i / (double) n;
            set((int) Math.round(x1 + (x2 - x1) * t), (int) Math.round(y1 + (y2 - y1) * t),
                    (int) Math.round(z1 + (z2 - z1) * t), d);
        }
    }

    public BlockData stair(Material m, BlockFace ascend, boolean top) {
        Stairs s = (Stairs) m.createBlockData();
        s.setFacing(ascend);
        if (top) s.setHalf(Bisected.Half.TOP);
        return s;
    }

    public BlockData slab(Material m, boolean top) {
        Slab s = (Slab) m.createBlockData();
        s.setType(top ? Slab.Type.TOP : Slab.Type.BOTTOM);
        return s;
    }

    public BlockData dir(Material m, BlockFace f) {
        Directional d = (Directional) m.createBlockData();
        d.setFacing(f);
        return d;
    }

    public BlockData axis(Material m, Axis a) {
        Orientable o = (Orientable) m.createBlockData();
        o.setAxis(a);
        return o;
    }

    public BlockData lantern(Material m, boolean hanging) {
        Lantern l = (Lantern) m.createBlockData();
        l.setHanging(hanging);
        return l;
    }

    public void door(Material m, int x, int y, int z, BlockFace facing) {
        for (int i = 0; i < 2; i++) {
            Door d = (Door) m.createBlockData();
            d.setFacing(facing);
            d.setHalf(i == 0 ? Bisected.Half.BOTTOM : Bisected.Half.TOP);
            set(x, y + i, z, d);
        }
    }

    public void bed(Material m, int headX, int y, int headZ, BlockFace facing) {
        Bed head = (Bed) m.createBlockData();
        head.setFacing(facing);
        head.setPart(Bed.Part.HEAD);
        Bed foot = (Bed) m.createBlockData();
        foot.setFacing(facing);
        foot.setPart(Bed.Part.FOOT);
        set(headX, y, headZ, head);
        set(headX - facing.getModX(), y, headZ - facing.getModZ(), foot);
    }

    public void gable(int x1, int z1, int x2, int z2, int y, Material stair, Material fill) {
        boolean alongX = (x2 - x1) >= (z2 - z1);
        int a1 = alongX ? z1 : x1;
        int a2 = alongX ? z2 : x2;
        int b1 = alongX ? x1 : z1;
        int b2 = alongX ? x2 : z2;
        BlockData lo = stair(stair, alongX ? BlockFace.SOUTH : BlockFace.EAST, false);
        BlockData hi = stair(stair, alongX ? BlockFace.NORTH : BlockFace.WEST, false);
        BlockData f = data(fill);
        int half = (a2 - a1) / 2;
        for (int i = 0; i <= half; i++) {
            int l = a1 + i;
            int h = a2 - i;
            if (l > h) break;
            for (int b = b1; b <= b2; b++) {
                if (h - l <= 1) {
                    put(alongX, b, l, y + i, f);
                    if (h != l) put(alongX, b, h, y + i, f);
                } else {
                    put(alongX, b, l, y + i, lo);
                    put(alongX, b, h, y + i, hi);
                    if (b == b1 || b == b2)
                        for (int c = l + 1; c < h; c++) put(alongX, b, c, y + i, f);
                }
            }
        }
    }

    private void put(boolean alongX, int b, int c, int y, BlockData d) {
        if (alongX) set(b, y, c, d);
        else set(c, y, b, d);
    }

    public void after(int x, int z, Runnable r) {
        post.computeIfAbsent(key((x + ox) >> 4, (z + oz) >> 4), k -> new ArrayList<>()).add(r);
    }
}
