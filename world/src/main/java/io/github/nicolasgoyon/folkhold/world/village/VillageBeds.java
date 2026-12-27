package io.github.nicolasgoyon.folkhold.world.village;

import io.github.nicolasgoyon.folkhold.blocks.block.JobSignBlock;
import io.github.nicolasgoyon.folkhold.core.sim.economy.JobPosts;
import io.github.nicolasgoyon.folkhold.core.sim.settlement.Settlement;
import io.github.nicolasgoyon.folkhold.core.sim.village.PlanVersion;
import io.github.nicolasgoyon.folkhold.core.sim.village.VillagePlaces;
import io.github.nicolasgoyon.folkhold.world.block.VillageHeartBlockEntity;
import io.github.nicolasgoyon.folkhold.world.config.WorldConfig;
import io.github.nicolasgoyon.folkhold.world.construction.GhostPlacement;
import io.github.nicolasgoyon.folkhold.world.level.ReadyChunks;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingCatalogue;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingFiles;
import io.github.nicolasgoyon.folkhold.world.village.structure.VillagePlanVersion;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;

/**
 * The beds of the homes of a village: they give the places of the inhabitants (see {@link VillagePlaces}).
 *
 * <ul>
 *   <li>The scan of the heart finds the beds of the village (see {@link VillageLayout#beds()}): the beds of the
 *       structure and the beds that a player places.</li>
 *   <li>The beds of a garrison building are for the units of the garrison: they give no place, and no inhabitant
 *       sleeps in them. A garrison building is a template piece of the village structure with the type
 *       {@value #GARRISON_TYPE} in its building file (see {@link #isGarrison}), also a catalogue barracks with another
 *       name, for example {@code barracks_yard}. The units have no bed.</li>
 *   <li>Each inhabitant needs a place, also the builders and the handymen (see {@link #staff()}): they sleep in the
 *       home beds that the households do not use (see {@link VillageHomes}).</li>
 *   <li>A home is a building with 1 home bed or more: a template piece of the village structure, or the box of a
 *       construction site of the builders. A job sign in a home makes a job post (see {@link #posts}).</li>
 *   <li>A bed or a job sign that a player places or breaks in a village starts a new scan of the village.</li>
 * </ul>
 */
public final class VillageBeds {
    /** The building type of a garrison building in its building file (see {@link BuildingFiles#TYPES}). */
    public static final String GARRISON_TYPE = "barracks";
    /**
     * The plan of a version before {@link PlanVersion#GARRISON_KIND} takes a template with a name that ends with this
     * text as a garrison building (see {@link #planGarrison()}).
     */
    public static final String GARRISON_NAME_SUFFIX = "barracks";
    /** The beds of a cottage: the home of each style. */
    public static final int HOME_BEDS = 3;
    /** A home has 1 job post at most for each group of this number of home beds: the beds of one storey. */
    public static final int POST_BEDS = 2;

    private VillageBeds() {
    }

    /**
     * True if a template is a garrison building: the building file of the template has the type
     * {@value #GARRISON_TYPE} (see {@link BuildingCatalogue#typeOfTemplate}). The name of the template has no effect.
     *
     * @param template the id of the template
     */
    public static boolean isGarrison(Identifier template) {
        return BuildingCatalogue.typeOfTemplate(template).filter(GARRISON_TYPE::equals).isPresent();
    }

    /**
     * The test of a garrison building for the home beds of the plan of the current world: {@link #isGarrison} from
     * the plan version {@link PlanVersion#GARRISON_KIND}, else a template with a name that ends with
     * {@link #GARRISON_NAME_SUFFIX}. Thus the plan of an older world does not change.
     */
    public static Predicate<Identifier> planGarrison() {
        return VillagePlanVersion.atLeast(PlanVersion.GARRISON_KIND) ? VillageBeds::isGarrison
                : template -> template.getPath().endsWith(GARRISON_NAME_SUFFIX);
    }

    /**
     * The number of beds of the homes of a village: the beds that are not in a garrison building.
     *
     * @param level     the level
     * @param beds      the head part of each bed of the village
     * @param reference the reference of the village structure, or null for a village with no structure
     * @return the number of beds
     */
    public static int homeBeds(ServerLevel level, List<BlockPos> beds, @Nullable VillageReference reference) {
        List<BoundingBox> garrison = reference == null ? List.of() : garrisonBuildings(level, reference);
        return (int) beds.stream().filter(bed -> garrison.stream().noneMatch(box -> box.isInside(bed))).count();
    }

    /**
     * The boxes of the garrison buildings of a village structure.
     *
     * @param level     the level
     * @param reference the reference of the village structure
     * @return the boxes
     */
    public static List<BoundingBox> garrisonBuildings(ServerLevel level, VillageReference reference) {
        List<BoundingBox> boxes = new ArrayList<>();
        for (VillageReference.Piece piece : reference.pieces()) {
            if (isGarrison(piece.template())) {
                level.getStructureManager().get(piece.template()).ifPresent(template -> boxes.add(
                        GhostPlacement.box(template.getSize(), piece.rotation(), Mirror.NONE, piece.origin())));
            }
        }
        return boxes;
    }

