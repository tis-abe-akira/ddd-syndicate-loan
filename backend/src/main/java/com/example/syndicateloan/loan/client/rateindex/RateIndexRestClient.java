package com.example.syndicateloan.loan.client.rateindex;

import com.example.syndicateloan.loan.RateIndexUnavailableException;
import com.example.syndicateloan.loan.domain.BaseRate;
import com.example.syndicateloan.loan.domain.RateIndexClient;
import java.math.BigDecimal;
import org.springframework.resilience.annotation.Retryable;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * {@link RateIndexClient} の HTTP のアダプタ。dev と test では、アプリの中のモック({@link RateIndexMockController})を
 * 呼ぶ(ADR-005)。契約(OpenAPI)はまだ無く、形はモックに合わせてこちらで決めた。
 *
 * <p>{@code GET {base-url}/base-rate} → 200 {@code {"rate": 年利(%)}}。
 *
 * <p>一時的な失敗(応答が時間内に来ない、接続できない、5xx)はリトライする(ADR-004)。{@code @Retryable} はクラスに
 * 付ける。メソッドに付けると、インターフェースのプロキシ(JDK のプロキシ)ではリトライの指定が見つからない。
 */
@Retryable(includes = RateIndexRestClient.TransientFailure.class,
        maxRetriesString = "${syndicate-loan.rate-index.max-retries}",
        delayString = "${syndicate-loan.rate-index.retry-delay}")
public class RateIndexRestClient implements RateIndexClient {

    private final RestClient restClient;

    RateIndexRestClient(RestClient restClient) {
        this.restClient = restClient;
    }

    /**
     * UC-016 step 5: 基準金利を得る。一時的な失敗はリトライし(ADR-004)、それでも得られなければ A1。
     */
    @Override
    public BaseRate baseRate() {
        BaseRateResponse response;
        try {
            response = restClient.get().uri("/base-rate").retrieve().body(BaseRateResponse.class);
        } catch (ResourceAccessException | HttpServerErrorException e) {
            // UC-016 A1: no answer in time, no connection, or a server error — worth another try.
            throw new TransientFailure(e);
        } catch (RestClientException e) {
            // UC-016 A1: the service refused the call or answered something unreadable.
            throw new RateIndexUnavailableException(e);
        }
        if (response == null || response.rate() == null) {
            // UC-016 A1: the service answered without a base rate.
            throw new RateIndexUnavailableException(null);
        }
        return new BaseRate(response.rate());
    }

    /** 金利指標サービスの応答。 */
    record BaseRateResponse(BigDecimal rate) {
    }

    /** リトライする一時的な失敗。リトライしても続けば、そのまま A1 として呼び出し側に届く。 */
    static final class TransientFailure extends RateIndexUnavailableException {

        TransientFailure(Throwable cause) {
            super(cause);
        }
    }
}
