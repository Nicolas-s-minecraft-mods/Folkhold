package io.github.nicolasgoyon.folkhold.world.village;

import it.unimi.dsi.fastutil.ints.IntArrayFIFOQueue;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2BooleanMap;
import it.unimi.dsi.fastutil.longs.Long2BooleanOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2IntMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.material.FluidState;

/**
 * The ground traps of a village: the places inside the outer wall that a villager can get to, and from where it has no
 * walk to the plaza.
 *
 * <ul>
 *   <li>A cell is the position of the feet of a villager. A ground cell has 2 free blocks on a floor. A water cell is
 *       the top block of water in a column, with a free block above it: the villager floats there.</li>
 *   <li>A block is free when it has no collision shape, or when it is a wooden door, a climbable block or a fence
 *       gate of a gate of the village (see {@link FolkNavigation}). The floor of a ground cell has a collision shape.
 *       The top of a wall, a fence or a fence gate is not a floor. Lava at the feet or at the head gives no cell. A
 *       cell in a zone of the wall (see {@link WallZones}) is not a cell: the villagers do not walk there.</li>
 *   <li>A walk goes from a cell to a cell next to it on the horizontal plane: 1 block up at most, or
 *       {@value #WALK_DOWN} blocks down at most, as the path finder of the villagers (see {@link Pits}). A step up
 *       needs a free block above the head. A villager does not jump when the block above its feet is in a zone of the
 *       wall (see {@link FolkNavigation#allowsJump}): from such a cell, there is no step up. From a water cell, a step
 *       up needs deep water: a fluid height of {@value #CLIMB_WATER} blocks or more (a source or a falling column), or
 *       a fluid height of {@value #JUMP_WATER} blocks or less (the villager jumps from the bottom). In shallow flowing
 *       water between these heights, the villager swims near the bottom: it does not jump, and its box does not get out
 *       of the water for the climb. Thus it gets over no bank, also not over a bottom slab.</li>
 *   <li>The reach of the plaza is the set of the cells that a villager gets to from the plaza: a walk, or a fall of any
 *       height. The cells of the plaza are the cells {@value #PLAZA_RADIUS} blocks from the heart or nearer, and
 *       {@value #PLAZA_HEIGHT} blocks above or below the heart at most. A trap is a cell of the reach with no walk to
 *       the plaza.</li>
 *   <li>With the dry rule, a ground cell that a villager gets to on the ground needs a walk to the plaza on ground
 *       cells only: its walk out does not go into water. The path finder of a villager on the ground does not find a
 *       long way across a pond: a villager on a low bank next to a wide pond stays there, also when the pond has a step
 *       out at its far end. A villager gets to a ground cell on the ground when a chain of walks and falls from the
 *       plaza goes to the cell on ground cells only. A water cell, and a ground cell that a villager gets to only
 *       across water, keep the walks through water: the path finder that does not swim to a place does not swim back
 *       from it either.</li>
 *   <li>All the cells are in the area of the check (see {@link Area}), for example the area inside the outer wall
 *       (see {@link #insideOuterWall}).</li>
 *   <li>A current is a water cell of the reach with flowing water (not a source). The current of shallow flowing
 *       water is stronger than the swim of a villager: it can pin the villager against a bank, also when the water
 *       has a walk out. A leak is a free block of a ground cell of the reach, at the feet or at the head, with water
 *       next to it on the horizontal plane or above it: the water flows into it. The check gives the currents and
 *       the leaks, and the fill removes them (see {@link GroundTrapFill}).</li>
 * </ul>
 */
public final class GroundTraps {
    /** A walk goes down this number of blocks at most in one step, as the path finder of the villagers. */
    public static final int WALK_DOWN = Pits.MAX_DOWN;
    /** A villager in water with this fluid height or more floats over a bank of 1 block. */
    public static final float CLIMB_WATER = 0.8F;
    /** A villager in water with this fluid height or less jumps from the bottom, as on the ground. */
    public static final float JUMP_WATER = 0.4F;
    /** The cells of the plaza are this number of blocks from the heart or nearer, on each horizontal axis. */
    public static final int PLAZA_RADIUS = 4;
    /** The cells of the plaza are this number of blocks above or below the heart at most. */
    public static final int PLAZA_HEIGHT = 2;

    private static final byte NONE = 0;
    private static final byte GROUND = 1;
    private static final byte WATER = 2;

    private GroundTraps() {
    }

