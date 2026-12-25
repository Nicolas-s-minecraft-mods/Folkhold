package io.github.nicolasgoyon.folkhold.world.workshop;

import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;
import net.neoforged.fml.loading.FMLPaths;

/**
 * The schematics that the workshop can load: the files {@code .litematic}, {@code .schem} and {@code .nbt} of the
 * folder {@code schematics} of the game, the folder of Litematica.
 */
public final class Schematics {
    /** The folder of the schematics, in the folder of the game. */
    public static final String FOLDER = "schematics";
    /** The most files in the list. */
    static final int MAX_FILES = 1000;
    private static final int MAX_DEPTH = 8;
    private static final List<String> EXTENSIONS = List.of(".litematic", ".schem", ".nbt");

    private Schematics() {
    }

    /** The folder of the schematics. */
    public static Path folder() {
        return FMLPaths.GAMEDIR.get().resolve(FOLDER);
    }

    /**
     * The schematics of a folder and of its subfolders.
     *
     * @param folder the folder
     * @return the paths relative to the folder, with {@code /} between the names, in alphabetical order
     */
    public static List<String> list(Path folder) {
        if (!Files.isDirectory(folder)) {
            return List.of();
        }
        try (Stream<Path> files = Files.walk(folder, MAX_DEPTH)) {
            return files.filter(Files::isRegularFile)
                    .map(file -> folder.relativize(file).toString().replace('\\', '/'))
                    .filter(name -> EXTENSIONS.stream().anyMatch(name.toLowerCase(Locale.ROOT)::endsWith))
                    .sorted(String.CASE_INSENSITIVE_ORDER).limit(MAX_FILES).toList();
        } catch (IOException | RuntimeException e) {
            FolkholdWorld.LOGGER.warn("[Folkhold] building workshop: cannot read the folder {}: {}", folder,
                    e.getMessage());
            return List.of();
        }
    }

    /**
     * The file of a name of the list, or empty for a name that is not in the list.
     *
     * @param folder the folder
     * @param name   the name
     */
    public static Optional<Path> file(Path folder, String name) {
        return list(folder).contains(name) ? Optional.of(folder.resolve(name)) : Optional.empty();
    }
}
