package com.example.syndicateloan.loan.client.rateindex;

import java.time.Duration;
import java.util.Objects;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 金利指標サービスへの接続(ADR-004、ADR-005)。リトライの回数と間隔({@code max-retries}、{@code retry-delay})は
 * {@link RateIndexRestClient} の {@code @Retryable} が読む。
 *
 * @param baseUrl        接続先。dev と test ではアプリの中のモック
 * @param connectTimeout 接続のタイムアウト
 * @param readTimeout    読み取りのタイムアウト
 */
@ConfigurationProperties("syndicate-loan.rate-index")
public record RateIndexProperties(String baseUrl, Duration connectTimeout, Duration readTimeout) {

    public RateIndexProperties {
        Objects.requireNonNull(baseUrl, "syndicate-loan.rate-index.base-url");
        Objects.requireNonNull(connectTimeout, "syndicate-loan.rate-index.connect-timeout");
        Objects.requireNonNull(readTimeout, "syndicate-loan.rate-index.read-timeout");
    }
}
