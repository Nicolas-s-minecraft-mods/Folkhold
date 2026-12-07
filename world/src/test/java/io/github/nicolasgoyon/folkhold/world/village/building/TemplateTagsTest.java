package io.github.nicolasgoyon.folkhold.world.village.building;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

class TemplateTagsTest {
    private static final BlockPos STONE = new BlockPos(0, 0, 0);
    private static final BlockPos MARKER = new BlockPos(2, 1, 0);
    private static final BlockPos COMMAND = new BlockPos(4, 0, 4);
    private static final BlockPos BED = new BlockPos(1, 1, 3);

    /** A structure of 5 x 3 x 5 with a stone, a marker of the entrance, a command block, a bed and an entity. */
    private static CompoundTag structure() {
        CompoundTag tag = new CompoundTag();
        ListTag size = new ListTag();
        size.add(IntTag.valueOf(5));
        size.add(IntTag.valueOf(3));
        size.add(IntTag.valueOf(5));
        tag.put("size", size);
        tag.put("palette", new ListTag());
        tag.put("blocks", new ListTag());
        TemplateTags.setBlock(tag, STONE, TemplateTags.state("minecraft:stone", Map.of()), null);
        CompoundTag marker = new CompoundTag();
        marker.putString("mode", "DATA");
        marker.putString("metadata", "folkhold:entrance");
        TemplateTags.setBlock(tag, MARKER, TemplateTags.state("minecraft:structure_block", Map.of("mode", "data")),
                marker);
        TemplateTags.setBlock(tag, COMMAND, TemplateTags.state("minecraft:command_block", Map.of()), new CompoundTag());
        TemplateTags.setBlock(tag, BED, TemplateTags.state("minecraft:red_bed", Map.of("part", "head",
                "facing", "south", "occupied", "false")), null);
        ListTag entities = new ListTag();
        entities.add(new CompoundTag());
        tag.put("entities", entities);
        return tag;
    }

    @Test
    void markersGiveTheirPositionsAndBecomeAir() {
        CompoundTag tag = structure();

        assertEquals(Map.of("entrance", MARKER), TemplateTags.markers(tag));
        assertTrue(TemplateTags.isBlock(tag, MARKER, "minecraft:air"));
        assertEquals(Map.of(), TemplateTags.markers(tag));
    }

    @Test
    void cleanRemovesTheForbiddenBlocksAndTheEntities() {
        CompoundTag tag = structure();
        TemplateTags.markers(tag);

        List<String> warnings = TemplateTags.clean(tag);

        assertEquals(List.of("removed 1 forbidden blocks minecraft:command_block", "removed 1 entities"), warnings);
        assertTrue(TemplateTags.isBlock(tag, COMMAND, "minecraft:air"));
        assertTrue(TemplateTags.isBlock(tag, STONE, "minecraft:stone"));
        assertEquals(List.of(), TemplateTags.clean(tag));
    }

    @Test
    void connectorFacesTheSideAndKeepsTheBlockOfItsPosition() {
        CompoundTag tag = structure();
        String name = BuildingChecks.HOUSE_FRONT.toString();
        assertFalse(TemplateTags.hasConnector(tag, name));

        TemplateTags.addConnector(tag, STONE, Direction.NORTH, name);

        assertTrue(TemplateTags.hasConnector(tag, name));
        assertEquals(TemplateTags.state("minecraft:jigsaw", Map.of("orientation", "north_up")),
                TemplateTags.blockState(tag, STONE));
        assertEquals(List.of(), TemplateTags.clean(tag).stream().filter(warning -> warning.contains("jigsaw"))
                .toList());
        assertTrue(TemplateTags.hasConnector(tag, name), "The door connector stays after the clean");
    }

    @Test
    void stateTextHasTheSortedProperties() {
        assertEquals("minecraft:oak_stairs[facing=north,half=top]", TemplateTags.stateString(
                TemplateTags.state("minecraft:oak_stairs", Map.of("half", "top", "facing", "north"))));
        assertEquals("minecraft:air", TemplateTags.stateString(TemplateTags.state("minecraft:air", Map.of())));
    }

    @Test
    void edgeGivesTheSideOfAPosition() {
        Vec3i size = new Vec3i(5, 3, 5);
        assertEquals(Optional.of(Direction.NORTH), TemplateTags.edge(new BlockPos(2, 1, 0), size));
        assertEquals(Optional.of(Direction.SOUTH), TemplateTags.edge(new BlockPos(2, 1, 4), size));
        assertEquals(Optional.of(Direction.WEST), TemplateTags.edge(new BlockPos(0, 1, 2), size));
        assertEquals(Optional.of(Direction.EAST), TemplateTags.edge(new BlockPos(4, 1, 2), size));
        assertEquals(Optional.empty(), TemplateTags.edge(new BlockPos(2, 1, 2), size));
    }

    @Test
    void stubHasTheSizeTheBedsAndTheEntranceOfTheMarker() {
        JsonObject stub = BuildingStubs.stub(structure());

        assertEquals("home", stub.get("type").getAsString());
        assertEquals("[5,5]", stub.get("footprint").toString());
        assertEquals(3, stub.get("height").getAsInt());
        assertEquals("[2,1,0]", stub.getAsJsonObject("entrance").get("pos").toString());
        assertEquals("north", stub.getAsJsonObject("entrance").get("side").getAsString());
        assertEquals(1, stub.getAsJsonObject("markers").get("beds").getAsInt());
        BuildingMeta meta = BuildingFiles.parse(ResourceLocation.fromNamespaceAndPath(
                BuildingTemplates.LOCAL, "stub"), stub, warning -> { });
        assertEquals(Map.of("houses", 1), meta.pools());
    }
}
