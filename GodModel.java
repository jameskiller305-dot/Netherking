package dev.netherking.fx;

import java.util.HashMap;
import java.util.Map;

/**
 * Voxel model of the Fallen Nether God: an enormous crimson skeleton.
 * Pure Java (no Bukkit) so it can be unit tested and previewed. The plugin renders the voxels as
 * real/fake BLOCKS, which every client (Java and Bedrock) draws identically.
 *
 * Model space: x = right, y = up, z = forward (the way the god faces). Units are blocks at scale 1.
 */
public final class GodModel {

    public static final byte BONE = 1, JOINT = 2, TOOTH = 3, EYE = 4, DARK = 5, HORN = 6, CORE = 7, LIGHT = 8;

    /** y (model units) of the highest buried point at u=0; everything is below ground then. */
    public static final double H0 = 70;

    private final double s;
    private final Map<Long, Byte> base = new HashMap<>();

    public GodModel(double scale) {
        this.s = scale;
        buildStatic();
    }

    // ---- key packing: 11 bits each, offset 1024 ----
    public static long key(int x, int y, int z) {
        return ((long) (x + 1024) << 22) | ((long) (y + 1024) << 11) | (long) (z + 1024);
    }

    public static int kx(long k) {
        return (int) ((k >> 22) & 2047) - 1024;
    }

    public static int ky(long k) {
        return (int) ((k >> 11) & 2047) - 1024;
    }

    public static int kz(long k) {
        return (int) (k & 2047) - 1024;
    }

    // ---- primitives (all arguments in unscaled model units) ----
    private void put(Map<Long, Byte> m, int x, int y, int z, byte k) {
        if (k == 0) m.remove(key(x, y, z));
        else m.put(key(x, y, z), k);
    }

    private void ellipsoid(Map<Long, Byte> m, double cx, double cy, double cz, double rx, double ry, double rz, byte k) {
        cx *= s; cy *= s; cz *= s;
        rx = Math.max(rx * s, 0.75); ry = Math.max(ry * s, 0.75); rz = Math.max(rz * s, 0.75);
        for (int x = (int) Math.floor(cx - rx); x <= Math.ceil(cx + rx); x++)
            for (int y = (int) Math.floor(cy - ry); y <= Math.ceil(cy + ry); y++)
                for (int z = (int) Math.floor(cz - rz); z <= Math.ceil(cz + rz); z++) {
                    double a = (x + 0.5 - cx) / rx, b = (y + 0.5 - cy) / ry, c = (z + 0.5 - cz) / rz;
                    if (a * a + b * b + c * c <= 1.0) put(m, x, y, z, k);
                }
    }

    private void sphereAt(Map<Long, Byte> m, double cx, double cy, double cz, double r, byte k) {
        ellipsoid(m, cx, cy, cz, r, r, r, k);
    }

    private void capsule(Map<Long, Byte> m, double ax, double ay, double az, double bx, double by, double bz, double r, byte k) {
        double len = Math.sqrt((bx - ax) * (bx - ax) + (by - ay) * (by - ay) + (bz - az) * (bz - az));
        int n = Math.max(1, (int) Math.ceil(len * s / 0.5));
        double rr = Math.max(r * s, 0.55);
        for (int i = 0; i <= n; i++) {
            double t = i / (double) n;
            double px = (ax + (bx - ax) * t) * s, py = (ay + (by - ay) * t) * s, pz = (az + (bz - az) * t) * s;
            for (int x = (int) Math.floor(px - rr); x <= Math.ceil(px + rr); x++)
                for (int y = (int) Math.floor(py - rr); y <= Math.ceil(py + rr); y++)
                    for (int z = (int) Math.floor(pz - rr); z <= Math.ceil(pz + rr); z++) {
                        double dx = x + 0.5 - px, dy = y + 0.5 - py, dz = z + 0.5 - pz;
                        if (dx * dx + dy * dy + dz * dz <= rr * rr) put(m, x, y, z, k);
                    }
        }
    }

