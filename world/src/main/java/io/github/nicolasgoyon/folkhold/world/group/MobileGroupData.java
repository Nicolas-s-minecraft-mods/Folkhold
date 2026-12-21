package io.github.nicolasgoyon.folkhold.world.group;

import io.github.nicolasgoyon.folkhold.core.data.TagSavedData;
import io.github.nicolasgoyon.folkhold.core.sim.group.GroupKind;
import io.github.nicolasgoyon.folkhold.core.sim.group.GroupMember;
import io.github.nicolasgoyon.folkhold.core.sim.group.GroupState;
import io.github.nicolasgoyon.folkhold.core.sim.group.MemberRole;
import io.github.nicolasgoyon.folkhold.core.sim.group.MobileGroup;
import io.github.nicolasgoyon.folkhold.core.sim.group.MobileGroups;
import io.github.nicolasgoyon.folkhold.core.sim.group.Route;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.config.WorldConfig;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * The mobile groups of a world (caravans, traveling merchants) and the routes between the settlements. Saved in
 * the Overworld data ({@code folkhold_groups.dat}).
 *
 * <ul>
 *   <li>The coarse routes: one for each pair of settlements. The trade uses them to find the partners.</li>
 *   <li>The detailed routes: one for each pair of settlements. A group follows a detailed route (see
 *       {@link CaravanRoutes}).</li>
 * </ul>
 */
public final class MobileGroupData extends SavedData {
    private static final String FILE_ID = "folkhold_groups";
    private static final SavedDataType<MobileGroupData> TYPE =
            TagSavedData.type(FolkholdWorld.MOD_ID, FILE_ID, MobileGroupData::new, MobileGroupData::load, MobileGroupData::save);
    /**
     * The version of the saved format. {@code load} reads the tag of an earlier version (a tag with no version is
     * version 0) and the data saves with the current version. A tag of a later version loads with a warning.
     */
    static final int VERSION = 1;

    private final MobileGroups groups = new MobileGroups();
    private final Map<String, RouteEntry> routes = new HashMap<>();
    private final Map<String, RouteEntry> detailedRoutes = new HashMap<>();

    /**
     * A calculated route between two settlements, or the result "no route".
     *
     * @param fromId the id of the settlement at the start of the route
     * @param toId   the id of the settlement at the end of the route
     * @param fromX  block X of the start settlement at the time of the calculation
     * @param fromZ  block Z of the start settlement at the time of the calculation
     * @param toX    block X of the end settlement at the time of the calculation
     * @param toZ    block Z of the end settlement at the time of the calculation
     * @param route  the route, or an empty value if there is no route
     */
    public record RouteEntry(String fromId, String toId, int fromX, int fromZ, int toX, int toZ,
            Optional<Route> route) {
    }

    private MobileGroupData() {
    }

    public static MobileGroupData get(MinecraftServer server) {
        return TagSavedData.get(server, TYPE);
    }

    /**
     * The groups. Call {@link #setDirty()} after a change.
     *
     * @return the registry
     */
    public MobileGroups groups() {
        return groups;
    }

    /**
     * The calculated route between two settlements, in the two directions.
     *
     * @param firstId  the id of one settlement
     * @param secondId the id of the other settlement
     * @return the entry, or null if the route was not calculated
     */
    public RouteEntry routeEntry(String firstId, String secondId) {
        return routes.get(Route.pairKey(firstId, secondId));
    }

    /**
     * Records a calculated route.
     *
     * @param entry the entry
     */
    public void putRoute(RouteEntry entry) {
        routes.put(Route.pairKey(entry.fromId(), entry.toId()), entry);
        setDirty();
    }

    /**
     * The calculated detailed route between two settlements, in the two directions.
     *
     * @param firstId  the id of one settlement
     * @param secondId the id of the other settlement
     * @return the entry, or null if the detailed route was not calculated
     */
    public RouteEntry detailedRouteEntry(String firstId, String secondId) {
        return detailedRoutes.get(Route.pairKey(firstId, secondId));
    }

    /**
     * Records a calculated detailed route.
     *
     * @param entry the entry
     */
    public void putDetailedRoute(RouteEntry entry) {
        detailedRoutes.put(Route.pairKey(entry.fromId(), entry.toId()), entry);
        setDirty();
    }