    /**
     * The job posts of a village (see {@link JobPosts}), in the scan order. The building of a job sign is the template
     * piece of the village structure that holds the sign (not a garrison building), else the box of a construction
     * site of the builders that holds it. The building is a home when it holds 1 home bed or more. A home has 1 post
     * for each {@link #POST_BEDS} home beds at most, and 1 post at least when it has a job sign: the job signs with a
     * job come first, then the job signs with no job, in the scan order. The posts of a home share its beds (see
     * {@link JobPosts#shareBeds}): the lowest job sign gets the lowest beds. A job sign with no job in a home is a post
     * with an empty job id: the heart chooses its job (see {@link VillageHeartBlockEntity#renewJobPosts}). A job sign in no building, or in a building with no home bed (for
     * example a forge), is not a post.
     *
     * @param level     the level
     * @param heart     the position of the village heart
     * @param signs     the job signs of the village, in the scan order
     * @param beds      the head part of each bed of the village
     * @param reference the reference of the village structure
     * @return the posts
     */
    public static List<JobPosts.Post> posts(ServerLevel level, BlockPos heart, List<VillageLayout.JobSign> signs,
            List<BlockPos> beds, VillageReference reference) {
        return homes(level, heart, signs, beds, reference).posts();
    }

    /**
     * The homes of a village: its job posts (see {@link #posts}), the home beds of each post, all its home beds, and
     * the number of homes with no post.
     *
     * @param posts    the posts, in the scan order
     * @param postBeds the home beds of each post, by the position of its job sign
     * @param beds     the head part of each home bed of the village: the beds of the homes with a post and with no
     *                 post, and the beds that are not in a building. The beds of one piece of the village structure
     *                 come one after the other, in the order of the pieces, then the other beds. Each group keeps the
     *                 scan order
     * @param cottages the number of homes with no post: the buildings (pieces of the village structure or boxes of the
     *                 construction sites) with 1 home bed or more and no post. Each piece that is not a garrison
     *                 building and has a home bed and no post counts as one home with no post, also a piece that is not
     *                 a house (for example a plaza piece with a bed). A bed that is not in a building does not count
     */
    public record Homes(List<JobPosts.Post> posts, Map<BlockPos, List<BlockPos>> postBeds, List<BlockPos> beds,
            int cottages) {
        /** No homes: a village with no structure. */
        public static final Homes NONE = new Homes(List.of(), Map.of(), List.of(), 0);

        /**
         * The home beds of a post.
         *
         * @param post the post
         * @return the beds, or an empty list for a post that is not in these homes
         */
        public List<BlockPos> bedsOf(JobPosts.Post post) {
            return postBeds.getOrDefault(new BlockPos(post.x(), post.y(), post.z()), List.of());
        }
    }

    /**
     * The homes of a village (see {@link #posts} for the rules of the posts).
     *
     * @param level     the level
     * @param heart     the position of the village heart
     * @param signs     the job signs of the village, in the scan order
     * @param beds      the head part of each bed of the village
     * @param reference the reference of the village structure
     * @return the homes
     */
    public static Homes homes(ServerLevel level, BlockPos heart, List<VillageLayout.JobSign> signs,
            List<BlockPos> beds, VillageReference reference) {
        List<BoundingBox> pieces = new ArrayList<>();
        for (VillageReference.Piece piece : reference.pieces()) {
            if (!isGarrison(piece.template())) {
                level.getStructureManager().get(piece.template()).ifPresent(template -> pieces.add(
                        GhostPlacement.box(template.getSize(), piece.rotation(), Mirror.NONE, piece.origin())));
            }
        }
        List<BoundingBox> garrison = garrisonBuildings(level, reference);
        // The beds of one building come one after the other: a household fills one home before the next home.
        List<BlockPos> homeBeds = beds.stream()
                .filter(bed -> garrison.stream().noneMatch(other -> other.isInside(bed)))
                .sorted(Comparator.comparingInt(bed -> buildingIndex(pieces, bed))).toList();
        VillageRepairData repairs = VillageRepairData.get(level);
        Map<BoundingBox, List<VillageLayout.JobSign>> homeSigns = new LinkedHashMap<>();
        for (VillageLayout.JobSign sign : signs) {
            pieces.stream().filter(box -> box.isInside(sign.pos())).findFirst()
                    .or(() -> repairs.constructionAt(heart, sign.pos()))
                    .ifPresent(box -> homeSigns.computeIfAbsent(box, key -> new ArrayList<>()).add(sign));
        }
        List<BoundingBox> homes = new ArrayList<>();
        List<JobPosts.Post> posts = new ArrayList<>();
        Map<BlockPos, List<BlockPos>> postBeds = new HashMap<>();
        homeSigns.forEach((box, inBuilding) -> {
            List<BlockPos> inHome = homeBeds.stream().filter(box::isInside)
                    .sorted(Comparator.comparingInt(BlockPos::getY)).toList();
            if (inHome.isEmpty()) {
                return;
            }
            homes.add(box);
            // The job signs with a job come first when the home has more job signs than posts.
            List<VillageLayout.JobSign> homePosts = inBuilding.stream()
                    .sorted(Comparator.comparing(sign -> sign.jobId().isEmpty()))
                    .limit(Math.max(1, inHome.size() / POST_BEDS))
                    .sorted(Comparator.comparingInt(sign -> sign.pos().getY())).toList();
            List<Integer> shares = JobPosts.shareBeds(inHome.size(), homePosts.size());
            int first = 0;
            for (int i = 0; i < homePosts.size(); i++) {
                BlockPos pos = homePosts.get(i).pos();
                List<BlockPos> bedsOfPost = List.copyOf(inHome.subList(first, first + shares.get(i)));
                first += shares.get(i);
                posts.add(new JobPosts.Post(homePosts.get(i).jobId(), pos.getX(), pos.getY(), pos.getZ(),
                        bedsOfPost.size()));
                postBeds.put(pos.immutable(), bedsOfPost);
            }
        });
        posts.sort(Comparator.comparingInt(post -> signIndex(signs, post)));
        int cottages = (int) homeBeds.stream()
                .filter(bed -> homes.stream().noneMatch(box -> box.isInside(bed)))
                .map(bed -> pieces.stream().filter(box -> box.isInside(bed)).findFirst()
                        .or(() -> repairs.constructionAt(heart, bed)))
                .flatMap(Optional::stream)
                .distinct()
                .count();
        return new Homes(List.copyOf(posts), Map.copyOf(postBeds), homeBeds, cottages);
    }