    private void spike(Map<Long, Byte> m, double ax, double ay, double az, double bx, double by, double bz, double r0, byte k) {
        double len = Math.sqrt((bx - ax) * (bx - ax) + (by - ay) * (by - ay) + (bz - az) * (bz - az));
        int n = Math.max(2, (int) Math.ceil(len * s / 0.5));
        for (int i = 0; i <= n; i++) {
            double t = i / (double) n;
            double r = Math.max(0.45, r0 * (1 - t));
            ellipsoid(m, ax + (bx - ax) * t, ay + (by - ay) * t, az + (bz - az) * t, r, r, r, k);
        }
    }

    private void box(Map<Long, Byte> m, double x1, double y1, double z1, double x2, double y2, double z2, byte k) {
        x1 *= s; y1 *= s; z1 *= s; x2 *= s; y2 *= s; z2 *= s;
        if (x2 - x1 < 1) { double c = (x1 + x2) / 2; x1 = c - 0.5; x2 = c + 0.5; }
        if (y2 - y1 < 1) { double c = (y1 + y2) / 2; y1 = c - 0.5; y2 = c + 0.5; }
        if (z2 - z1 < 1) { double c = (z1 + z2) / 2; z1 = c - 0.5; z2 = c + 0.5; }
        for (int x = (int) Math.floor(x1); x <= Math.ceil(x2); x++)
            for (int y = (int) Math.floor(y1); y <= Math.ceil(y2); y++)
                for (int z = (int) Math.floor(z1); z <= Math.ceil(z2); z++)
                    if (x + 0.5 >= x1 && x + 0.5 <= x2 && y + 0.5 >= y1 && y + 0.5 <= y2 && z + 0.5 >= z1 && z + 0.5 <= z2)
                        put(m, x, y, z, k);
    }

