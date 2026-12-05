package com.example.syndicateloan;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * E2E テストのバックエンド。テストクラスパスで起動し、Testcontainers の PostgreSQL に、本番の migration と
 * テストデータ({@code src/test/resources/db/migration})を入れる。
 *
 * <p>{@code ./mvnw spring-boot:test-run} で起動する。プロファイルは pom.xml の設定で {@code dev} になり、
 * 開発用の利用者の切り替え({@code X-Acting-User})が効く。ポートは {@code SERVER_PORT} で変える。
 * Playwright(frontend/playwright.config.ts)が起動し、実行のたびに新しいデータベースで始める。
 */
public class TestSyndicateLoanApplication {

    public static void main(String[] args) {
        // application-dev.yml は開発用のサンプルデータ(db/dev-seed)を足すが、E2E はテストデータだけで動かす。
        // システムプロパティは、プロファイルの yml より強い。
        System.setProperty("spring.flyway.locations", "classpath:db/migration");
        SpringApplication.from(SyndicateLoanApplication::main).with(PostgresConfiguration.class).run(args);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class PostgresConfiguration {

        @Bean
        @ServiceConnection
        PostgreSQLContainer postgres() {
            return new PostgreSQLContainer("postgres:17-alpine");
        }
    }
}
