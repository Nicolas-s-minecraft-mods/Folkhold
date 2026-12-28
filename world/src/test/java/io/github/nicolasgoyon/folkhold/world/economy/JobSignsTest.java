package io.github.nicolasgoyon.folkhold.world.economy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import io.github.nicolasgoyon.folkhold.blocks.block.JobSignKind;
import java.io.IOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** Each job file of the mod has its own job sign block, and each job sign block has the job of a job file. */
class JobSignsTest {
    private static final String JOBS = "/data/folkhold_world/folkhold/jobs/";

    @Test
    void eachJobFileHasASign() throws IOException, URISyntaxException {
        // The class loader finds files, not folders: the folder of a known job file is the folder of the jobs.
        URL url = Objects.requireNonNull(JobSignsTest.class.getResource(JOBS + "baker.json"), JOBS);
        List<String> jobs;
        try (Stream<Path> stream = Files.list(Path.of(url.toURI()).getParent())) {
            jobs = stream.map(path -> path.getFileName().toString()).filter(name -> name.endsWith(".json"))
                    .map(name -> name.substring(0, name.length() - ".json".length())).sorted().toList();
        }
        assertFalse(jobs.isEmpty(), "No job files");
        assertEquals(List.of(), jobs.stream().filter(job -> JobSignKind.ofJob(job).isEmpty()).toList(),
                "Jobs with no sign");
        assertEquals(List.of(), Stream.of(JobSignKind.values()).filter(kind -> !jobs.contains(kind.job())).toList(),
                "Signs with no job file");
    }
}