    // ---- static skeleton ----
    private void buildStatic() {
        Map<Long, Byte> m = base;
        for (int sx = -1; sx <= 1; sx += 2) {
            double c = sx * 4.5;
            // feet and toes
            box(m, c - 2.2, 0, -1.5, c + 2.2, 2, 3, BONE);
            for (int t = -1; t <= 1; t++) spike(m, c + t * 1.4, 1, 3, c + t * 1.7, 0.6, 7.5, 0.9, BONE);
            // shin bones
            capsule(m, c, 2, 0.5, c, 11, 0.5, 1.4, BONE);
            capsule(m, c + sx * 1.8, 3, 0.5, c + sx * 1.8, 10.5, 0.3, 0.7, BONE);
            // knee
            ellipsoid(m, c, 12, 1.2, 2.4, 2.0, 2.4, JOINT);
            // thigh
            capsule(m, c, 13, 0.8, sx * 3.2, 22, 0, 1.7, BONE);
            // hip joint
            ellipsoid(m, sx * 3.5, 23, 0, 2.5, 2.3, 2.5, JOINT);
            // pelvis wings
            ellipsoid(m, sx * 5.8, 26.5, -0.5, 3.8, 3.2, 2.6, BONE);
            // clavicle, scapula, shoulder
            capsule(m, 0, 42.2, 3.5, sx * 9.5, 43, 0.6, 0.95, BONE);
            ellipsoid(m, sx * 8, 39, -4, 3.8, 4.6, 0.8, BONE);
            ellipsoid(m, sx * 10.5, 42.5, 0, 2.6, 2.6, 2.6, JOINT);
            // shoulder spikes
            spike(m, sx * 11, 44, 0, sx * 15, 51, -1, 1.6, HORN);
            spike(m, sx * 11, 43, -1.5, sx * 16, 47, -5, 1.3, HORN);
        }
        // pelvis centre
        box(m, -2, 22, -3.4, 2, 27, -1, BONE);
        capsule(m, -2.5, 23, 2.6, 2.5, 23, 2.6, 0.9, BONE);
        // spine with spikes
        capsule(m, 0, 27, -2.2, 0, 43, -2.5, 1.3, BONE);
        for (int y = 28; y <= 42; y += 2) spike(m, 0, y, -3, 0, y + 0.8, -5.5, 0.9, BONE);
        // ribcage: tilted rings with gaps
        double[] rx = {6.0, 7.0, 7.6, 7.6, 7.0, 6.0, 4.6};
        double[] rz = {4.6, 5.4, 5.9, 5.9, 5.4, 4.6, 3.6};
        for (int i = 0; i < 7; i++) {
            double y0 = 29 + i * 2.0;
            for (int a = 0; a < 360; a += 3) {
                double rad = Math.toRadians(a);
                double px = Math.sin(rad) * rx[i];
                double pz = 0.8 + Math.cos(rad) * rz[i];
                if (pz < -1.2 && Math.abs(px) < 2.2) continue;
                double zfrac = (pz + rz[i] - 0.8) / (2 * rz[i]);
                double py = y0 - 2.4 * Math.max(0, zfrac - 0.5);
                put(base, (int) Math.floor(px * s), (int) Math.floor(py * s), (int) Math.floor(pz * s), BONE);
            }
        }
        // sternum and glowing core in the chest
        capsule(m, 0, 41, 4.0, 0, 29, 6.3, 1.0, BONE);
        ellipsoid(m, 0, 34.5, 1.2, 2.4, 2.8, 2.2, CORE);
        // neck
        capsule(m, 0, 43, -0.5, 0, 46.5, 0.4, 1.4, BONE);
        // skull
        ellipsoid(m, 0, 52.8, 0.6, 5.3, 5.3, 5.9, BONE);
        ellipsoid(m, 0, 54, -2.5, 4.9, 4.6, 4.6, BONE);
        // cheekbones, brow ridge
        for (int sx = -1; sx <= 1; sx += 2) {
            ellipsoid(m, sx * 4.0, 49.8, 3.8, 1.5, 1.2, 1.6, BONE);
            capsule(m, sx * 1.0, 55.6, 5.5, sx * 4.6, 54.8, 4.4, 0.9, BONE);
        }
        // eye sockets (carved) with glowing eyes deep inside
        for (int sx = -1; sx <= 1; sx += 2) {
            ellipsoid(m, sx * 2.5, 52.6, 5.2, 1.9, 1.8, 2.0, DARK);
            ellipsoid(m, sx * 2.5, 52.6, 4.4, 1.15, 1.15, 1.1, EYE);
            put(m, (int) Math.floor(sx * 2.5 * s), (int) Math.floor(52.6 * s), (int) Math.floor(7.4 * s), LIGHT);
        }
        // nose cavity
        ellipsoid(m, 0, 50.4, 5.7, 0.9, 1.3, 1.3, DARK);
        // upper jaw + teeth
        box(m, -3.2, 48, 1.5, 3.2, 49.8, 5.8, BONE);
        for (double x = -3; x <= 3; x += 1.0) spike(m, x, 48.2, 5.2, x, 46.2, 5.4, 0.7, TOOTH);
        // lower jaw hanging open
        for (int sx = -1; sx <= 1; sx += 2) {
            capsule(m, sx * 4.2, 49, 0.3, sx * 3.4, 45.2, 4.3, 0.9, BONE);
            capsule(m, sx * 3.4, 45.2, 4.3, 0, 44.6, 5.6, 0.9, BONE);
        }
        for (double x = -2.5; x <= 2.5; x += 1.0) spike(m, x, 45.4, 5.2, x, 47.4, 5.3, 0.7, TOOTH);
        // crown of spikes and horns
        for (int k = -2; k <= 2; k++)
            spike(m, k * 2.2, 57.4 - Math.abs(k) * 0.5, 0.6, k * 3.0, 63 - Math.abs(k) * 1.4, 0.4 - Math.abs(k) * 0.4, 1.3, HORN);
        for (int sx = -1; sx <= 1; sx += 2) {
            spike(m, sx * 4.8, 55.5, 0, sx * 9.5, 59.5, -1, 1.7, HORN);
            spike(m, sx * 9.5, 59.5, -1, sx * 11.5, 68, -2, 1.3, HORN);
        }
    }

