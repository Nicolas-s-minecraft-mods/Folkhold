package io.github.nicolasgoyon.folkhold.core.data;

import io.github.nicolasgoyon.folkhold.core.FolkholdCore;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/**
 * The saved data of the Folkhold mods: a {@link SavedData} that reads and writes one compound tag.
 *
 * <ul>
 *   <li>The data of the server goes in the data storage of the server ({@code MinecraftServer#getDataStorage()}), in
 *       the file {@code data/<mod id>/<file>.dat} of the world ({@link #get(MinecraftServer, SavedDataType)}).</li>
 *   <li>The data of a level goes in the data storage of the level ({@code ServerLevel#getDataStorage()}), in the file
 *       {@code dimensions/<namespace>/<path>/data/<mod id>/<file>.dat} of the world
 *       ({@link #get(ServerLevel, SavedDataType)}).</li>
 *   <li>The two methods first move the file of the data from the folder {@code data} of the world (the server and
 *       the overworld) or of the dimension (the other levels) to this place, when the new file does not exist.</li>
 * </ul>
 */
public final class TagSavedData {
    private static final Set<Path> CHECKED = ConcurrentHashMap.newKeySet();

    private TagSavedData() {
    }

    /** Makes the data from a tag. */
    @FunctionalInterface
    public interface Loader<T> {
        T load(CompoundTag tag, HolderLookup.Provider registries);
    }

    /** Writes the data into a tag and returns the tag. */
    @FunctionalInterface
    public interface Saver<T> {
        CompoundTag save(T data, CompoundTag tag, HolderLookup.Provider registries);
    }

    /**
     * The type of a saved data.
     *
     * @param modId       the id of the mod: the folder of the file
     * @param file        the name of the file, with no extension
     * @param constructor makes empty data
     * @param loader      reads the data from a tag
     * @param saver       writes the data into a tag
     * @return the type, for {@code SavedDataStorage#computeIfAbsent}
     */
    public static <T extends SavedData> SavedDataType<T> type(String modId, String file, Supplier<T> constructor,
            Loader<T> loader, Saver<T> saver) {
        Identifier id = Identifier.fromNamespaceAndPath(modId, file);
        return new SavedDataType<>(id, level -> constructor.get(),
                level -> CompoundTag.CODEC.xmap(tag -> loader.load(tag, registries(level)),
                        data -> saver.save(data, new CompoundTag(), registries(level))));
    }

    private static HolderLookup.Provider registries(@Nullable ServerLevel level) {
        if (level != null) {
            return level.registryAccess();
        }
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        return server != null ? server.registryAccess() : RegistryAccess.EMPTY;
    }

    /**
     * The saved data of a type in the data storage of the server. The first call for a world moves the old file of the
     * data (see the class comment).
     *
     * @param server the server
     * @param type   the type of the data (see {@link #type})
     * @return the data
     */
    public static <T extends SavedData> T get(MinecraftServer server, SavedDataType<T> type) {
        Path data = server.getWorldPath(LevelResource.DATA);
        Path target = type.id().withSuffix(".dat").resolveAgainst(data);
        if (CHECKED.add(target)) {
            moveOldFile(data.resolve(type.id().getPath() + ".dat"), target);
        }
        return server.getDataStorage().computeIfAbsent(type);
    }

    /**
     * The saved data of a type in the data storage of a level. The first call for a level moves the old file of the
     * data (see the class comment).
     *
     * @param level the level
     * @param type  the type of the data (see {@link #type})
     * @return the data
     */
    public static <T extends SavedData> T get(ServerLevel level, SavedDataType<T> type) {
        moveOldFile(level, type);
        return level.getDataStorage().computeIfAbsent(type);
    }

    /**
     * The saved data of a type in the data storage of a level, if the level has it. The first call for a level moves
     * the old file of the data (see the class comment).
     *
     * @param level the level
     * @param type  the type of the data (see {@link #type})
     * @return the data, or null when the level has no data of this type
     */
    @Nullable
    public static <T extends SavedData> T find(ServerLevel level, SavedDataType<T> type) {
        moveOldFile(level, type);
        return level.getDataStorage().get(type);
    }

    private static void moveOldFile(ServerLevel level, SavedDataType<?> type) {
        Path root = level.getServer().getWorldPath(LevelResource.ROOT);
        Path data = DimensionType.getStorageFolder(level.dimension(), root).resolve("data");
        Path target = type.id().withSuffix(".dat").resolveAgainst(data);
        if (CHECKED.add(target)) {
            Path oldData = level.dimension() == Level.OVERWORLD ? root.resolve("data") : data;
            moveOldFile(oldData.resolve(type.id().getPath() + ".dat"), target);
        }
    }

    private static void moveOldFile(Path old, Path target) {
        if (!Files.isRegularFile(old) || Files.exists(target)) {
            return;
        }
        try {
            Files.createDirectories(target.getParent());
            Files.move(old, target);
            FolkholdCore.LOGGER.info("Moved the saved data {} to {}", old, target);
        } catch (IOException e) {
            FolkholdCore.LOGGER.warn("Cannot move the saved data {} to {}: {}", old, target, e.getMessage());
        }
    }
}
