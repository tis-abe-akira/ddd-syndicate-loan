package com.example.syndicateloan.loan.client.rateindex;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withResourceNotFound;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServiceUnavailable;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.example.syndicateloan.ResilienceConfiguration;
import com.example.syndicateloan.loan.RateIndexUnavailableException;
import com.example.syndicateloan.loan.domain.RateIndexClient;
import com.example.syndicateloan.usecase.UseCase;
import java.net.SocketTimeoutException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/**
 * UC-016 金利指標サービスのアダプタのテスト。{@code MockRestServiceServer} を相手に、要求、基準金利への写し、
 * A1(応えない、時間内に応えない、基準金利を返さない)を確かめる(ADR-005)。
 *
 * <p>リトライ(ADR-004)が効くよう、アダプタは {@code @Retryable} のプロキシを通す。回数と間隔は
 * {@code application.yml} の値(最初の呼び出しのあと2回まで、100ms 間隔)。
 */
@SpringBootTest(classes = {RateIndexClientTest.Config.class, ResilienceConfiguration.class},
        webEnvironment = SpringBootTest.WebEnvironment.NONE)
class RateIndexClientTest {

    private static final String BASE_URL = "http://rate-index.test";
    private static final String BASE_RATE = BASE_URL + "/base-rate";

    @Configuration(proxyBeanMethods = false)
    static class Config {

        @Bean
        RestClient.Builder restClientBuilder() {
            return RestClient.builder();
        }

        @Bean
        MockRestServiceServer server(RestClient.Builder restClientBuilder) {
            return MockRestServiceServer.bindTo(restClientBuilder).build();
        }

        @Bean
        RateIndexClient rateIndexClient(RestClient.Builder restClientBuilder, MockRestServiceServer server) {
            return new RateIndexRestClient(restClientBuilder.baseUrl(BASE_URL).build());
        }
    }

    @Autowired
    private RateIndexClient client;

    @Autowired
    private MockRestServiceServer server;

    @AfterEach
    void resetServer() {
        server.reset();
    }

    @Test
    @UseCase(id = "UC-016", scenario = "Main Success Scenario")
    void gets_the_base_rate_the_service_answers() {
        server.expect(ExpectedCount.once(), requestTo(BASE_RATE)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"rate\": 0.875}", MediaType.APPLICATION_JSON));

        assertThat(client.baseRate().rate()).isEqualByComparingTo("0.875");
        server.verify();
    }

    @Test
    @UseCase(id = "UC-016", scenario = "Main Success Scenario")
    void tries_again_after_a_server_error_and_gets_the_base_rate() {
        server.expect(ExpectedCount.once(), requestTo(BASE_RATE)).andRespond(withServiceUnavailable());
        server.expect(ExpectedCount.once(), requestTo(BASE_RATE))
                .andRespond(withSuccess("{\"rate\": 1.5}", MediaType.APPLICATION_JSON));

        assertThat(client.baseRate().rate()).isEqualByComparingTo("1.5");
        server.verify();
    }

    @Test
    @UseCase(id = "UC-016", scenario = "A1: 金利指標サービスが応えない")
    void gives_up_after_the_retries_when_the_service_keeps_failing() {
        server.expect(ExpectedCount.times(3), requestTo(BASE_RATE)).andRespond(withServiceUnavailable());

        assertThatThrownBy(client::baseRate).isInstanceOf(RateIndexUnavailableException.class);
        server.verify();
    }

    @Test
    @UseCase(id = "UC-016", scenario = "A1: 金利指標サービスが応えない")
    void gives_up_when_the_service_does_not_answer_in_time() {
        server.expect(ExpectedCount.times(3), requestTo(BASE_RATE))
                .andRespond(withException(new SocketTimeoutException("Read timed out")));

        assertThatThrownBy(client::baseRate).isInstanceOf(RateIndexUnavailableException.class);
        server.verify();
    }

    @Test
    @UseCase(id = "UC-016", scenario = "A1: 金利指標サービスが応えない")
    void does_not_try_again_when_the_service_refuses_the_call() {
        server.expect(ExpectedCount.once(), requestTo(BASE_RATE)).andRespond(withResourceNotFound());

        assertThatThrownBy(client::baseRate).isInstanceOf(RateIndexUnavailableException.class);
        server.verify();
    }

    @Test
    @UseCase(id = "UC-016", scenario = "A1: 金利指標サービスが応えない")
    void treats_an_answer_without_a_base_rate_as_no_answer() {
        server.expect(ExpectedCount.once(), requestTo(BASE_RATE))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(client::baseRate).isInstanceOf(RateIndexUnavailableException.class);
        server.verify();
    }

    @Test
    @UseCase(id = "UC-016", scenario = "A1: 金利指標サービスが応えない")
    void treats_an_unreadable_answer_as_no_answer() {
        server.expect(ExpectedCount.once(), requestTo(BASE_RATE))
                .andRespond(withSuccess("not a base rate", MediaType.APPLICATION_JSON));

        assertThatThrownBy(client::baseRate).isInstanceOf(RateIndexUnavailableException.class);
        server.verify();
    }
}
