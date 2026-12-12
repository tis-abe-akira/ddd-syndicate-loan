package com.example.syndicateloan;

import java.time.Clock;
import java.time.Duration;
import java.time.ZonedDateTime;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * E2E テストのバックエンド。テストクラスパスで起動し、Testcontainers の PostgreSQL に、本番の migration と
 * テストデータ({@code src/test/resources/db/migration})を入れる。
 *
 * <p>{@code ./mvnw spring-boot:test-run} で起動する。プロファイルは pom.xml の設定で {@code dev} になり、
 * 開発用の利用者の切り替え({@code X-Acting-User})が効く。ポートは {@code SERVER_PORT} で変える。
 * Playwright(frontend/playwright.config.ts)が起動し、実行のたびに新しいデータベースで始める。
 *
 * <p>業務の「今日」は {@link #BUSINESS_TODAY}(日本時間)に固定し、その日の 10:00 から時を進める。テストデータと
 * E2E は、この日を「今日」として書く。実際の日付で動かすと、週末や祝日には実行日が銀行営業日でなく、ドローダウンを
 * 実行できない(UC-018 BR-002)。
 */
public class TestSyndicateLoanApplication {

    /** E2E の業務の「今日」(木曜日の銀行営業日)。 */
    static final ZonedDateTime BUSINESS_TODAY = ZonedDateTime.of(2026, 12, 3, 10, 0, 0, 0,
            ClockConfiguration.BUSINESS_ZONE);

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

        /** 「今日」を固定し、時は進める(お知らせや判断の日時の順を保つ)。 */
        @Bean
        @Primary
        Clock businessTodayClock() {
            Clock system = Clock.system(ClockConfiguration.BUSINESS_ZONE);
            return Clock.offset(system, Duration.between(system.instant(), BUSINESS_TODAY.toInstant()));
        }
    }
}