    /** The columns of the check. */
    @FunctionalInterface
    public interface Area {
        /**
         * True if the check covers a column.
         *
         * @param x the X of the column
         * @param z the Z of the column
         * @return true in the area
         */
        boolean contains(int x, int z);
    }

    /** The fence gates that the villagers open. */
    @FunctionalInterface
    public interface Gates {
        /**
         * True if the villagers open the fence gate at a position.
         *
         * @param pos the position of the fence gate
         * @return true for a gate of the village
         */
        boolean opens(BlockPos pos);
    }

    /**
     * The gates of a set of positions, for example the gates of a heart (see {@link FolkNavigation}).
     *
     * @param gates the positions (see {@link BlockPos#asLong})
     * @return the gates
     */
    public static Gates gatesOf(LongSet gates) {
        return pos -> gates.contains(pos.asLong());
    }

    /**
     * The gates of a village before its first scan: each fence gate that is not the gate of a pen, as the gates of
     * the layout (see {@link VillageLayout#gates}).
     *
     * @param level the level
     * @return the gates
     */
    public static Gates villageGates(Level level) {
        Long2BooleanMap known = new Long2BooleanOpenHashMap();
        return pos -> known.computeIfAbsent(pos.asLong(), key -> !VillagePens.isPenGate(level, BlockPos.of(key)));
    }

    /**
     * A group of trap cells that touch: a pit, a hollow, a cave or a pond.
     *
     * @param sample the lowest cell of the group
     * @param cells  the number of cells
     * @param water  the number of water cells
     * @param box    the box of the cells
     */
    public record Trap(BlockPos sample, int cells, int water, BoundingBox box) {
    }

    /**
     * A way into a trap: a move from a cell with a walk to the plaza to a trap cell.
     *
     * @param from the cell with a walk to the plaza
     * @param trap the trap cell
     */
    public record Entry(BlockPos from, BlockPos trap) {
    }

    /**
     * The result of a check.
     *
     * @param reached  the number of cells in the reach of the plaza
     * @param plaza    the number of cells of the plaza
     * @param traps    the groups of trap cells, the largest group first
     * @param cells    the group of each trap cell (see {@link BlockPos#asLong}), an index in {@code traps}
     * @param entries  the ways into the traps
     * @param currents the water cells of the reach with flowing water
     * @param leaks    the free blocks of the ground cells of the reach with water next to them or above them
     */
    public record Result(int reached, int plaza, List<Trap> traps, Long2IntMap cells, List<Entry> entries,
            List<BlockPos> currents, List<BlockPos> leaks) {
        /** The number of trap cells. */
        public int trapCells() {
            return cells.size();
        }

        /**
         * True if a cell is a trap cell.
         *
         * @param pos the cell
         * @return true for a trap cell
         */
        public boolean isTrap(BlockPos pos) {
            return cells.containsKey(pos.asLong());
        }

        /**
         * The group of a trap cell.
         *
         * @param pos the trap cell
         * @return the index of the group in {@code traps}
         */
        public int groupOf(BlockPos pos) {
            return cells.get(pos.asLong());
        }
    }

    /**
     * The area inside the outer wall of a village: the columns in a box with less walls than the outer wall between
     * them and the heart (see {@link WallRings}). The count of the walls of the outer wall is the largest count from
     * the heart to a gate or to a corner of the box. A column on the outer wall is inside. A village with no wall has
     * all the box. With no gates, a line through a gate counts one wall less: a column just out of a gate can be
     * inside. A village with a free outline has the ground in its outer wall (see {@link VillageGround}): a natural
     * barrier with no column closes a part of it.
     *
     * @param zones the zones of the wall of the village
     * @param gates the fence gates of the gates of the village (see {@link BlockPos#asLong}), or an empty set
     * @param heart the position of the heart
     * @param box   the box of the village
     * @return the area
     */
    public static Area insideOuterWall(WallZones zones, LongSet gates, BlockPos heart, BoundingBox box) {
        if (!zones.grounds().isEmpty()) {
            VillageGround ground = zones.grounds().getLast();
            return (x, z) -> x >= box.minX() && x <= box.maxX() && z >= box.minZ() && z <= box.maxZ()
                    && ground.contains(x, z);
        }
        WallRings rings = new WallRings(zones::isWall, gates, heart);
        int walls = 0;
        for (long gate : gates) {
            walls = Math.max(walls, rings.wallOf(BlockPos.of(gate)));
        }
        for (int x : new int[] {box.minX(), box.maxX()}) {
            for (int z : new int[] {box.minZ(), box.maxZ()}) {
                walls = Math.max(walls, rings.region(new BlockPos(x, heart.getY(), z)));
            }
        }
        int outer = walls;
        Long2BooleanMap inside = new Long2BooleanOpenHashMap();
        return (x, z) -> x >= box.minX() && x <= box.maxX() && z >= box.minZ() && z <= box.maxZ()
                && inside.computeIfAbsent(ChunkPos.pack(x, z),
                        key -> outer == 0 || rings.region(new BlockPos(x, heart.getY(), z)) < outer);
    }

