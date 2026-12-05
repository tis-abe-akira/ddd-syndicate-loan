package com.example.syndicateloan.loan.domain;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * 金利指標サービスから得た基準金利(UC-016 step 5)。年利を決める参考で、年利そのものではない(BR-009)。
 *
 * @param rate 基準金利(年利、%)
 */
public record BaseRate(BigDecimal rate) {

    public BaseRate {
        Objects.requireNonNull(rate, "rate");
    }
}