    /** The index of the first piece that holds a bed, or the number of pieces for a bed in no piece. */
    private static int buildingIndex(List<BoundingBox> pieces, BlockPos bed) {
        for (int i = 0; i < pieces.size(); i++) {
            if (pieces.get(i).isInside(bed)) {
                return i;
            }
        }
        return pieces.size();
    }

    private static int signIndex(List<VillageLayout.JobSign> signs, JobPosts.Post post) {
        for (int i = 0; i < signs.size(); i++) {
            BlockPos pos = signs.get(i).pos();
            if (pos.getX() == post.x() && pos.getY() == post.y() && pos.getZ() == post.z()) {
                return i;
            }
        }
        return signs.size();
    }

    /** The number of builders and handymen of a village. Each one takes a home bed. */
    public static int staff() {
        return WorldConfig.BUILDERS.get() + WorldConfig.HANDYMEN.get();
    }

    /**
     * The home beds that the plan of a new village of the current world gives: the maximum population of its level,
     * the builders and the handymen included (plan version {@link PlanVersion#FULL_BEDS}). The plan of an older world
     * gives the maximum population minus the builders and the handymen.
     *
     * @param maxPopulation the maximum population of the level
     * @return the home beds, 0 at least
     */
    public static int planBeds(int maxPopulation) {
        return Math.max(0, maxPopulation - planStaff());
    }

    /**
     * The builders and the handymen that the plan of the current world does not give a home bed: 0 from the plan
     * version {@link PlanVersion#FULL_BEDS}, else {@link #staff()}.
     */
    public static int planStaff() {
        return VillagePlanVersion.atLeast(PlanVersion.FULL_BEDS) ? 0 : staff();
    }

    /**
     * The home plots that the plan of the current world adds for the builders and the handymen: one home of
     * {@link #HOME_BEDS} beds for each {@link #HOME_BEDS} of them, rounded up, from the plan version
     * {@link PlanVersion#FULL_BEDS}. Else 0. A village size with a plot target gets these plots in its core.
     */
    public static int staffHomes() {
        return VillagePlanVersion.atLeast(PlanVersion.FULL_BEDS) ? Math.ceilDiv(staff(), HOME_BEDS) : 0;
    }

    /**
     * The places of a settlement (see {@link VillagePlaces#places}).
     *
     * @param settlement the settlement
     * @return the number of places, or {@link VillagePlaces#UNKNOWN} before the first count of the beds
     */
    public static int places(Settlement settlement) {
        return VillagePlaces.places(settlement.beds());
    }

    /** A player places a bed or a job sign: the village of the block scans its blocks again. */
    public static void onBlockPlaced(BlockEvent.EntityPlaceEvent event) {
        if (!event.isCanceled() && event.getLevel() instanceof ServerLevel level) {
            requestScan(level, event.getPos(), event.getPlacedBlock());
        }
    }

    /** A player breaks a bed or a job sign: the village of the block scans its blocks again. */
    public static void onBlockBroken(BreakBlockEvent event) {
        if (!event.isCanceled() && event.getLevel() instanceof ServerLevel level) {
            requestScan(level, event.getPos(), event.getState());
        }
    }

    private static void requestScan(ServerLevel level, BlockPos pos, BlockState state) {
        if (!(state.getBlock() instanceof BedBlock) && !(state.getBlock() instanceof JobSignBlock)) {
            return;
        }
        VillageHearts.findAt(level, pos)
                .filter(heart -> ReadyChunks.isReady(level, heart))
                .ifPresent(heart -> {
                    if (level.getBlockEntity(heart) instanceof VillageHeartBlockEntity village
                            && village.scanArea(level).isInside(pos)) {
                        village.requestScan();
                    }
                });
    }
}
