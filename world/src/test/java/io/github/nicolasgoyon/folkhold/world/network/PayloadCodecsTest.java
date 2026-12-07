package io.github.nicolasgoyon.folkhold.world.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.nicolasgoyon.folkhold.core.sim.territory.TerritoryClaims.Claimant;
import io.github.nicolasgoyon.folkhold.world.network.VillageInfoPayload.Row;
import io.github.nicolasgoyon.folkhold.world.network.VillageInfoPayload.Section;
import io.github.nicolasgoyon.folkhold.world.pillager.PillagerFaction;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.Vec3i;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.network.connection.ConnectionType;
import org.junit.jupiter.api.Test;

/**
 * Round trips of the hand-written stream codecs: a payload written to a buffer and read back is equal to the
 * payload. The components are literal texts: their codec compares them by content.
 */
class PayloadCodecsTest {
    private static <T> T roundTrip(StreamCodec<RegistryFriendlyByteBuf, T> codec, T value) {
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY,
                ConnectionType.NEOFORGE);
        codec.encode(buf, value);
        T read = codec.decode(buf);
        assertEquals(0, buf.readableBytes(), "The codec must read all the bytes that it wrote");
        return read;
    }

    private static Section section() {
        return new Section(Component.literal("Economy"), List.of(
                new Row(Component.literal("Population"), Component.literal("12")),
                Row.bar(Component.literal("Housing"), Component.literal("8 / 10"), 8, 10),
                Row.segments(Component.literal("Garrison"), Component.literal("3"), 3, 5, 1)));
    }

    @Test
    void adminList() {
        AdminListPayload payload = new AdminListPayload(List.of(
                new AdminListPayload.Summary("id-1", "Northam", Component.literal("Ash"), 7,
                        Component.literal("Town"), true, 100, -200, 15, 320, true, "faction_1", 0x3C5A9A, "valeholm"),
                new AdminListPayload.Summary("id-2", "Ruinton", Component.literal("Oak"), 1,
                        Component.literal("Hamlet"), false, -5, 5, 0, 0, false, "faction_2", 0x9A3C3C, "")));
        assertEquals(payload, roundTrip(AdminListPayload.STREAM_CODEC, payload));
    }

    @Test
    void adminDetails() {
        AdminDetailsPayload payload = new AdminDetailsPayload("id-1", Component.literal("Northam"), true,
                Component.literal("Ash"), "minecraft:plains", 7, Component.literal("Town"), 1, 100, 64, -200,
                List.of(section()), List.of(new AdminDetailsPayload.Stock("minecraft:bread", 40),
                        new AdminDetailsPayload.Stock("minecraft:iron_ingot", 3)), 2);
        assertEquals(payload, roundTrip(AdminDetailsPayload.STREAM_CODEC, payload));
    }

    @Test
    void adminMap() {
        AdminMapPayload payload = new AdminMapPayload(-300, -40, 512, 900);
        assertEquals(payload, roundTrip(AdminMapPayload.STREAM_CODEC, payload));
        assertTrue(AdminMapPayload.EMPTY.empty());
        String marker = AdminMapPayload.Kind.CARAVAN.markerId("group:1");
        assertEquals(Optional.of(AdminMapPayload.Kind.CARAVAN), AdminMapPayload.Kind.of(marker));
        assertEquals("group:1", AdminMapPayload.Kind.id(marker));
        assertEquals(Optional.empty(), AdminMapPayload.Kind.of("northam"));
    }

    @Test
    void territoryMap() {
        TerritoryMapPayload payload = new TerritoryMapPayload(List.of(
                new TerritoryMapPayload.Village(new Claimant("id-1", 100, -200, 3, 4), "Northam", "Ash", 0xAA5500),
                new TerritoryMapPayload.Village(new Claimant("id-2", -900, 40, 1, 2), "Ruinton", "Oak",
                        0x00FF00)));
        assertEquals(payload, roundTrip(TerritoryMapPayload.STREAM_CODEC, payload));
        assertEquals(TerritoryMapPayload.EMPTY, roundTrip(TerritoryMapPayload.STREAM_CODEC, TerritoryMapPayload.EMPTY));
        TerritoryMapPayload pillagers = new TerritoryMapPayload(payload.villages(), true);
        assertEquals(pillagers, roundTrip(TerritoryMapPayload.STREAM_CODEC, pillagers));
    }

    /**
     * The legend of the map has each faction of the villages one time, in the order of the discovery, and the pillager
     * faction only when the player entered a pillager territory.
     */
    @Test
    void legendHasThePillagersWhenThePlayerKnowsACamp() {
        List<TerritoryMapPayload.Village> villages = List.of(
                new TerritoryMapPayload.Village(new Claimant("id-1", 0, 0, 1, 2), "Northam", "Ash", 0xAA5500),
                new TerritoryMapPayload.Village(new Claimant("id-2", 99, 0, 1, 2), "Southam", "Oak", 0x00FF00),
                new TerritoryMapPayload.Village(new Claimant("id-3", 0, 99, 1, 2), "Westam", "Ash", 0xAA5500));
        List<TerritoryMapPayload.LegendEntry> without = new TerritoryMapPayload(villages, false).legend();
        assertEquals(List.of("Ash", "Oak"), without.stream().map(entry -> entry.name().getString()).toList());
        List<TerritoryMapPayload.LegendEntry> with = new TerritoryMapPayload(villages, true).legend();
        assertEquals(3, with.size());
        assertEquals(PillagerFaction.name(), with.get(2).name());
        assertEquals(PillagerFaction.COLOR, with.get(2).color());
        assertEquals(List.of(new TerritoryMapPayload.LegendEntry(PillagerFaction.name(), PillagerFaction.COLOR)),
                new TerritoryMapPayload(List.of(), true).legend());
    }

    @Test
    void mapRelief() {
        RoutePayload.Relief relief = new RoutePayload.Relief(-120, 40, 8, 3, 2, new short[] {60, 61, 62, 70, 71, 72},
                new byte[] {0, 0, 3, 0, 1, 0});
        MapReliefPayload read = roundTrip(MapReliefPayload.STREAM_CODEC, MapReliefPayload.ready(relief));
        RoutePayload.Relief copy = read.relief();
        assertEquals(MapReliefPayload.Status.READY, read.status());
        assertNotNull(copy);
        assertEquals(List.of(-120, 40, 8, 3, 2),
                List.of(copy.minX(), copy.minZ(), copy.cell(), copy.width(), copy.height()));
        for (int j = 0; j < relief.height(); j++) {
            for (int i = 0; i < relief.width(); i++) {
                assertEquals(relief.floor(i, j), copy.floor(i, j));
                assertEquals(relief.water(i, j), copy.water(i, j));
            }
        }
        assertEquals(MapReliefPayload.PENDING, roundTrip(MapReliefPayload.STREAM_CODEC, MapReliefPayload.PENDING));
        assertEquals(MapReliefPayload.EMPTY, roundTrip(MapReliefPayload.STREAM_CODEC, MapReliefPayload.EMPTY));
        assertEquals(MapReliefRequestPayload.INSTANCE,
                roundTrip(MapReliefRequestPayload.STREAM_CODEC, MapReliefRequestPayload.INSTANCE));
    }

    @Test
    void villageHeart() {
        VillageHeartPayload payload = new VillageHeartPayload("id-1", Component.literal("Northam"),
                Component.literal("Ash"), Component.literal("Highland"), 0xAA5500, 7, Component.literal("Town"),
                "calm", "friend", 250, 300, 200, 60, Component.literal("Welcome"), List.of(
                        new VillageHeartPayload.Service(Component.literal("Quests"), Component.literal("✓"),
                                VillageHeartPayload.AVAILABLE, Component.literal("Two offers"),
                                List.of("minecraft:bread"), VillageHeartPayload.ACTION_QUEST_BOARD),
                        new VillageHeartPayload.Service(Component.literal("Inn"), Component.literal("–"),
                                VillageHeartPayload.LATER, Component.empty(), List.of(),
                                VillageHeartPayload.ACTION_NONE)),
                Component.literal("Do not pillage the bank."), true, List.of(section()));
        assertEquals(payload, roundTrip(VillageHeartPayload.STREAM_CODEC, payload));
    }

    @Test
    void journalWithQuests() {
        JournalPayload payload = new JournalPayload(List.of(), List.of(), 12, "", List.of(
                new JournalPayload.Quest("q-1", true, "v-1", "Northam", "minecraft:bread", Component.literal("Bring"),
                        Component.literal("4 / 8"), Component.literal("5 emeralds"), Component.literal("Failure"),
                        600, Component.empty(), List.of(), 16),
                new JournalPayload.Quest("q-2", false, "v-2", "Southam", "minecraft:iron_sword",
                        Component.literal("Hunt"), Component.empty(), Component.literal("4 emeralds"),
                        Component.empty(), 90, Component.literal("The wolves came back."),
                        List.of(new QuestDetail(Component.literal("Time"), Component.literal("20 min"))), 0)));
        assertEquals(payload, roundTrip(JournalPayload.STREAM_CODEC, payload));
    }

    @Test
    void questBoard() {
        QuestBoardPayload payload = new QuestBoardPayload(Component.literal("Northam"), "id-1", "neutral", 3, 20, 4,
                List.of(new QuestBoardPayload.Offer("q-1", "delivery", "minecraft:bread", Component.literal("Bring"),
                        Component.literal("The baker needs bread."),
                        List.of(new QuestDetail(Component.literal("Time"), Component.literal("20 min")),
                                new QuestDetail(Component.literal("Failure"), Component.literal("-16 rep."))),
                        Component.literal("4 / 8"), -1, 5, 20, Optional.empty()),
                        new QuestBoardPayload.Offer("q-2", "escort", "minecraft:chest", Component.literal("Escort"),
                                Component.empty(), List.of(), Component.empty(), 90, 12, 30,
                                Optional.of(Component.literal("Friends only")))),
                List.of(new QuestBoardPayload.Active("q-3", "minecraft:bread", Component.literal("Bring"),
                        Component.literal("Northam · 5"), 600, QuestBoardPayload.ACTION_DELIVER,
                        Optional.of(Component.literal("Missing 2")), false, 16)),
                Optional.of(Component.literal("Quest accepted")), true);
        assertEquals(payload, roundTrip(QuestBoardPayload.STREAM_CODEC, payload));
    }

    @Test
    void territoryStatus() {
        TerritoryStatusPayload payload = new TerritoryStatusPayload(Optional.of(Component.literal("Ashmark")),
                0xAA5500, Optional.of("friend"), Optional.of(Component.literal("Northam")),
                Optional.of(new BlockPos(100, 64, -200)), 3);
        assertEquals(payload, roundTrip(TerritoryStatusPayload.STREAM_CODEC, payload));
        TerritoryStatusPayload noMarket = new TerritoryStatusPayload(Optional.of(Component.literal("Ashmark")),
                0xAA5500, Optional.empty(), Optional.of(Component.literal("Northam")), Optional.empty(), -1);
        assertEquals(noMarket, roundTrip(TerritoryStatusPayload.STREAM_CODEC, noMarket));
        assertEquals(TerritoryStatusPayload.NONE,
                roundTrip(TerritoryStatusPayload.STREAM_CODEC, TerritoryStatusPayload.NONE));
    }

    @Test
    void questLog() {
        QuestLogPayload payload = new QuestLogPayload(3, List.of(
                new QuestLogPayload.Entry("q-1", "minecraft:bread", Component.literal("Bring 8 bread"), 8, 600,
                        Optional.empty(), Optional.of(new BlockPos(100, 64, -200)), QuestLogPayload.NO_ENTITY),
                new QuestLogPayload.Entry("q-2", "minecraft:chest", Component.literal("Escort to Southam"), 0, 1200,
                        Optional.of(new QuestLogPayload.Escort(120, 500, 18, 20, 12, 48, 30, 3)), Optional.empty(),
                        42)));
        assertEquals(payload, roundTrip(QuestLogPayload.STREAM_CODEC, payload));
    }

    @Test
    void bankPillageRequest() {
        BankPillageRequestPayload payload = new BankPillageRequestPayload(new BlockPos(1, -60, 3),
                Component.literal("Northam"), Component.literal("Ash"), "friend", 300, "hostile", -700, 4, 2);
        assertEquals(payload, roundTrip(BankPillageRequestPayload.STREAM_CODEC, payload));
    }

    @Test
    void constructionTemplates() {
        ConstructionTemplatesPayload payload = new ConstructionTemplatesPayload(List.of(
                ResourceLocation.fromNamespaceAndPath("folkhold_world", "village/house_cottage"),
                ResourceLocation.withDefaultNamespace("igloo/top")));
        assertEquals(payload, roundTrip(ConstructionTemplatesPayload.STREAM_CODEC, payload));
    }

    @Test
    void constructionPreview() {
        BlockState stairs = Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.EAST);
        ConstructionPreviewPayload payload = new ConstructionPreviewPayload(
                ResourceLocation.fromNamespaceAndPath("folkhold_world", "village/house_cottage"), new Vec3i(9, 10, 9),
                List.of(Blocks.STONE.defaultBlockState(), stairs), List.of(new ConstructionPreviewPayload.Entry(0, 0, 0,
                        0), new ConstructionPreviewPayload.Entry(8, 9, 8, 1)));
        assertEquals(payload, roundTrip(ConstructionPreviewPayload.STREAM_CODEC, payload));
    }

    @Test
    void constructionRequests() {
        ConstructionPreviewRequestPayload request = new ConstructionPreviewRequestPayload(
                ResourceLocation.fromNamespaceAndPath("folkhold_world", "village/bank"));
        assertEquals(request, roundTrip(ConstructionPreviewRequestPayload.STREAM_CODEC, request));
        ConstructionPlacePayload place = new ConstructionPlacePayload(
                ResourceLocation.fromNamespaceAndPath("folkhold_world", "village/bank"), new BlockPos(10, -20, 300),
                Rotation.COUNTERCLOCKWISE_90, Mirror.FRONT_BACK, 4);
        assertEquals(place, roundTrip(ConstructionPlacePayload.STREAM_CODEC, place));
        ConstructionStatusPayload status = new ConstructionStatusPayload(Component.literal("Too far"), false);
        assertEquals(status, roundTrip(ConstructionStatusPayload.STREAM_CODEC, status));
        ConstructionEndPayload end = new ConstructionEndPayload(
                ResourceLocation.fromNamespaceAndPath("folkhold_world", "village/bank"), new BlockPos(-7, 64, 12), false);
        assertEquals(end, roundTrip(ConstructionEndPayload.STREAM_CODEC, end));
    }
}
