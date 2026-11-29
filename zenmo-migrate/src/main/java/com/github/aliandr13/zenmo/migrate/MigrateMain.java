package com.github.aliandr13.zenmo.migrate;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.output.MigrateResult;

/**
 * Standalone Flyway migration runner: applies {@code db/migration} scripts and exits with status 1 on failure.
 *
 * <p>Connection settings come from environment variables ({@code ZENMO_DATASOURCE_URL}, {@code _USERNAME},
 * {@code _PASSWORD}), then system properties ({@code zenmo.datasource.*}), then local dev defaults.
 */
public final class MigrateMain {

    private MigrateMain() {
    }

    static void main(String[] args) {
        String url = firstNonBlank(
                System.getenv("ZENMO_DATASOURCE_URL"),
                System.getProperty("zenmo.datasource.url"),
                "jdbc:postgresql://localhost:5432/zenmodb"
        );
        String user = firstNonBlank(
                System.getenv("ZENMO_DATASOURCE_USERNAME"),
                System.getProperty("zenmo.datasource.username"),
                "zenmo"
        );
        String password = firstNonBlank(
                System.getenv("ZENMO_DATASOURCE_PASSWORD"),
                System.getProperty("zenmo.datasource.password"),
                "zenmo-pass"
        );

        Flyway flyway = Flyway.configure()
                .dataSource(url, user, password)
                .locations("classpath:db/migration")
                .load();

        MigrateResult result = flyway.migrate();
        System.out.printf(
                "Flyway migrate finished: %d migration(s) applied, success=%s%n",
                result.migrationsExecuted,
                result.success);
        if (!result.success) {
            System.exit(1);
        }
    }

    private static String firstNonBlank(String... candidates) {
        for (String c : candidates) {
            if (c != null && !c.isBlank()) {
                return c;
            }
        }
        return "";
    }
}
