package com.campuscompanion.backend;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.nio.file.Path;

@SpringBootTest
@ActiveProfiles("test")
class BackendApplicationTests {
    @TempDir static Path directory;

    @DynamicPropertySource
    static void testDirectory(DynamicPropertyRegistry registry) {
        registry.add("campus.data-dir", () -> directory.toString());
    }

    @Test
    void contextLoads() {}
}
