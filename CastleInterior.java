package dev.netherking.build;

import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.Chest;
import org.bukkit.block.data.type.Ladder;

import java.util.Random;

import static org.bukkit.Material.*;

/**
 * Furnishes the inside of the castle: great hall (banquet tables, fireplaces, knight statues, floor inlay),
 * the soaring central nave with galleries and an observatory, six furnished rooms in the two wings
 * (library, armory, barracks / kitchen, royal bedchamber, war room) and the gatehouse guard rooms.
 * Everything is real blocks placed through the same Editor as the rest of the build.
 */
final class CastleInterior {

    private final Editor e;
    private final World w;
    private final int cx, cz, by;
    private final Random r;
    private final Loot.Pool[] pools = new Loot.Pool[8];
    private int chests;

    CastleInterior(Editor e, World w, int cx, int cz, int by, Random r) {
        this.e = e;
        this.w = w;
        this.cx = cx;
        this.cz = cz;
        this.by = by;
        this.r = r;
        for (int s = 0; s < 8; s++) if (s != 2) pools[s] = Loot.pool(s);
    }

    void build() {
        hall();
        nave();
        for (int sx = -1; sx <= 1; sx += 2) wing(sx);
        for (int sx = -1; sx <= 1; sx += 2) guardRoom(sx);
    }

    // ------------------------------------------------------------ helpers

    private static org.bukkit.block.BlockFace opposite(BlockFace f) {
        return f.getOppositeFace();
    }

    private void lootChest(int x, int y, int z, BlockFace face, int sector) {
        Chest c = (Chest) CHEST.createBlockData();
        c.setFacing(face);
        e.set(x, y, z, c);
        int s = sector % 8;
        if (s == 2) s = 3;
        final Loot.Pool pool = pools[s];
        final int off = chests++ * 7;
        e.after(x, z, () -> {
            Block b = w.getBlockAt(cx + x, y, cz + z);
            if (b.getState() instanceof org.bukkit.block.Chest ch) Loot.fill(ch.getInventory(), pool, off);
        });
    }

    private void chair(int x, int y, int z, BlockFace back) {
        e.set(x, y, z, e.stair(CRIMSON_STAIRS, back, false));
    }

