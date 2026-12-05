package com.example.syndicateloan.loan.web;

import java.math.BigDecimal;

/**
 * UC-016 step 5: 金利指標サービスから得た基準金利。年利を決める参考(BR-009)。
 *
 * @param rate 基準金利(年利、%)
 */
public record BaseRateResponse(BigDecimal rate) {
}
