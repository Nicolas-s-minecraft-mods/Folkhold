package io.github.nicolasgoyon.folkhold.world.village;

import it.unimi.dsi.fastutil.longs.Long2IntMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

/**
 * The parts of the wall of a village where the villagers of the village do not walk (see {@link FolkNavigation}):
 * the towers above their ground floor, and the tops of the palisade columns. The units of the garrison are not
 * villagers: they walk on the towers.
 *
 * <ul>
 *   <li>A tower is a template piece of the reference with the name {@value #TOWER} (see
 *       {@link VillageReference.Piece}). Its zone is the part of the box of the template from {@value #ABOVE_ORIGIN}
 *       blocks above the origin of the template, in the columns where the template has a block at these levels: the
 *       stair, the platform and the roof. A block of air counts, and a block with no collision shape, for example a
 *       torch, does not count. The ground floor of the tower is 1 block above the origin. It is not a part
 *       of the zone: a villager walks along the foot of the stair and into the room of the tower. The template has no
 *       block in the columns of its box next to the stair: the terrain stays there. These columns are not a part of
 *       the zone. A villager walks there, and it jumps up a step of 1 block out of a low place next to the stair.</li>
 *   <li>A palisade column is a column of a segment of the palisade (see {@link VillageReference.Palisade}). Its zone
 *       starts {@value #ABOVE_ORIGIN} blocks above its base: on the first log. A gap in the palisade, with no log
 *       above the base, is not a part of the zone.</li>
 *   <li>A position is in a zone when the feet of a villager at this position are in it.</li>
 *   <li>A village with a free outline also gives the ground in each of its closed walls (see
 *       {@link VillageGround}).</li>
 * </ul>
 */
public final class WallZones {
    /** The name of the template of a tower, the last part of its id. */
    public static final String TOWER = "tower";
    /** The zone of a tower or of a column starts this number of blocks above its origin or its base. */
    public static final int ABOVE_ORIGIN = 2;
    /** No zone: a village with no tower and no palisade. */
    public static final WallZones NONE = new WallZones(List.of(), List.of(), new Long2IntOpenHashMap(), List.of());

    private final List<BoundingBox> towers;
    /** The columns of each tower with a block of the template in the zone (see {@link ChunkPos#pack(int, int)}). */
    private final List<LongSet> towerColumns;
    /** The lowest Y of the zone of each palisade column, for each column (see {@link ChunkPos#pack(int, int)}). */
    private final Long2IntMap columns;
    private final List<VillageGround> grounds;

    private WallZones(List<BoundingBox> towers, List<LongSet> towerColumns, Long2IntMap columns,
            List<VillageGround> grounds) {
        this.towers = List.copyOf(towers);
        this.towerColumns = List.copyOf(towerColumns);
        this.columns = columns;
        this.grounds = List.copyOf(grounds);
    }

    /**
     * The zones of the wall of a village.
     *
     * @param templates the templates of the level
     * @param reference the reference of the village
     * @return the zones
     */
    public static WallZones of(StructureTemplateManager templates, VillageReference reference) {
        List<BoundingBox> towers = new ArrayList<>();
        List<LongSet> towerColumns = new ArrayList<>();
        for (VillageReference.Piece piece : reference.pieces()) {
            if (!isTower(piece.template())) {
                continue;
            }
            Optional<StructureTemplate> template = templates.get(piece.template());
            if (template.isEmpty()) {
                continue;
            }
            StructurePlaceSettings settings = new StructurePlaceSettings().setRotation(piece.rotation());
            BoundingBox box = template.get().getBoundingBox(settings, piece.origin());
            int bottom = piece.origin().getY() + ABOVE_ORIGIN;
            if (bottom <= box.maxY()) {
                towers.add(new BoundingBox(box.minX(), bottom, box.minZ(), box.maxX(), box.maxY(), box.maxZ()));
                towerColumns.add(blockColumns(template.get(), settings, piece.origin()));
            }
        }
        Long2IntMap columns = new Long2IntOpenHashMap();
        columns.defaultReturnValue(Integer.MAX_VALUE);
        for (VillageReference.Palisade palisade : reference.palisades()) {
            List<Integer> bases = palisade.bases();
            for (int i = 0; i < bases.size(); i++) {
                long key = ChunkPos.pack(palisade.start().getX() + palisade.stepX() * i,
                        palisade.start().getZ() + palisade.stepZ() * i);
                columns.put(key, Math.min(columns.get(key), bases.get(i) + ABOVE_ORIGIN));
            }
        }
        return new WallZones(towers, towerColumns, columns, reference.grounds());
    }

