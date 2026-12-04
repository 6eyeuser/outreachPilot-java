package com.outreachpilot.config;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Applies db/schema.sql on first run, then db/seed.sql when the leads table is empty.
 * Same behaviour as the Node version, so `mvn spring-boot:run` works from scratch.
 */
@Configuration
public class SchemaBootstrap {

    private static final Logger log = LoggerFactory.getLogger(SchemaBootstrap.class);

    @Bean
    public ApplicationRunner bootstrapDatabase(JdbcTemplate jdbc) {
        return args -> {
            Boolean present = jdbc.queryForObject("select to_regclass('public.leads') is not null", Boolean.class);
            if (!Boolean.TRUE.equals(present)) {
                log.info("Applying db/schema.sql");
                jdbc.execute(read("db/schema.sql"));
            }
            Integer leads = jdbc.queryForObject("select count(*) from leads", Integer.class);
            if (leads == null || leads == 0) {
                log.info("Applying db/seed.sql (sample data)");
                jdbc.execute(read("db/seed.sql"));
            }
        };
    }

    private static String read(String path) throws IOException {
        try (InputStream in = new ClassPathResource(path).getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