    /**
     * Forgets the coarse route and the detailed route between two settlements: the simulation and the groups ask
     * for them again.
     *
     * @param firstId  the id of one settlement
     * @param secondId the id of the other settlement
     * @return true if the data had a route between the two settlements
     */
    public boolean forgetRoute(String firstId, String secondId) {
        String key = Route.pairKey(firstId, secondId);
        boolean coarse = routes.remove(key) != null;
        boolean detailed = detailedRoutes.remove(key) != null;
        boolean forgotten = coarse || detailed;
        if (forgotten) {
            setDirty();
        }
        return forgotten;
    }

    /**
     * Forgets the routes near chunks with changed roads (see {@link RoadNetwork}): the simulation and the groups ask
     * for them again.
     *
     * <ul>
     *   <li>A route is near a chunk when the center of the chunk is at two grid steps of the route or nearer (two
     *       corridor widths for a detailed route).</li>
     *   <li>A result "no route" is near a chunk when the chunk is in the box of the two settlements, with a margin
     *       of half their distance: a new bridge or a new tunnel there can give a route.</li>
     * </ul>
     *
     * @param chunks the keys of the chunks ({@link ChunkPos#toLong()})
     * @return the number of forgotten routes
     */
    public int forgetRoutesNear(Set<Long> chunks) {
        int forgotten = forgetNear(routes, chunks, 2.0 * WorldConfig.ROUTE_STEP.get())
                + forgetNear(detailedRoutes, chunks, 2.0 * WorldConfig.ROUTE_CORRIDOR.get());
        if (forgotten > 0) {
            setDirty();
            FolkholdWorld.LOGGER.debug("Roads changed in {} chunks: {} routes to calculate again", chunks.size(),
                    forgotten);
        }
        return forgotten;
    }

    private static int forgetNear(Map<String, RouteEntry> entries, Set<Long> chunks, double margin) {
        int before = entries.size();
        entries.values().removeIf(entry -> chunks.stream().anyMatch(chunk -> isNear(entry,
                ChunkPos.getX(chunk) * 16 + 8, ChunkPos.getZ(chunk) * 16 + 8, margin)));
        return before - entries.size();
    }

    private static boolean isNear(RouteEntry entry, int x, int z, double margin) {
        if (entry.route().isPresent()) {
            return entry.route().get().distanceTo(x, z) <= margin + 12.0;
        }
        double extra = Math.max(margin, Math.hypot(entry.toX() - entry.fromX(), entry.toZ() - entry.fromZ()) / 2.0);
        return x >= Math.min(entry.fromX(), entry.toX()) - extra && x <= Math.max(entry.fromX(), entry.toX()) + extra
                && z >= Math.min(entry.fromZ(), entry.toZ()) - extra
                && z <= Math.max(entry.fromZ(), entry.toZ()) + extra;
    }

    /**
     * Replaces the id of a settlement in the groups, the routes and the detailed routes.
     *
     * @param oldId the current id of the settlement
     * @param newId the new id
     */
    public void renameSettlement(String oldId, String newId) {
        groups.renameSettlement(oldId, newId);
        renameSettlement(routes, oldId, newId);
        renameSettlement(detailedRoutes, oldId, newId);
        setDirty();
    }

