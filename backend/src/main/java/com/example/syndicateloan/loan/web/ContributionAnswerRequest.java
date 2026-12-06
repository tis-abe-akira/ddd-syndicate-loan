package com.example.syndicateloan.loan.web;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

/**
 * UC-017 step 3、4: 担当者が入力した回答と拠出額。業務ルールはサーバーが確かめる。
 *
 * @param requestRevision step 2 で受け取った依頼額の版
 * @param answer          ACCEPTED(応諾)、DECLINED(辞退)、INCREASED(増額)
 * @param amount          拠出額(円)
 */
public record ContributionAnswerRequest(
        int requestRevision,
        @Schema(types = {"string", "null"}) String answer,
        @Schema(types = {"number", "null"}) BigDecimal amount) {
}
