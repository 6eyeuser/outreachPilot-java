package com.outreachpilot.config;

import com.zaxxer.hikari.HikariDataSource;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.io.IOException;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * A real Postgres when DATABASE_URL is set, otherwise an in-process embedded Postgres
 * so the app starts with no database server and no setup step.
 */
@Configuration
public class DataSourceConfig {

    private static final Logger log = LoggerFactory.getLogger(DataSourceConfig.class);

    @Bean
    public DataSource dataSource(EmbeddedPostgresHolder holder) {
        String url = System.getenv("DATABASE_URL");
        if (url != null && !url.isBlank()) {
            log.info("Using the Postgres configured in DATABASE_URL");
            return fromUrl(url.trim());
        }
        log.info("DATABASE_URL not set - starting an embedded Postgres (data is discarded on restart)");
        return holder.start();
    }

    private HikariDataSource fromUrl(String raw) {
        String value = raw.contains("://")
                ? "postgresql://" + raw.substring(raw.indexOf("://") + 3)
                : raw;
        URI uri = URI.create(value);
        String host = uri.getHost() == null ? "localhost" : uri.getHost();
        int port = uri.getPort() == -1 ? 5432 : uri.getPort();
        String db = uri.getPath() == null || uri.getPath().isEmpty()
                ? "outreachpilot"
                : uri.getPath().substring(1);

        HikariDataSource ds = new HikariDataSource();
        ds.setJdbcUrl("jdbc:postgresql://" + host + ":" + port + "/" + db);
        if (uri.getUserInfo() != null) {
            String[] parts = uri.getUserInfo().split(":", 2);
            ds.setUsername(decode(parts[0]));
            if (parts.length > 1) {
                ds.setPassword(decode(parts[1]));
            }
        }
        ds.setMaximumPoolSize(5);
        ds.setPoolName("outreachpilot");
        return ds;
    }

    private static String decode(String value) {
        return URLDecoder.decode(value, StandardCharsets.UTF_8);
    }

    /** Starts the embedded database at most once, and stops it when the context closes. */
    @Bean(destroyMethod = "shutdown")
    public EmbeddedPostgresHolder embeddedPostgresHolder() {
        return new EmbeddedPostgresHolder();
    }

    public static class EmbeddedPostgresHolder {

        private EmbeddedPostgres instance;

        public synchronized DataSource start() {
            if (instance == null) {
                try {
                    instance = EmbeddedPostgres.builder().start();
                } catch (IOException e) {
                    throw new IllegalStateException(
                            "Could not start the embedded Postgres. Set DATABASE_URL to an existing "
                                    + "Postgres instead. Cause: " + e.getMessage(),
                            e);
                }
            }
            return instance.getPostgresDatabase();
        }

        public synchronized void shutdown() {
            if (instance != null) {
                try {
                    instance.close();
                } catch (IOException ignored) {
                    // shutting down anyway
                }
                instance = null;
            }
        }
    }
}