    private static void renameSettlement(Map<String, RouteEntry> entries, String oldId, String newId) {
        List<RouteEntry> renamed = new ArrayList<>();
        for (RouteEntry entry : entries.values()) {
            if (entry.fromId().equals(oldId) || entry.toId().equals(oldId)) {
                renamed.add(entry);
            }
        }
        for (RouteEntry entry : renamed) {
            entries.remove(Route.pairKey(entry.fromId(), entry.toId()));
            RouteEntry replaced = new RouteEntry(entry.fromId().equals(oldId) ? newId : entry.fromId(),
                    entry.toId().equals(oldId) ? newId : entry.toId(), entry.fromX(), entry.fromZ(), entry.toX(),
                    entry.toZ(), entry.route());
            entries.put(Route.pairKey(replaced.fromId(), replaced.toId()), replaced);
        }
    }

    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("Version", VERSION);
        ListTag list = new ListTag();
        for (MobileGroup group : groups.all()) {
            list.add(saveGroup(group));
        }
        tag.put("Groups", list);
        tag.put("Routes", saveEntries(routes));
        tag.put("DetailedRoutes", saveEntries(detailedRoutes));
        return tag;
    }

    private static ListTag saveEntries(Map<String, RouteEntry> entries) {
        ListTag routeList = new ListTag();
        for (RouteEntry entry : entries.values()) {
            CompoundTag routeTag = new CompoundTag();
            routeTag.putString("From", entry.fromId());
            routeTag.putString("To", entry.toId());
            routeTag.putIntArray("Ends", new int[] {entry.fromX(), entry.fromZ(), entry.toX(), entry.toZ()});
            entry.route().ifPresent(route -> {
                routeTag.putIntArray("Points", savePoints(route));
                routeTag.putByteArray("Surfaces", saveSurfaces(route));
            });
            routeList.add(routeTag);
        }
        return routeList;
    }

    private static void loadEntries(ListTag routeList, Map<String, RouteEntry> entries) {
        for (int i = 0; i < routeList.size(); i++) {
            CompoundTag routeTag = routeList.getCompoundOrEmpty(i);
            int[] ends = routeTag.getIntArray("Ends").orElse(new int[0]);
            if (ends.length != 4) {
                continue;
            }
            Optional<Route> route = routeTag.contains("Points")
                    ? loadRoute(routeTag.getIntArray("Points").orElse(new int[0]), routeTag.getByteArray("Surfaces").orElse(new byte[0]))
                    : Optional.empty();
            RouteEntry entry = new RouteEntry(routeTag.getStringOr("From", ""), routeTag.getStringOr("To", ""), ends[0], ends[1],
                    ends[2], ends[3], route);
            entries.put(Route.pairKey(entry.fromId(), entry.toId()), entry);
        }
    }

    /**
     * Reads the data from a tag. {@link #save(CompoundTag, HolderLookup.Provider)} writes this tag.
     *
     * @param tag        the tag
     * @param registries the registries
     * @return the data
     */
    public static MobileGroupData load(CompoundTag tag, HolderLookup.Provider registries) {
        MobileGroupData data = new MobileGroupData();
        int version = tag.getIntOr("Version", 0);
        if (version > VERSION) {
            FolkholdWorld.LOGGER.warn("{} has the format version {}, this version of the mod reads version {}",
                    FILE_ID, version, VERSION);
        }
        ListTag list = tag.getListOrEmpty("Groups");
        for (int i = 0; i < list.size(); i++) {
            MobileGroup group = loadGroup(list.getCompoundOrEmpty(i));
            if (group != null && data.groups.byId(group.id()).isEmpty()) {
                data.groups.add(group);
            }
        }
        loadEntries(tag.getListOrEmpty("Routes"), data.routes);
        loadEntries(tag.getListOrEmpty("DetailedRoutes"), data.detailedRoutes);
        return data;
    }

    /**
     * Writes one group. Other saved data can use it for their own groups (see
     * {@link io.github.nicolasgoyon.folkhold.world.pillager.PillagerData}).
     *
     * @param group the group
     * @return the tag of the group
     */
    public static CompoundTag saveGroup(MobileGroup group) {
        CompoundTag tag = new CompoundTag();
        tag.putString("Id", group.id());
        tag.putString("Kind", group.kind().serializedName());
        tag.putString("Faction", group.factionId());
        tag.putString("Origin", group.originId());
        tag.putString("Destination", group.destinationId());
        tag.putIntArray("Route", savePoints(group.route()));
        tag.putByteArray("RouteSurfaces", saveSurfaces(group.route()));
        tag.putBoolean("RouteReady", group.isRouteReady());
        tag.putDouble("Progress", group.progress());
        tag.putString("State", group.state().serializedName());
        tag.putLong("DepartureTick", group.departureTick());
        tag.putLong("Payment", group.payment());
        CompoundTag cargo = new CompoundTag();
        group.cargo().asMap().forEach(cargo::putInt);
        tag.put("Cargo", cargo);
        ListTag members = new ListTag();
        for (GroupMember member : group.members()) {
            CompoundTag entry = new CompoundTag();
            entry.store("Id", UUIDUtil.CODEC, member.id());
            entry.putString("Role", member.role().serializedName());
            entry.putFloat("Health", member.health());
            members.add(entry);
        }
        tag.put("Members", members);
        return tag;
    }

    /** The points of a route as X, Z pairs. */
    private static int[] savePoints(Route route) {
        List<Route.Point> points = route.points();
        int[] coordinates = new int[points.size() * 2];
        for (int i = 0; i < points.size(); i++) {
            coordinates[i * 2] = points.get(i).x();
            coordinates[i * 2 + 1] = points.get(i).z();
        }
        return coordinates;
    }

    /** The codes of the surfaces of a route, one for each segment. */
    private static byte[] saveSurfaces(Route route) {
        List<Route.Surface> surfaces = route.surfaces();
        byte[] codes = new byte[surfaces.size()];
        for (int i = 0; i < codes.length; i++) {
            codes[i] = (byte) surfaces.get(i).code();
        }
        return codes;
    }

    /**
     * Reads a route from X, Z pairs and the codes of the surfaces. Fewer than 2 points give an empty value. With no
     * code for a segment, the segment is on land.
     */
    private static Optional<Route> loadRoute(int[] coordinates, byte[] codes) {
        List<Route.Point> points = new ArrayList<>();
        for (int i = 0; i + 1 < coordinates.length; i += 2) {
            points.add(new Route.Point(coordinates[i], coordinates[i + 1]));
        }
        if (points.size() < 2) {
            return Optional.empty();
        }
        List<Route.Surface> surfaces = new ArrayList<>();
        for (int i = 0; i < points.size() - 1; i++) {
            surfaces.add(i < codes.length ? Route.Surface.fromCode(codes[i]) : Route.Surface.LAND);
        }
        return Optional.of(new Route(points, surfaces));
    }

    /**
     * Reads one group. A group with an invalid route or an unknown kind gives null. A group with an unknown state
     * travels. A member with an unknown role is not in the group.
     *
     * @param tag the tag of the group (see {@link #saveGroup})
     * @return the group, or null
     */
    @Nullable
    public static MobileGroup loadGroup(CompoundTag tag) {
        Optional<Route> route = loadRoute(tag.getIntArray("Route").orElse(new int[0]), tag.getByteArray("RouteSurfaces").orElse(new byte[0]));
        if (route.isEmpty()) {
            return null;
        }
        Optional<GroupKind> kind = GroupKind.fromSerializedName(tag.getStringOr("Kind", ""));
        if (kind.isEmpty()) {
            FolkholdWorld.LOGGER.warn("Unknown kind '{}' for the group {}: the group is dropped",
                    tag.getStringOr("Kind", ""), tag.getStringOr("Id", ""));
            return null;
        }
        MobileGroup group = new MobileGroup(tag.getStringOr("Id", ""), kind.get(), tag.getStringOr("Faction", ""),
                tag.getStringOr("Origin", ""), tag.getStringOr("Destination", ""), route.get());
        group.setProgress(tag.getDoubleOr("Progress", 0.0));
        group.setState(GroupState.fromSerializedName(tag.getStringOr("State", "")).orElseGet(() -> {
            FolkholdWorld.LOGGER.warn("Unknown state '{}' for the group {}: the group travels",
                    tag.getStringOr("State", ""), group.id());
            return GroupState.TRAVELING;
        }));
        group.setDepartureTick(tag.getLongOr("DepartureTick", 0L));
        group.setPayment(tag.getLongOr("Payment", 0L));
        group.setRouteReady(!tag.contains("RouteReady") || tag.getBooleanOr("RouteReady", false));
        CompoundTag cargo = tag.getCompoundOrEmpty("Cargo");
        for (String item : cargo.keySet()) {
            group.cargo().set(item, cargo.getIntOr(item, 0));
        }
        ListTag members = tag.getListOrEmpty("Members");
        for (int i = 0; i < members.size(); i++) {
            CompoundTag entry = members.getCompoundOrEmpty(i);
            Optional<MemberRole> role = MemberRole.fromSerializedName(entry.getStringOr("Role", ""));
            if (role.isEmpty()) {
                FolkholdWorld.LOGGER.warn("Unknown role '{}' in the group {}: the member is dropped",
                        entry.getStringOr("Role", ""), group.id());
                continue;
            }
            if (entry.read("Id", UUIDUtil.CODEC).isPresent() && group.member(entry.read("Id", UUIDUtil.CODEC).orElseThrow()).isEmpty()) {
                group.addMember(new GroupMember(entry.read("Id", UUIDUtil.CODEC).orElseThrow(), role.get(), entry.getFloatOr("Health", 0.0F)));
            }
        }
        return group;
    }
}
