package io.github.nicolasgoyon.folkhold.world.workshop;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SchematicsTest {
    @Test
    void listHasTheSchematicsOfTheFolderAndItsSubfolders(@TempDir Path folder) throws IOException {
        Files.createDirectories(folder.resolve("houses"));
        Files.createFile(folder.resolve("houses/big.schem"));
        Files.createFile(folder.resolve("Tower.LITEMATIC"));
        Files.createFile(folder.resolve("bakery.nbt"));
        Files.createFile(folder.resolve("readme.txt"));

        assertEquals(List.of("bakery.nbt", "houses/big.schem", "Tower.LITEMATIC"), Schematics.list(folder));
    }

    @Test
    void folderThatDoesNotExistHasNoSchematic(@TempDir Path folder) {
        assertEquals(List.of(), Schematics.list(folder.resolve("none")));
    }

    @Test
    void onlyAFileOfTheListOpens(@TempDir Path folder) throws IOException {
        Path inside = Files.createDirectories(folder.resolve("schematics"));
        Files.createFile(folder.resolve("secret.nbt"));
        Files.createFile(inside.resolve("hut.nbt"));

        assertEquals(Optional.of(inside.resolve("hut.nbt")), Schematics.file(inside, "hut.nbt"));
        assertEquals(Optional.empty(), Schematics.file(inside, "../secret.nbt"));
    }
}