    /**
     * Finds the trap cells of a village.
     *
     * @param level the level
     * @param heart the position of the heart, on the plaza
     * @param area  the columns of the check
     * @param zones the zones of the wall of the village
     * @param gates the fence gates that the villagers open
     * @return the result
     */
    public static Result find(BlockGetter level, BlockPos heart, Area area, WallZones zones, Gates gates) {
        return find(level, heart, area, zones, gates, false);
    }

    /**
     * Finds the trap cells of a village, with the dry rule as an option.
     *
     * @param level the level
     * @param heart the position of the heart, on the plaza
     * @param area  the columns of the check
     * @param zones the zones of the wall of the village
     * @param gates the fence gates that the villagers open
     * @param dry   true for the dry rule: a walk out of a ground cell does not go into water
     * @return the result
     */
    public static Result find(BlockGetter level, BlockPos heart, Area area, WallZones zones, Gates gates,
            boolean dry) {
        Search search = new Search(level, area, zones, gates, dry);
        IntArrayList seeds = new IntArrayList();
        for (int dx = -PLAZA_RADIUS; dx <= PLAZA_RADIUS; dx++) {
            for (int dz = -PLAZA_RADIUS; dz <= PLAZA_RADIUS; dz++) {
                for (int dy = -PLAZA_HEIGHT; dy <= PLAZA_HEIGHT; dy++) {
                    int x = heart.getX() + dx;
                    int z = heart.getZ() + dz;
                    if (area.contains(x, z) && search.kind(x, heart.getY() + dy, z) != NONE) {
                        int index = search.add(BlockPos.asLong(x, heart.getY() + dy, z));
                        if (index >= 0) {
                            seeds.add(index);
                        }
                    }
                }
            }
        }
        search.expand();
        boolean[] walksOut = search.walksOut(seeds);
        Long2IntMap cells = new Long2IntOpenHashMap();
        List<Trap> traps = search.groups(walksOut, cells);
        return new Result(search.cells.size(), seeds.size(), traps, cells, search.entries(walksOut), search.currents(),
                search.leaks());
    }

    /** The search of the reach of the plaza, and of the walks back to it. */
    private static final class Search {
        private final BlockGetter level;
        private final Area area;
        private final WallZones zones;
        private final Gates gates;
        private final boolean dry;
        private final int minY;
        private final LongArrayList cells = new LongArrayList();
        private final Long2IntOpenHashMap index = new Long2IntOpenHashMap();
        /** The moves between the cells: from, to, and 1 for a walk or 0 for a fall. */
        private final IntArrayList moveFrom = new IntArrayList();
        private final IntArrayList moveTo = new IntArrayList();
        private final IntArrayList moveWalk = new IntArrayList();
        private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

        Search(BlockGetter level, Area area, WallZones zones, Gates gates, boolean dry) {
            this.level = level;
            this.area = area;
            this.zones = zones;
            this.gates = gates;
            this.dry = dry;
            this.minY = level.getMinY();
            index.defaultReturnValue(-1);
        }

        /** Adds a cell, and gives its index, or -1 for a cell that the search has. */
        int add(long cell) {
            if (index.containsKey(cell)) {
                return -1;
            }
            index.put(cell, cells.size());
            cells.add(cell);
            return cells.size() - 1;
        }

        /** Visits all the cells of the reach, in the order of their index. */
        void expand() {
            for (int i = 0; i < cells.size(); i++) {
                long cell = cells.getLong(i);
                int x = BlockPos.getX(cell);
                int y = BlockPos.getY(cell);
                int z = BlockPos.getZ(cell);
                boolean canClimb = (kind(x, y, z) == GROUND || climbWater(x, y, z))
                        && (zones.isEmpty() || !zones.contains(x, y + 1, z));
                boolean headRoom = isFree(x, y + 2, z);
                for (Direction direction : Direction.Plane.HORIZONTAL) {
                    int nx = x + direction.getStepX();
                    int nz = z + direction.getStepZ();
                    if (!area.contains(nx, nz)) {
                        continue;
                    }
                    move(i, nx, y, nz, headRoom, canClimb);
                }
            }
        }