    private void table(int x1, int z1, int x2, int z2, int y) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++)
            for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) e.set(x, y, z, e.slab(CRIMSON_SLAB, false));
    }

    private void sconce(int x, int y, int z) {
        e.set(x, y, z, BLACKSTONE_WALL);
        e.set(x, y + 1, z, SOUL_LANTERN);
    }

    private void chandelier(int x, int z, int topY, int drop) {
        e.box(x, topY - drop, z, x, topY, z, IRON_BARS);
        e.set(x, topY - drop - 1, z, e.lantern(SOUL_LANTERN, true));
        for (int d = -1; d <= 1; d += 2) {
            e.set(x + d, topY - drop, z, IRON_BARS);
            e.set(x, topY - drop, z + d, IRON_BARS);
            e.set(x + d * 2, topY - drop, z, IRON_BARS);
            e.set(x, topY - drop, z + d * 2, IRON_BARS);
            e.set(x + d * 2, topY - drop - 1, z, e.lantern(LANTERN, true));
            e.set(x, topY - drop - 1, z + d * 2, e.lantern(LANTERN, true));
        }
    }

    private void statue(int x, int z, BlockFace face) {
        e.box(x - 1, by + 1, z - 1, x + 1, by + 1, z + 1, POLISHED_BLACKSTONE_BRICKS);
        e.box(x - 1, by + 2, z - 1, x + 1, by + 3, z + 1, BLACKSTONE);
        e.box(x - 1, by + 4, z, x + 1, by + 5, z, POLISHED_BLACKSTONE);
        e.box(x - 1, by + 6, z - 1, x + 1, by + 8, z + 1, NETHERITE_BLOCK);
        e.box(x - 2, by + 6, z, x - 2, by + 8, z, BLACKSTONE_WALL);
        e.box(x + 2, by + 6, z, x + 2, by + 8, z, BLACKSTONE_WALL);
        e.box(x, by + 9, z, x, by + 9, z, GILDED_BLACKSTONE);
        e.set(x, by + 10, z, e.dir(SKELETON_WALL_SKULL, face));
        e.set(x, by + 10, z + face.getModZ(), e.dir(SKELETON_WALL_SKULL, face));
        e.set(x, by + 11, z, BLACKSTONE_WALL);
        e.set(x + face.getModX() * 2, by + 6, z + face.getModZ() * 2, IRON_BARS);
        e.box(x + face.getModX() * 2, by + 6, z + face.getModZ() * 2, x + face.getModX() * 2, by + 11, z + face.getModZ() * 2, IRON_BARS);
        e.set(x + face.getModX() * 2, by + 12, z + face.getModZ() * 2, NETHERITE_BLOCK);
        e.set(x - 1, by + 9, z, RED_CARPET);
        e.set(x + 1, by + 9, z, RED_CARPET);
    }

    private void fireplace(int x) {
        e.box(x - 3, by + 1, -20, x + 3, by + 10, -18, NETHER_BRICKS);
        e.box(x - 1, by + 1, -20, x + 1, by + 3, -19, AIR);
        e.box(x - 1, by + 1, -20, x + 1, by + 1, -19, NETHERRACK);
        e.box(x - 1, by + 2, -20, x + 1, by + 2, -20, FIRE);
        e.box(x - 2, by + 4, -20, x + 2, by + 4, -18, RED_NETHER_BRICKS);
        e.box(x - 1, by + 10, -20, x + 1, by + 43, -19, NETHER_BRICKS);
        e.set(x - 3, by + 5, -17, e.stair(NETHER_BRICK_STAIRS, BlockFace.SOUTH, false));
        e.set(x + 3, by + 5, -17, e.stair(NETHER_BRICK_STAIRS, BlockFace.SOUTH, false));
        e.set(x, by + 5, -17, e.dir(SKELETON_WALL_SKULL, BlockFace.SOUTH));
        e.set(x, by + 6, -17, e.dir(RED_WALL_BANNER, BlockFace.SOUTH));
        e.set(x - 2, by + 5, -20, SOUL_LANTERN);
        e.set(x + 2, by + 5, -20, SOUL_LANTERN);
    }

    // ------------------------------------------------------------ great hall

    private void hall() {
        // floor medallion: ring of crying obsidian around a gilded red emblem
        for (int dx = -11; dx <= 11; dx++)
            for (int dz = -11; dz <= 11; dz++) {
                double d = Math.hypot(dx, dz);
                if (d >= 9 && d <= 10.4) e.set(dx, by, dz, CRYING_OBSIDIAN);
                else if (d >= 7.6 && d < 9) e.set(dx, by, dz, GILDED_BLACKSTONE);
                else if (d < 3.4) e.set(dx, by, dz, d < 1.6 ? GILDED_BLACKSTONE : RED_NETHER_BRICKS);
            }
        // banquet tables, benches, feast
        for (int sx = -1; sx <= 1; sx += 2) {
            int tx = sx * 14;
            table(tx, -8, tx, 10, by + 1);
            BlockFace inner = sx > 0 ? BlockFace.WEST : BlockFace.EAST;
            for (int z = -8; z <= 10; z++) {
                chair(tx + (sx > 0 ? -2 : 2), by + 1, z, inner);
                chair(tx + (sx > 0 ? 2 : -2), by + 1, z, opposite(inner));
                if (z % 3 == 0) e.set(tx, by + 2, z, SOUL_LANTERN);
                else if (z % 3 == 1) e.set(tx, by + 2, z, z % 2 == 0 ? CAKE : FLOWER_POT);
                else e.set(tx, by + 2, z, CANDLE);
            }
        }
        // fireplaces
        fireplace(-21);
        fireplace(21);
        // knight statues along both side walls, banners and skulls above
        for (int sx = -1; sx <= 1; sx += 2)
            for (int z : new int[]{-15, -9, 5, 11}) {
                statue(sx * 29, z, sx > 0 ? BlockFace.WEST : BlockFace.EAST);
                e.set(sx * 32, by + 18, z, e.dir(SKELETON_WALL_SKULL, sx > 0 ? BlockFace.WEST : BlockFace.EAST));
                e.set(sx * 32, by + 17, z, e.dir(RED_WALL_BANNER, sx > 0 ? BlockFace.WEST : BlockFace.EAST));
            }
        // wall sconces
        for (int sx = -1; sx <= 1; sx += 2)
            for (int z = -18; z <= 18; z += 6) {
                if (Math.abs(z) < 3) continue;
                sconce(sx * 32, by + 7, z);
                sconce(sx * 32, by + 25, z);
            }
        // great doorways to the wings, framed in chiselled stone with banners
        for (int sx = -1; sx <= 1; sx += 2) {
            e.box(sx * 33, by + 1, -1, sx * 34, by + 4, 1, AIR);
            for (int y = by + 1; y <= by + 5; y++) {
                e.set(sx * 33, y, -2, CHISELED_STONE_BRICKS);
                e.set(sx * 33, y, 2, CHISELED_STONE_BRICKS);
            }
            e.box(sx * 33, by + 5, -2, sx * 33, by + 5, 2, CHISELED_STONE_BRICKS);
            e.set(sx * 31, by + 4, -2, e.dir(RED_WALL_BANNER, sx > 0 ? BlockFace.WEST : BlockFace.EAST));
            e.set(sx * 31, by + 4, 2, e.dir(RED_WALL_BANNER, sx > 0 ? BlockFace.WEST : BlockFace.EAST));
        }
        // glowing crimson ceiling frieze
        for (int x = -32; x <= 32; x += 4) {
            e.set(x, by + 43, -20, SHROOMLIGHT);
            e.set(x, by + 43, 20, SHROOMLIGHT);
        }
    }

    // ------------------------------------------------------------ central nave (open to the great tower)

    private void nave() {
        // open the hall ceiling into the tower shaft
        e.box(-8, by + 44, -6, 8, by + 44, 10, AIR);
        int[] floors = {60, 78, 90};
        for (int f : floors) {
            for (int x = -8; x <= 8; x++)
                for (int z = -6; z <= 10; z++) {
                    boolean ring = Math.abs(x) >= 6 || z <= -4 || z >= 8;
                    if (!ring) continue;
                    e.set(x, by + f, z, ((x + z) & 1) == 0 ? POLISHED_BLACKSTONE_BRICKS : CRIMSON_PLANKS);
                    boolean edge = Math.abs(x) == 6 || z == -4 || z == 8;
                    boolean inner = (Math.abs(x) >= 6 && Math.abs(x) <= 6) || z == -4 || z == 8;
                    if (inner && (x + z) % 3 == 0) {
                        e.set(x, by + f + 1, z, BLACKSTONE_WALL);
                        e.set(x, by + f + 2, z, SOUL_LANTERN);
                    } else if (edge) {
                        e.set(x, by + f + 1, z, BLACKSTONE_WALL);
                    }
                }
            e.box(-5, by + f, -3, 5, by + f, 7, AIR);
        }
        // ladder shaft from the hall floor to the observatory
        for (int y = by + 1; y <= by + 95; y++) {
            e.set(7, y, -5, POLISHED_BLACKSTONE_BRICKS);
            Ladder l = (Ladder) LADDER.createBlockData();
            l.setFacing(BlockFace.WEST);
            e.set(6, y, -5, l);
        }
        // hanging chandeliers down the shaft
        chandelier(0, 2, by + 94, 10);
        chandelier(0, 2, by + 76, 8);
        chandelier(0, 2, by + 58, 8);
        // observatory furnishings
        e.set(-7, by + 91, 2, ENCHANTING_TABLE);
        for (int z = -2; z <= 6; z += 2) {
            e.set(-8, by + 91, z, BOOKSHELF);
            e.set(-8, by + 92, z, BOOKSHELF);
        }
        e.set(7, by + 91, 2, e.dir(LECTERN, BlockFace.WEST));
        e.set(7, by + 91, 5, e.dir(LECTERN, BlockFace.WEST));
        e.set(0, by + 91, 9, e.dir(RED_WALL_BANNER, BlockFace.NORTH));
        lootChest(-7, by + 91, 8, BlockFace.EAST, 7);
        e.set(5, by + 61, 8, e.dir(SKELETON_WALL_SKULL, BlockFace.NORTH));
        e.set(-5, by + 61, 8, e.dir(SKELETON_WALL_SKULL, BlockFace.NORTH));
    }

    // ------------------------------------------------------------ wings

    private static int X(int sx, int u) {
        return sx * (34 + u);
    }

    private void wing(int sx) {
        final int zMax = sx < 0 ? 12 : 3;
        BlockFace toHall = sx > 0 ? BlockFace.WEST : BlockFace.EAST;
        BlockFace toOuter = opposite(toHall);
        int[] ys = {by + 1, by + 13, by + 25};
        // timber floors (the hole for each staircase is cut afterwards)
        for (int f : new int[]{by + 12, by + 24})
            e.boxP(Math.min(X(sx, 1), X(sx, 13)), f, -15, Math.max(X(sx, 1), X(sx, 13)), f, 21,
                    (a, b, c) -> ((a + c) & 1) == 0 ? CRIMSON_PLANKS : DARK_OAK_PLANKS);
        // staircases: flight 1 (south), flight 2 (north)
        int xa = X(sx, 12), xb = X(sx, 13);
        for (int i = 0; i <= 10; i++) {
            int z = -15 + i, y = by + 1 + i;
            for (int x : new int[]{xa, xb}) {
                e.set(x, y, z, e.stair(STONE_BRICK_STAIRS, BlockFace.SOUTH, false));
                if (y - 1 >= by + 1) e.box(x, by + 1, z, x, y - 1, z, STONE_BRICKS);
            }
        }
        e.box(Math.min(xa, xb), by + 12, -15, Math.max(xa, xb), by + 12, -5, AIR);
        int xc = X(sx, 10), xd = X(sx, 11);
        for (int j = 0; j <= 10; j++) {
            int z = -4 - j, y = by + 13 + j;
            for (int x : new int[]{xc, xd}) {
                e.set(x, y, z, e.stair(STONE_BRICK_STAIRS, BlockFace.NORTH, false));
                if (y - 1 >= by + 13) e.box(x, by + 13, z, x, y - 1, z, STONE_BRICKS);
            }
        }
        e.box(Math.min(xc, xd), by + 24, -14, Math.max(xc, xd), by + 24, -4, AIR);
        // lights and banners in every room
        for (int y : ys) {
            for (int z = -12; z <= zMax; z += 6) {
                sconce(X(sx, 1), y + 3, z);
            }
            e.set(X(sx, 5), y + 9, -8, e.lantern(SOUL_LANTERN, true));
        }
        if (sx < 0) {
            library(sx, ys[0], zMax, toHall, toOuter);
            armory(sx, ys[1], zMax, toHall, toOuter);
            barracks(sx, ys[2], zMax, toHall, toOuter);
        } else {
            kitchen(sx, ys[0], zMax, toHall, toOuter);
            bedchamber(sx, ys[1], zMax, toHall, toOuter);
            warRoom(sx, ys[2], zMax, toHall, toOuter);
        }
    }

    private void library(int sx, int y0, int zMax, BlockFace toHall, BlockFace toOuter) {
        for (int y = y0; y <= y0 + 4; y++) {
            for (int z = -14; z <= zMax; z++) {
                if (z >= -2 && z <= 2) continue;
                e.set(X(sx, 1), y, z, BOOKSHELF);
            }
            for (int u = 2; u <= 9; u++) e.set(X(sx, u), y, -15, BOOKSHELF);
            for (int z = 4; z <= zMax; z++) e.set(X(sx, 9), y, z, BOOKSHELF);
        }
        e.boxP(Math.min(X(sx, 3), X(sx, 8)), y0, 4, Math.max(X(sx, 3), X(sx, 8)), y0, 11, Editor.m(RED_CARPET));
        int tx = X(sx, 6);
        e.set(tx, y0, 7, ENCHANTING_TABLE);
        for (int dx = -2; dx <= 2; dx++)
            for (int dz = -2; dz <= 2; dz++) {
                if (Math.max(Math.abs(dx), Math.abs(dz)) != 2 || (dx == 0 && dz == 2)) continue;
                e.set(tx + dx, y0, 7 + dz, BOOKSHELF);
                e.set(tx + dx, y0 + 1, 7 + dz, BOOKSHELF);
            }
        table(X(sx, 3), -10, X(sx, 3), -4, y0);
        for (int z = -10; z <= -4; z++) {
            chair(X(sx, 4), y0, z, toOuter);
            if (z % 2 == 0) e.set(X(sx, 3), y0 + 1, z, CANDLE);
            else e.set(X(sx, 3), y0 + 1, z, e.dir(LECTERN, toHall));
        }
        e.set(X(sx, 7), y0, -13, e.dir(LECTERN, BlockFace.SOUTH));
        e.set(X(sx, 5), y0, -13, e.dir(LECTERN, BlockFace.SOUTH));
        e.set(X(sx, 8), y0, 0, SKELETON_SKULL);
        lootChest(X(sx, 9), y0, -13, toHall, 0);
        chandelier(X(sx, 6), 7, y0 + 10, 3);
    }

    private void armory(int sx, int y0, int zMax, BlockFace toHall, BlockFace toOuter) {
        for (int i = 0; i < 8; i++) {
            int z = -14 + i * 2;
            Material m = i % 4 == 0 ? ANVIL : i % 4 == 1 ? GRINDSTONE : i % 4 == 2 ? SMITHING_TABLE : BLAST_FURNACE;
            e.set(X(sx, 2), y0, z, (BlockData) (m == BLAST_FURNACE ? e.dir(m, toOuter) : e.data(m)));
        }
        for (int z = 0; z <= zMax - 1; z += 2) {
            e.set(X(sx, 1), y0, z, NETHERITE_BLOCK);
            e.set(X(sx, 1), y0 + 1, z, SKELETON_SKULL);
            e.box(X(sx, 1), y0 + 2, z, X(sx, 1), y0 + 3, z, IRON_BARS);
            e.set(X(sx, 2), y0 + 3, z, e.dir(RED_WALL_BANNER, toOuter));
        }
        e.set(X(sx, 5), y0, 6, LAVA_CAULDRON);
        e.set(X(sx, 7), y0, 6, CAULDRON);
        for (int z = 2; z <= zMax; z += 3) e.set(X(sx, 9), y0, z, BARREL);
        for (int x = 4; x <= 8; x++) e.set(X(sx, x), y0, -13, IRON_BARS);
        lootChest(X(sx, 9), y0, -13, toHall, 1);
        lootChest(X(sx, 9), y0, 9, toHall, 3);
        e.boxP(Math.min(X(sx, 3), X(sx, 8)), y0, 0, Math.max(X(sx, 3), X(sx, 8)), y0, 4, Editor.m(BLACK_CARPET));
        chandelier(X(sx, 5), 2, y0 + 10, 3);
    }

    private void barracks(int sx, int y0, int zMax, BlockFace toHall, BlockFace toOuter) {
        for (int z = -13; z <= zMax - 1; z += 4) {
            e.bed(RED_BED, X(sx, 1), y0, z, toOuter);
            e.set(X(sx, 1) + toHall.getModX(), y0 + 1, z, RED_CARPET);
            e.set(X(sx, 4), y0, z, BARREL);
        }
        e.boxP(Math.min(X(sx, 4), X(sx, 6)), y0, -13, Math.max(X(sx, 4), X(sx, 6)), y0, zMax, Editor.m(RED_CARPET));
        table(X(sx, 7), -6, X(sx, 7), 4, y0);
        for (int z = -6; z <= 4; z++) {
            chair(X(sx, 8), y0, z, toOuter);
            e.set(X(sx, 7), y0 + 1, z, z % 2 == 0 ? CANDLE : CAKE);
        }
        lootChest(X(sx, 9), y0, -14, toHall, 4);
    }

    private void kitchen(int sx, int y0, int zMax, BlockFace toHall, BlockFace toOuter) {
        for (int z = -14; z <= zMax; z++) {
            Material m = z % 3 == 0 ? SMOKER : z % 3 == 1 ? FURNACE : BLAST_FURNACE;
            if (z >= -2 && z <= 2) continue;
            e.set(X(sx, 1), y0, z, e.dir(m, toOuter));
            e.box(X(sx, 1), y0 + 1, z, X(sx, 1), y0 + 3, z, NETHER_BRICKS);
        }
        for (int u = 2; u <= 8; u++) {
            e.set(X(sx, u), y0, -15, u % 2 == 0 ? BARREL : COMPOSTER);
            e.set(X(sx, u), y0 + 1, -15, u % 2 == 0 ? BARREL : HAY_BLOCK);
        }
        e.set(X(sx, 9), y0, -14, CAULDRON);
        e.set(X(sx, 9), y0, -12, WATER_CAULDRON);
        table(X(sx, 5), -9, X(sx, 5), 1, y0);
        for (int z = -9; z <= 1; z++) {
            chair(X(sx, 4), y0, z, toHall);
            chair(X(sx, 6), y0, z, toOuter);
            e.set(X(sx, 5), y0 + 1, z, z % 3 == 0 ? CAKE : z % 3 == 1 ? FLOWER_POT : CANDLE);
        }
        e.box(X(sx, 8), y0, -8, X(sx, 9), y0 + 1, -6, HAY_BLOCK);
        lootChest(X(sx, 9), y0, 2, toHall, 5);
        chandelier(X(sx, 5), -4, y0 + 10, 3);
    }

    private void bedchamber(int sx, int y0, int zMax, BlockFace toHall, BlockFace toOuter) {
        for (int bz : new int[]{-8, -7}) e.bed(RED_BED, X(sx, 8), y0, bz, toOuter);
        for (int bz : new int[]{-9, -6}) {
            e.box(X(sx, 6), y0, bz, X(sx, 6), y0 + 4, bz, CRIMSON_FENCE);
            e.box(X(sx, 9), y0, bz, X(sx, 9), y0 + 4, bz, CRIMSON_FENCE);
        }
        e.boxP(Math.min(X(sx, 6), X(sx, 9)), y0 + 5, -9, Math.max(X(sx, 6), X(sx, 9)), y0 + 5, -6, Editor.m(RED_WOOL));
        e.boxP(Math.min(X(sx, 4), X(sx, 8)), y0, -13, Math.max(X(sx, 4), X(sx, 8)), y0, 1, Editor.m(RED_CARPET));
        for (int z = -14; z <= -13; z++) for (int y = y0; y <= y0 + 1; y++) e.set(X(sx, 2), y, z, BARREL);
        for (int z = -1; z <= zMax; z++) e.set(X(sx, 1), y0, z, z % 2 == 0 ? BOOKSHELF : BARREL);
        e.box(X(sx, 5), y0, -15, X(sx, 7), y0 + 1, -15, NETHER_BRICKS);
        e.set(X(sx, 6), y0, -15, NETHERRACK);
        e.set(X(sx, 6), y0 + 1, -15, FIRE);
        e.set(X(sx, 3), y0, -3, e.dir(LECTERN, toOuter));
        e.set(X(sx, 4), y0, -11, SOUL_LANTERN);
        lootChest(X(sx, 9), y0, -13, toHall, 6);
        lootChest(X(sx, 9), y0, 1, toHall, 7);
        e.set(X(sx, 1), y0 + 3, -10, e.dir(SKELETON_WALL_SKULL, toOuter));
        e.set(X(sx, 1), y0 + 2, -10, e.dir(RED_WALL_BANNER, toOuter));
    }

    private void warRoom(int sx, int y0, int zMax, BlockFace toHall, BlockFace toOuter) {
        // a relief map of the Nether on the central table
        for (int u = 3; u <= 9; u++)
            for (int z = -12; z <= zMax; z++) {
                double n = Math.sin(u * 0.9) + Math.cos(z * 0.7) + Math.sin((u + z) * 0.5);
                Material m = n > 1.2 ? NETHERRACK : n > 0.4 ? CRIMSON_NYLIUM : n > -0.6 ? WARPED_NYLIUM : n > -1.4 ? BASALT : ORANGE_CONCRETE;
                e.set(X(sx, u), y0, z, m);
            }
        for (int u = 3; u <= 9; u++) {
            e.set(X(sx, u), y0, -13, BLACKSTONE);
            e.set(X(sx, u), y0, zMax + 1, BLACKSTONE);
        }
        e.set(X(sx, 6), y0 + 1, -5, RED_NETHER_BRICK_WALL);
        e.set(X(sx, 6), y0 + 2, -5, RED_NETHER_BRICK_WALL);
        e.cone(X(sx, 6), -5, 1, y0 + 3, 3, Editor.m(RED_NETHER_BRICKS));
        for (int z = -9; z <= zMax - 1; z += 3) {
            e.set(X(sx, 4), y0 + 1, z, SKELETON_SKULL);
            e.set(X(sx, 8), y0 + 1, z, WITHER_SKELETON_SKULL);
        }
        for (int i = 0; i < 4; i++) e.set(X(sx, 1), y0, -12 + i * 3, CARTOGRAPHY_TABLE);
        e.set(X(sx, 1), y0 + 1, -6, e.dir(RED_WALL_BANNER, toOuter));
        e.set(X(sx, 2), y0, -14, e.dir(LECTERN, BlockFace.SOUTH));
        lootChest(X(sx, 9), y0, -14, toHall, 3);
        lootChest(X(sx, 9), y0, zMax, toHall, 4);
    }

    // ------------------------------------------------------------ gatehouse guard rooms

    private void guardRoom(int sx) {
        int x1 = Math.min(sx * 7, sx * 13), x2 = Math.max(sx * 7, sx * 13);
        e.box(x1, by + 1, 22, x2, by + 10, 30, AIR);
        e.box(sx * 6, by + 1, 25, sx * 6, by + 3, 27, AIR);
        for (int y = by + 1; y <= by + 4; y++) {
            e.set(sx * 6, y, 24, CHISELED_STONE_BRICKS);
            e.set(sx * 6, y, 28, CHISELED_STONE_BRICKS);
        }
        BlockFace toPassage = sx > 0 ? BlockFace.WEST : BlockFace.EAST;
        e.bed(RED_BED, sx * 13, by + 1, 23, BlockFace.SOUTH);
        e.bed(RED_BED, sx * 11, by + 1, 23, BlockFace.SOUTH);
        e.bed(RED_BED, sx * 9, by + 1, 23, BlockFace.SOUTH);
        table(sx * 10, 27, sx * 10, 28, by + 1);
        chair(sx * 9, by + 1, 27, toPassage);
        chair(sx * 11, by + 1, 27, opposite(toPassage));
        e.set(sx * 10, by + 2, 27, CANDLE);
        e.set(sx * 10, by + 2, 28, CAKE);
        for (int z = 25; z <= 29; z++) e.set(sx * 13, by + 1, z, z % 2 == 0 ? BARREL : IRON_BARS);
        e.box(sx * 8, by + 1, 30, sx * 8, by + 3, 30, IRON_BARS);
        e.set(sx * 12, by + 3, 30, e.dir(RED_WALL_BANNER, BlockFace.NORTH));
        e.set(sx * 9, by + 3, 30, e.dir(SKELETON_WALL_SKULL, BlockFace.NORTH));
        e.set(sx * 10, by + 9, 26, e.lantern(SOUL_LANTERN, true));
        e.set(sx * 10, by + 10, 26, IRON_BARS);
        lootChest(sx * 12, by + 1, 29, BlockFace.NORTH, 5);
    }
}
