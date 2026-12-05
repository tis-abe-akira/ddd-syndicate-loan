package com.example.syndicateloan.loan.client.rateindex;

import io.swagger.v3.oas.annotations.Hidden;
import java.math.BigDecimal;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 金利指標サービスのモック(C-011、ADR-005)。dev と test のプロファイルだけで動く、アプリの中の開発用のエンドポイント。
 * アダプタ({@link RateIndexRestClient})は、本物と同じように HTTP でここを呼ぶ。このアプリの API ではないので、
 * OpenAPI の文書には載せない。
 */
@Hidden
@RestController
@Profile({"dev", "test"})
@RequestMapping("/mock/rate-index")
@EnableConfigurationProperties(RateIndexMockProperties.class)
class RateIndexMockController {

    private final RateIndexMockProperties properties;

    RateIndexMockController(RateIndexMockProperties properties) {
        this.properties = properties;
    }

    @GetMapping("/base-rate")
    ResponseEntity<BaseRateBody> baseRate() throws InterruptedException {
        if (!properties.delay().isZero()) {
            Thread.sleep(properties.delay());
        }
        if (properties.error()) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build();
        }
        return ResponseEntity.ok(new BaseRateBody(properties.rate()));
    }

    /** モックの応答。 */
    record BaseRateBody(BigDecimal rate) {
    }
}