        /**
         * The move from a cell to the column next to it: the first cell up, on the same level, or down. A step up
         * needs room above the head. From shallow water, there is no step up.
         */
        private void move(int from, int x, int y, int z, boolean headRoom, boolean canClimb) {
            if (headRoom && canClimb && isSolid(x, y, z) && kind(x, y + 1, z) != NONE) {
                link(from, BlockPos.asLong(x, y + 1, z), true);
                return;
            }
            if (kind(x, y, z) != NONE) {
                link(from, BlockPos.asLong(x, y, z), true);
                return;
            }
            if (!isFree(x, y, z) || !isFree(x, y + 1, z) || isWater(x, y, z)) {
                return;
            }
            for (int down = 1; y - down >= minY; down++) {
                if (kind(x, y - down, z) != NONE) {
                    link(from, BlockPos.asLong(x, y - down, z), down <= WALK_DOWN);
                    return;
                }
                if (!isFree(x, y - down, z) || isLava(x, y - down, z)) {
                    return;
                }
            }
        }

        private void link(int from, long cell, boolean walk) {
            int to = index.get(cell);
            if (to < 0) {
                to = add(cell);
            }
            moveFrom.add(from);
            moveTo.add(to);
            moveWalk.add(walk ? 1 : 0);
        }

        /**
         * The cells with a walk to a seed. With the dry rule, a ground cell that a villager gets to on the ground needs
         * a walk on ground cells only (see the rules of the class).
         */
        boolean[] walksOut(IntArrayList seeds) {
            boolean[] water = new boolean[cells.size()];
            boolean[] all = walksBack(seeds, water);
            if (!dry) {
                return all;
            }
            for (int i = 0; i < water.length; i++) {
                long cell = cells.getLong(i);
                water[i] = kind(BlockPos.getX(cell), BlockPos.getY(cell), BlockPos.getZ(cell)) == WATER;
            }
            boolean[] dryOut = walksBack(seeds, water);
            boolean[] onGround = reachOnGround(seeds, water);
            for (int i = 0; i < water.length; i++) {
                if (onGround[i]) {
                    all[i] = dryOut[i];
                }
            }
            return all;
        }

        /** The ground cells that a chain of moves from a ground seed gets to on ground cells only. */
        private boolean[] reachOnGround(IntArrayList seeds, boolean[] water) {
            int count = cells.size();
            int[] start = new int[count + 1];
            for (int m = 0; m < moveFrom.size(); m++) {
                start[moveFrom.getInt(m) + 1]++;
            }
            for (int i = 0; i < count; i++) {
                start[i + 1] += start[i];
            }
            int[] fill = start.clone();
            int[] next = new int[start[count]];
            for (int m = 0; m < moveFrom.size(); m++) {
                next[fill[moveFrom.getInt(m)]++] = moveTo.getInt(m);
            }
            boolean[] reached = new boolean[count];
            IntArrayFIFOQueue queue = new IntArrayFIFOQueue();
            for (int seed : seeds) {
                if (!water[seed]) {
                    reached[seed] = true;
                    queue.enqueue(seed);
                }
            }
            while (!queue.isEmpty()) {
                int cell = queue.dequeueInt();
                for (int k = start[cell]; k < start[cell + 1]; k++) {
                    if (!reached[next[k]] && !water[next[k]]) {
                        reached[next[k]] = true;
                        queue.enqueue(next[k]);
                    }
                }
            }
            return reached;
        }

