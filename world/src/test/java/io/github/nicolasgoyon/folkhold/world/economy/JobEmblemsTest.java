package io.github.nicolasgoyon.folkhold.world.economy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Each job file of the mod has an emblem model for its job sign: {@code models/emblem/<job>.json} of the library
 * {@code folkhold_blocks} (see {@code tools/pixvox/sign_emblems.py}). A job with no emblem shows the generic shield.
 * The test reads the emblems in the sources of the library: the tests of the world mod run in the folder
 * {@code world}.
 */
class JobEmblemsTest {
    private static final String JOBS = "/data/folkhold_world/folkhold/jobs/";
    private static final Path EMBLEMS = Path.of("..", "blocks", "src", "main", "resources", "assets", "folkhold_blocks",
            "models", "emblem");

    @Test
    void eachJobFileHasAnEmblem() throws IOException, URISyntaxException {
        URL url = Objects.requireNonNull(JobEmblemsTest.class.getResource(JOBS), JOBS);
        List<String> jobs;
        try (Stream<Path> stream = Files.list(Path.of(url.toURI()))) {
            jobs = stream.map(path -> path.getFileName().toString()).filter(name -> name.endsWith(".json"))
                    .map(name -> name.substring(0, name.length() - ".json".length())).sorted().toList();
        }
        assertFalse(jobs.isEmpty(), "No job files");
        assertTrue(Files.isDirectory(EMBLEMS), "No folder " + EMBLEMS.toAbsolutePath());
        List<String> missing = jobs.stream().filter(job -> !Files.isRegularFile(EMBLEMS.resolve(job + ".json")))
                .toList();
        assertEquals(List.of(), missing, "Jobs with no emblem model");
    }
}
