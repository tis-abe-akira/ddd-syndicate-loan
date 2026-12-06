package com.example.syndicateloan.loan.client.rateindex;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.syndicateloan.loan.RateIndexUnavailableException;
import com.example.syndicateloan.loan.domain.RateIndexClient;
import com.example.syndicateloan.usecase.UseCase;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.ServerSocket;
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
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * UC-016 金利指標サービスのアダプタを、エラーを返すように設定したアプリの中のモック(C-011、ADR-005)に、
 * 本物の HTTP で呼ぶテスト。リトライ(ADR-004)の後に A1 になることを確かめる。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT)
@ActiveProfiles("test")
@Import(RateIndexMockErrorTest.Config.class)
class RateIndexMockErrorTest {

    private static final int PORT = freePort();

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
        registry.add("syndicate-loan.mock.rate-index.error", () -> "true");
    }

    @Autowired
    private RateIndexClient client;

    @Test
    @UseCase(id = "UC-016", scenario = "A1: 金利指標サービスが応えない", requirements = {"C-011"})
    void tells_that_the_base_rate_is_unavailable_when_the_mock_returns_an_error() {
        assertThatThrownBy(client::baseRate).isInstanceOf(RateIndexUnavailableException.class);
    }

    private static int freePort() {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
