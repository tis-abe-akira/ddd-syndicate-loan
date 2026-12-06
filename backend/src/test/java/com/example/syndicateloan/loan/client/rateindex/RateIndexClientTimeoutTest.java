package com.example.syndicateloan.loan.client.rateindex;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.syndicateloan.loan.RateIndexUnavailableException;
import com.example.syndicateloan.loan.domain.RateIndexClient;
import com.example.syndicateloan.usecase.UseCase;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.ServerSocket;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.client.RestClient;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * UC-016 金利指標サービスのアダプタを、アプリの中のモック(test プロファイル)に、本物の HTTP で呼ぶテスト
 * (ADR-005)。モックを読み取りのタイムアウトより遅くし、タイムアウトとリトライ(ADR-004)の後に A1 になることを
 * 確かめる。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT)
@ActiveProfiles("test")
@Import(RateIndexClientTimeoutTest.Config.class)
class RateIndexClientTimeoutTest {

    private static final int PORT = freePort();
    private static final Duration MOCK_DELAY = Duration.ofSeconds(3);
    private static final Duration READ_TIMEOUT = Duration.ofMillis(500);

    @TestConfiguration(proxyBeanMethods = false)
    static class Config {

        @Bean
        @ServiceConnection
        PostgreSQLContainer postgres() {
            return new PostgreSQLContainer("postgres:17-alpine");
        }
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("server.port", () -> PORT);
        registry.add("syndicate-loan.mock.rate-index.delay", MOCK_DELAY::toString);
        registry.add("syndicate-loan.rate-index.read-timeout", READ_TIMEOUT::toString);
    }

    @Autowired
    private RateIndexClient client;

    @Autowired
    private RestClient.Builder restClientBuilder;

    @Test
    @UseCase(id = "UC-016", scenario = "A1: 金利指標サービスが応えない")
    void gives_up_after_timing_out_on_every_try_when_the_service_answers_too_late() {
        long started = System.nanoTime();

        assertThatThrownBy(client::baseRate).isInstanceOf(RateIndexUnavailableException.class);

        // 最初の呼び出しと2回のリトライが、それぞれ読み取りのタイムアウトで終わる
        assertThat(Duration.ofNanos(System.nanoTime() - started)).isGreaterThanOrEqualTo(READ_TIMEOUT.multipliedBy(3));
    }

    @Test
    @UseCase(id = "UC-016", scenario = "Main Success Scenario")
    void gets_the_base_rate_from_the_mock_over_http_when_the_timeout_allows_the_delay() {
        RateIndexProperties patient = new RateIndexProperties(
                "http://localhost:" + PORT + "/mock/rate-index", Duration.ofSeconds(1), MOCK_DELAY.plusSeconds(5));
        RateIndexClient patientClient = new RateIndexRestClient(
                RateIndexClientConfiguration.restClient(restClientBuilder, patient));

        // application.yml の既定(syndicate-loan.mock.rate-index.rate)は 0.5
        assertThat(patientClient.baseRate().rate()).isEqualByComparingTo("0.5");
    }

    private static int freePort() {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
