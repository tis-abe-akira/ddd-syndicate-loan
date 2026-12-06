package com.example.syndicateloan.loan.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.List;

/**
 * UC-017 step 5: 回答の稟議の申請。稟議の中身(経路属性・条件)はサーバーが回答から組み立てるので、送らない。
 *
 * @param requestRevision  step 2 で受け取った依頼額の版
 * @param answer           ACCEPTED(応諾)、DECLINED(辞退)、INCREASED(増額)
 * @param amount           拠出額(円)
 * @param routeRuleId      経路の案を出した規則
 * @param routeRuleVersion 規則のバージョン
 * @param title            件名
 * @param body             本文
 * @param steps            起案者が直した承認経路
 */
public record ContributionApprovalRequest(
        int requestRevision,
        @Schema(types = {"string", "null"}) String answer,
        @Schema(types = {"number", "null"}) BigDecimal amount,
        long routeRuleId,
        int routeRuleVersion,
        @Schema(types = {"string", "null"}) String title,
        @Schema(types = {"string", "null"}) String body,
        @NotNull @Valid List<ContributionApprovalStepRequest> steps) {

    /**
     * 承認経路の一つの段に入れた利用者。
     *
     * @param kind   CONSULTATION、MAIN、REPORT
     * @param order  メイントラックの中の順番。メイントラック以外は null
     * @param userId 利用者。空なら null
     */
    public record ContributionApprovalStepRequest(
            @NotNull String kind,
            @Schema(types = {"integer", "null"}) Integer order,
            @Schema(types = {"integer", "null"}) Long userId) {
    }
}