    /**
     * The columns of a placed template with a block from {@value #ABOVE_ORIGIN} blocks above its origin. A block of
     * air of the template counts. A block with no collision shape, for example a torch on the wall of the tower, does
     * not count. A position with no block (a structure void) does not count: the terrain stays there.
     *
     * @param template the template
     * @param settings the settings of the placement
     * @param origin   the origin of the placement
     * @return the columns (see {@link ChunkPos#pack(int, int)})
     */
    private static LongSet blockColumns(StructureTemplate template, StructurePlaceSettings settings, BlockPos origin) {
        LongSet found = new LongOpenHashSet();
        CompoundTag saved = template.save(new CompoundTag());
        ListTag palette = saved.contains("palette") ? saved.getListOrEmpty("palette")
                : saved.getListOrEmpty("palettes").getListOrEmpty(0);
        List<Boolean> counts = new ArrayList<>();
        for (int i = 0; i < palette.size(); i++) {
            BlockState state = NbtUtils.readBlockState(BuiltInRegistries.BLOCK, palette.getCompoundOrEmpty(i));
            counts.add(state.isAir() || !state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty());
        }
        ListTag blocks = saved.getListOrEmpty("blocks");
        for (int i = 0; i < blocks.size(); i++) {
            CompoundTag block = blocks.getCompoundOrEmpty(i);
            ListTag pos = block.getListOrEmpty("pos");
            int state = block.getIntOr("state", 0);
            if (pos.getIntOr(1, 0) < ABOVE_ORIGIN || state >= counts.size() || !counts.get(state)) {
                continue;
            }
            BlockPos placed = StructureTemplate.calculateRelativePosition(settings,
                    new BlockPos(pos.getIntOr(0, 0), pos.getIntOr(1, 0), pos.getIntOr(2, 0))).offset(origin);
            found.add(ChunkPos.pack(placed.getX(), placed.getZ()));
        }
        return found;
    }

    /**
     * True if a template is a tower of the wall: the last part of its id is {@value #TOWER}.
     *
     * @param template the id of the template
     * @return true for a tower
     */
    public static boolean isTower(Identifier template) {
        String path = template.getPath();
        return path.equals(TOWER) || path.endsWith("/" + TOWER);
    }

    /**
     * True if the feet of a villager at a position are in a zone of the wall: on a palisade column or in a tower.
     *
     * @param x the X of the position
     * @param y the Y of the position
     * @param z the Z of the position
     * @return true in a zone
     */
    public boolean contains(int x, int y, int z) {
        return onColumn(x, y, z) || inTower(x, y, z);
    }

    /**
     * True if the feet of a villager at a position are on the top of a palisade column.
     *
     * @param x the X of the position
     * @param y the Y of the position
     * @param z the Z of the position
     * @return true on a column
     */
    public boolean onColumn(int x, int y, int z) {
        return y >= columns.get(ChunkPos.pack(x, z));
    }

    /**
     * True if the feet of a villager at a position are in a tower, above its ground floor, in a column with a block of
     * the template.
     *
     * @param x the X of the position
     * @param y the Y of the position
     * @param z the Z of the position
     * @return true in a tower
     */
    public boolean inTower(int x, int y, int z) {
        for (int i = 0; i < towers.size(); i++) {
            if (towers.get(i).isInside(x, y, z) && towerColumns.get(i).contains(ChunkPos.pack(x, z))) {
                return true;
            }
        }
        return false;
    }

    /**
     * True if the feet of a villager at a position are in a zone of the wall.
     *
     * @param pos the position
     * @return true in a zone
     */
    public boolean contains(BlockPos pos) {
        return contains(pos.getX(), pos.getY(), pos.getZ());
    }

    /**
     * The boxes of the zones of the towers: the boxes of the templates above their ground floor. In a box, only the
     * columns with a block of the template are a part of the zone (see {@link #inTower}).
     *
     * @return the boxes
     */
    public List<BoundingBox> towers() {
        return towers;
    }

    /**
     * True if a column of the palisade or a tower of the wall stands at a horizontal position.
     *
     * @param x the X of the position
     * @param z the Z of the position
     * @return true on the wall
     */
    public boolean isWall(int x, int z) {
        if (columns.containsKey(ChunkPos.pack(x, z))) {
            return true;
        }
        for (BoundingBox tower : towers) {
            if (x >= tower.minX() && x <= tower.maxX() && z >= tower.minZ() && z <= tower.maxZ()) {
                return true;
            }
        }
        return false;
    }

    /**
     * The ground in each closed wall of a village with a free outline, the inner wall first. Another village has none.
     */
    public List<VillageGround> grounds() {
        return grounds;
    }

    /**
     * The rings of the wall of the village.
     *
     * @param gates the fence gates of the gates of the village (see {@link BlockPos#asLong})
     * @param heart the position of the heart
     * @return the rings
     */
    public WallRings rings(LongSet gates, BlockPos heart) {
        return new WallRings(this::isWall, gates, heart, grounds);
    }

    /** True if the village has no column of the palisade. */
    public boolean hasNoColumn() {
        return columns.isEmpty();
    }

    /** True if the village has no zone. */
    public boolean isEmpty() {
        return towers.isEmpty() && columns.isEmpty();
    }
}