    // ---- arms (posed per frame) ----
    private static double[] norm(double x, double y, double z) {
        double l = Math.sqrt(x * x + y * y + z * z);
        if (l < 1e-9) return new double[]{0, 1, 0};
        return new double[]{x / l, y / l, z / l};
    }

    private static double[] lerp(double[] a, double[] b, double t) {
        return norm(a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t);
    }

    private void arm(Map<Long, Byte> m, int sx, double groundY, double t) {
        final double l1 = 12.5, l2 = 12.5;
        double[] S = {sx * 10.5, 42.5, 0};
        // planted pose: two-bone IK so the hand presses on the ground beside the body
        double[] T = {sx * 17.5, groundY + 1.2, 8.5};
        double dx = T[0] - S[0], dy = T[1] - S[1], dz = T[2] - S[2];
        double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
        double dmax = (l1 + l2) * 0.985;
        double[] dir = norm(dx, dy, dz);
        if (d > dmax) d = dmax;
        d = Math.max(d, 3.0);
        double a = (l1 * l1 - l2 * l2 + d * d) / (2 * d);
        double h = Math.sqrt(Math.max(0, l1 * l1 - a * a));
        double[] pole = {sx * 1.0, 0.35, -0.9};
        double pd = pole[0] * dir[0] + pole[1] * dir[1] + pole[2] * dir[2];
        double[] po = norm(pole[0] - dir[0] * pd, pole[1] - dir[1] * pd, pole[2] - dir[2] * pd);
        double[] E = {S[0] + dir[0] * a + po[0] * h, S[1] + dir[1] * a + po[1] * h, S[2] + dir[2] * a + po[2] * h};
        double[] W = {S[0] + dir[0] * d, S[1] + dir[1] * d, S[2] + dir[2] * d};
        double[] uIk = norm(E[0] - S[0], E[1] - S[1], E[2] - S[2]);
        double[] fIk = norm(W[0] - E[0], W[1] - E[1], W[2] - E[2]);
        // raised pose: both arms thrust to the sky, slightly spread
        double[] uUp = norm(sx * 0.28, 0.94, 0.16);
        double[] fUp = norm(sx * 0.14, 0.97, 0.20);
        double[] u = lerp(uIk, uUp, t);
        double[] f = lerp(fIk, fUp, t);
        double[] El = {S[0] + u[0] * l1, S[1] + u[1] * l1, S[2] + u[2] * l1};
        double[] Wr = {El[0] + f[0] * l2, El[1] + f[1] * l2, El[2] + f[2] * l2};
        capsule(m, S[0], S[1], S[2], El[0], El[1], El[2], 1.5, BONE);
        ellipsoid(m, El[0], El[1], El[2], 2.1, 2.1, 2.1, JOINT);
        // forearm: radius and ulna
        double[] side = {1, 0, 0};
        capsule(m, El[0] + side[0] * 0.8, El[1], El[2], Wr[0] + side[0] * 0.8, Wr[1], Wr[2], 0.95, BONE);
        capsule(m, El[0] - side[0] * 0.8, El[1], El[2], Wr[0] - side[0] * 0.8, Wr[1], Wr[2], 0.95, BONE);
        ellipsoid(m, Wr[0], Wr[1], Wr[2], 2.0, 2.0, 2.0, JOINT);
        hand(m, sx, Wr, f, t, groundY);
    }

