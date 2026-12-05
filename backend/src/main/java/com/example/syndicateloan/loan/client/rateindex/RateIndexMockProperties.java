package com.example.syndicateloan.loan.client.rateindex;

import java.math.BigDecimal;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * 金利指標サービスのモックのふるまい(C-011、ADR-005)。遅延とエラーを設定で切り替える。
 *
 * @param rate  返す基準金利(年利、%)
 * @param delay 応答までの遅延。読み取りのタイムアウトより長くすると、時間内に応えない(UC-016 A1)
 * @param error true なら 503 を返す(UC-016 A1)
 */
@ConfigurationProperties("syndicate-loan.mock.rate-index")
record RateIndexMockProperties(
        @DefaultValue("0.5") BigDecimal rate,
        @DefaultValue("0ms") Duration delay,
        @DefaultValue("false") boolean error) {
}
