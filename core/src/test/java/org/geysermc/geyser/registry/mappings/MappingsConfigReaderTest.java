package org.geysermc.geyser.registry.mappings;

import org.geysermc.geyser.GeyserImpl;
import org.geysermc.geyser.GeyserBootstrap;
import org.geysermc.geyser.scoreboard.network.util.GeyserMockContext;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

class MappingsConfigReaderTest {
    @Test
    void malformedFilesDoNotPreventReadingNextMapping(@TempDir Path dir) throws IOException {
        List<String> invalid = List.of("{\"format_version\":1,", "[]", "", "{}", "{\"format_version\":null}",
                "{\"format_version\":{}}", "{\"format_version\":\"one\"}");
        for (int i = 0; i < invalid.size(); i++) {
            Files.writeString(dir.resolve(i + ".json"), invalid.get(i));
        }
        Path valid = Files.writeString(dir.resolve("valid.json"), "{\"format_version\":1}");
        GeyserMockContext.mockContext(context -> {
            var bootstrap = context.mock(GeyserBootstrap.class);
            when(bootstrap.getConfigFolder()).thenReturn(dir);
            when(context.mockOrSpy(GeyserImpl.class).getBootstrap()).thenReturn(bootstrap);
            var reader = new MappingsConfigReader();
            for (int i = 0; i < invalid.size(); i++) {
                Path file = dir.resolve(i + ".json");
                var root = reader.getMappingsRoot(file);
                assertTrue(root == null || reader.getFormatVersion(root, file) < 0);
            }
            assertEquals(1, reader.getFormatVersion(reader.getMappingsRoot(valid), valid));
        });
    }
}