    private void hand(Map<Long, Byte> m, int sx, double[] W, double[] f, double t, double groundY) {
        final double hs = 1.45;
        double[] sd = {1, 0, 0};
        double[] n = norm(f[1] * sd[2] - f[2] * sd[1], f[2] * sd[0] - f[0] * sd[2], f[0] * sd[1] - f[1] * sd[0]);
        // palm
        double[] pc = {W[0] + f[0] * 2.6 * hs, W[1] + f[1] * 2.6 * hs, W[2] + f[2] * 2.6 * hs};
        for (double i = -1; i <= 1; i += 0.5)
            capsule(m, W[0] + sd[0] * 2.6 * hs * i, W[1], W[2] + sd[2] * 2.6 * hs * i,
                    pc[0] + sd[0] * 2.8 * hs * i, pc[1], pc[2] + sd[2] * 2.8 * hs * i, 0.9 * hs, BONE);
        double[] lens = {6.5, 8.0, 7.6, 6.0};
        double[] ws = {-2.1, -0.7, 0.7, 2.1};
        double curl = 0.18 + 0.1 * (1 - t);
        for (int i = 0; i < 4; i++) {
            double[] base0 = {pc[0] + sd[0] * ws[i] * hs, pc[1] + sd[1] * ws[i] * hs, pc[2] + sd[2] * ws[i] * hs};
            double[] dirF = norm(f[0] + sd[0] * ws[i] * 0.22, f[1] + sd[1] * ws[i] * 0.22, f[2] + sd[2] * ws[i] * 0.22);
            finger(m, base0, dirF, n, lens[i] * hs, curl, 0.5 * hs);
        }
        double[] tb = {W[0] + f[0] * 1.2 * hs - sd[0] * 2.6 * hs * sx, W[1] + f[1] * 1.2 * hs, W[2] + f[2] * 1.2 * hs};
        double[] td = norm(f[0] * 0.5 - sd[0] * 0.9 * sx, f[1] * 0.5, f[2] * 0.5 + 0.2);
        finger(m, tb, td, n, 5.0 * hs, curl, 0.6 * hs);
    }

    private void finger(Map<Long, Byte> m, double[] b, double[] d, double[] n, double len, double curl, double r) {
        double[] p = {b[0], b[1], b[2]};
        double[] dir = d;
        double seg = len / 3.0;
        ellipsoid(m, p[0], p[1], p[2], r * 1.25, r * 1.25, r * 1.25, JOINT);
        for (int i = 0; i < 3; i++) {
            double[] q = {p[0] + dir[0] * seg, p[1] + dir[1] * seg, p[2] + dir[2] * seg};
            capsule(m, p[0], p[1], p[2], q[0], q[1], q[2], i == 2 ? r * 0.65 : r, BONE);
            if (i < 2) ellipsoid(m, q[0], q[1], q[2], r * 1.2, r * 1.2, r * 1.2, JOINT);
            p = q;
            dir = norm(dir[0] + n[0] * curl, dir[1] + n[1] * curl, dir[2] + n[2] * curl);
        }
        spike(m, p[0], p[1], p[2], p[0] + dir[0] * 2.2, p[1] + dir[1] * 2.2, p[2] + dir[2] * 2.2, r * 0.7, HORN);
    }

    /**
     * Builds the god for the given emergence u (0 = buried, 1 = standing) and arm pose t
     * (0 = hands planted on the ground, 1 = both hands raised). Cells are returned relative to the point on the
     * ground directly below the pelvis; only cells at or above the ground plane are included.
     */
    public Map<Long, Byte> build(double u, double armT) {
        Map<Long, Byte> m = new HashMap<>(base);
        double groundY = (1 - u) * H0;
        arm(m, -1, groundY, armT);
        arm(m, 1, groundY, armT);
        int gc = (int) Math.round(groundY * s);
        Map<Long, Byte> out = new HashMap<>(m.size());
        for (Map.Entry<Long, Byte> en : m.entrySet()) {
            int y = ky(en.getKey());
            if (y < gc) continue;
            out.put(key(kx(en.getKey()), y - gc, kz(en.getKey())), en.getValue());
        }
        return out;
    }

    /** Height of the raised hands' fingertips above the feet, in cells at the model's scale. */
    public int fullHeightCells() {
        return (int) Math.ceil(84 * s);
    }

    /** Cell (relative to the ground point) of the energy orb centre between the raised hands. */
    public int[] orbCell() {
        return new int[]{0, (int) Math.round(82 * s), (int) Math.round(9 * s)};
    }

    public double scale() {
        return s;
    }
}