        /**
         * The cells with a walk to a seed: a search back from the seeds on the walks. A walk from a ground cell into a
         * water cell does not count.
         *
         * @param water the water cells, or no cell for all the walks
         */
        private boolean[] walksBack(IntArrayList seeds, boolean[] water) {
            int count = cells.size();
            int[] start = new int[count + 1];
            for (int m = 0; m < moveTo.size(); m++) {
                if (moveWalk.getInt(m) == 1) {
                    start[moveTo.getInt(m) + 1]++;
                }
            }
            for (int i = 0; i < count; i++) {
                start[i + 1] += start[i];
            }
            int[] fill = start.clone();
            int[] back = new int[start[count]];
            for (int m = 0; m < moveTo.size(); m++) {
                if (moveWalk.getInt(m) == 1) {
                    back[fill[moveTo.getInt(m)]++] = moveFrom.getInt(m);
                }
            }
            boolean[] out = new boolean[count];
            IntArrayFIFOQueue queue = new IntArrayFIFOQueue();
            for (int seed : seeds) {
                out[seed] = true;
                queue.enqueue(seed);
            }
            while (!queue.isEmpty()) {
                int cell = queue.dequeueInt();
                for (int k = start[cell]; k < start[cell + 1]; k++) {
                    if (!out[back[k]] && !(water[cell] && !water[back[k]])) {
                        out[back[k]] = true;
                        queue.enqueue(back[k]);
                    }
                }
            }
            return out;
        }

        /** The moves from a cell with a walk out to a trap cell. */
        List<Entry> entries(boolean[] walksOut) {
            List<Entry> entries = new ArrayList<>();
            for (int m = 0; m < moveTo.size(); m++) {
                if (walksOut[moveFrom.getInt(m)] && !walksOut[moveTo.getInt(m)]) {
                    entries.add(new Entry(BlockPos.of(cells.getLong(moveFrom.getInt(m))),
                            BlockPos.of(cells.getLong(moveTo.getInt(m)))));
                }
            }
            return entries;
        }

        /** The water cells of the reach with flowing water. */
        List<BlockPos> currents() {
            List<BlockPos> currents = new ArrayList<>();
            for (int i = 0; i < cells.size(); i++) {
                long cell = cells.getLong(i);
                int x = BlockPos.getX(cell);
                int y = BlockPos.getY(cell);
                int z = BlockPos.getZ(cell);
                if (kind(x, y, z) == WATER && !state(x, y, z).getFluidState().isSource()) {
                    currents.add(BlockPos.of(cell));
                }
            }
            return currents;
        }

        /** The free blocks of the ground cells of the reach (feet and head) with water next to them or above them. */
        List<BlockPos> leaks() {
            List<BlockPos> leaks = new ArrayList<>();
            for (int i = 0; i < cells.size(); i++) {
                long cell = cells.getLong(i);
                int x = BlockPos.getX(cell);
                int y = BlockPos.getY(cell);
                int z = BlockPos.getZ(cell);
                if (kind(x, y, z) != GROUND) {
                    continue;
                }
                for (int dy = 0; dy <= 1; dy++) {
                    boolean wet = dy == 1 && isWater(x, y + 2, z);
                    for (Direction direction : Direction.Plane.HORIZONTAL) {
                        wet = wet || isWater(x + direction.getStepX(), y + dy, z + direction.getStepZ());
                    }
                    if (wet) {
                        leaks.add(new BlockPos(x, y + dy, z));
                    }
                }
            }
            return leaks;
        }

        /**
         * The groups of the trap cells: the cells with no walk out that a move links. The largest group comes first.
         *
         * @param walksOut the cells with a walk out
         * @param groupOf  receives the index of the group of each trap cell
         * @return the groups
         */
        List<Trap> groups(boolean[] walksOut, Long2IntMap groupOf) {
            int count = cells.size();
            int[] parent = new int[count];
            for (int i = 0; i < count; i++) {
                parent[i] = i;
            }
            for (int m = 0; m < moveTo.size(); m++) {
                int a = moveFrom.getInt(m);
                int b = moveTo.getInt(m);
                if (!walksOut[a] && !walksOut[b]) {
                    parent[root(parent, a)] = root(parent, b);
                }
            }
            Long2IntOpenHashMap groupOfRoot = new Long2IntOpenHashMap();
            groupOfRoot.defaultReturnValue(-1);
            int[] groupOfCell = new int[count];
            List<int[]> sizes = new ArrayList<>();
            List<int[]> boxes = new ArrayList<>();
            List<BlockPos> samples = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                if (walksOut[i]) {
                    continue;
                }
                int root = root(parent, i);
                BlockPos pos = BlockPos.of(cells.getLong(i));
                int group = groupOfRoot.get(root);
                if (group < 0) {
                    group = sizes.size();
                    groupOfRoot.put(root, group);
                    sizes.add(new int[2]);
                    boxes.add(new int[] {pos.getX(), pos.getY(), pos.getZ(), pos.getX(), pos.getY(), pos.getZ()});
                    samples.add(pos);
                }
                groupOfCell[i] = group;
                sizes.get(group)[0]++;
                if (kind(pos.getX(), pos.getY(), pos.getZ()) == WATER) {
                    sizes.get(group)[1]++;
                }
                int[] box = boxes.get(group);
                box[0] = Math.min(box[0], pos.getX());
                box[1] = Math.min(box[1], pos.getY());
                box[2] = Math.min(box[2], pos.getZ());
                box[3] = Math.max(box[3], pos.getX());
                box[4] = Math.max(box[4], pos.getY());
                box[5] = Math.max(box[5], pos.getZ());
                if (pos.getY() < samples.get(group).getY()) {
                    samples.set(group, pos);
                }
            }
            Integer[] order = new Integer[sizes.size()];
            for (int g = 0; g < order.length; g++) {
                order[g] = g;
            }
            Arrays.sort(order, Comparator.comparingInt((Integer g) -> sizes.get(g)[0]).reversed());
            int[] rank = new int[order.length];
            List<Trap> traps = new ArrayList<>();
            for (int r = 0; r < order.length; r++) {
                int g = order[r];
                rank[g] = r;
                int[] box = boxes.get(g);
                traps.add(new Trap(samples.get(g), sizes.get(g)[0], sizes.get(g)[1],
                        new BoundingBox(box[0], box[1], box[2], box[3], box[4], box[5])));
            }
            for (int i = 0; i < count; i++) {
                if (!walksOut[i]) {
                    groupOf.put(cells.getLong(i), rank[groupOfCell[i]]);
                }
            }
            return traps;
        }

