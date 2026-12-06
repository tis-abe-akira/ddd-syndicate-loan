package com.example.syndicateloan.loan.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * UC-016 step 3、6、7(と A6 step 2): ドローダウンの依頼の確定。業務ルール(A3〜A6、円単位の整数を含む)の検証は
 * サービスがまとめて行い、ここでは形だけを確かめる。
 *
 * @param amount             引き出す額
 * @param purpose            使途
 * @param drawdownDate       実行日
 * @param termMonths         返済期間(月)
 * @param repaymentMethod    返済方法(EQUAL_INSTALLMENT か BULLET_PAYMENT)
 * @param annualInterestRate 年利(%)
 * @param contributions      A6 で指定する、参加金融機関ごとの拠出の依頼額。按分に任せるなら null
 */
public record DrawdownRequest(
        @Schema(types = {"number", "null"}) BigDecimal amount,
        @Schema(types = {"string", "null"}) String purpose,
        @Schema(types = {"string", "null"}, format = "date") LocalDate drawdownDate,
        @Schema(types = {"integer", "null"}) Integer termMonths,
        @Schema(types = {"string", "null"}) String repaymentMethod,
        @Schema(types = {"number", "null"}) BigDecimal annualInterestRate,
        @Schema(types = {"array", "null"}) @Valid List<ContributionRequest> contributions) {

    /**
     * 一つの参加金融機関の拠出の依頼額(A6 step 2)。
     *
     * @param organizationId 参加金融機関
     * @param amount         拠出の依頼額
     */
    public record ContributionRequest(
            @NotNull Long organizationId,
            @Schema(types = {"number", "null"}) BigDecimal amount) {
    }
}