        private static int root(int[] parent, int i) {
            int root = i;
            while (parent[root] != root) {
                root = parent[root];
            }
            while (parent[i] != root) {
                int next = parent[i];
                parent[i] = root;
                i = next;
            }
            return root;
        }

        /** The kind of the cell at a position: none, ground or water. */
        byte kind(int x, int y, int z) {
            if ((!zones.isEmpty() && zones.contains(x, y, z)) || !isFree(x, y + 1, z) || isWater(x, y + 1, z)
                    || isLava(x, y + 1, z)) {
                return NONE;
            }
            BlockState feet = state(x, y, z);
            if (!isFree(feet, x, y, z) || feet.getFluidState().is(FluidTags.LAVA)) {
                return NONE;
            }
            if (feet.getFluidState().is(FluidTags.WATER)) {
                return WATER;
            }
            BlockState floor = state(x, y - 1, z);
            if (floor.getCollisionShape(level, cursor.set(x, y - 1, z)).isEmpty() || floor.is(BlockTags.WALLS)
                    || floor.is(BlockTags.FENCES) || floor.getBlock() instanceof FenceGateBlock
                    || floor.getBlock() instanceof DoorBlock) {
                return NONE;
            }
            return GROUND;
        }

        /** True for water that is deep enough to float over a bank, or low enough for a jump. */
        private boolean climbWater(int x, int y, int z) {
            FluidState fluid = state(x, y, z).getFluidState();
            if (!fluid.is(FluidTags.WATER)) {
                return false;
            }
            float height = fluid.getHeight(level, cursor.set(x, y, z));
            return height >= CLIMB_WATER || height <= JUMP_WATER;
        }

        private boolean isFree(int x, int y, int z) {
            return isFree(state(x, y, z), x, y, z);
        }

        private boolean isFree(BlockState state, int x, int y, int z) {
            if (state.getBlock() instanceof DoorBlock) {
                return state.is(BlockTags.WOODEN_DOORS);
            }
            if (state.getBlock() instanceof FenceGateBlock) {
                return state.getCollisionShape(level, cursor.set(x, y, z)).isEmpty()
                        || gates.opens(new BlockPos(x, y, z));
            }
            return state.is(BlockTags.CLIMBABLE) || state.getCollisionShape(level, cursor.set(x, y, z)).isEmpty();
        }

        private boolean isSolid(int x, int y, int z) {
            return !state(x, y, z).getCollisionShape(level, cursor.set(x, y, z)).isEmpty();
        }

        private boolean isWater(int x, int y, int z) {
            return state(x, y, z).getFluidState().is(FluidTags.WATER);
        }

        private boolean isLava(int x, int y, int z) {
            return state(x, y, z).getFluidState().is(FluidTags.LAVA);
        }

        private BlockState state(int x, int y, int z) {
            return level.getBlockState(cursor.set(x, y, z));
        }
    }
}
