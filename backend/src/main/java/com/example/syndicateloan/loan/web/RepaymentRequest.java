package com.example.syndicateloan.loan.web;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * UC-019 step 3、4: 入金の記録の確定。業務ルール(BR-001〜BR-003、BR-008、円単位の整数を含む)の検証はサービスが
 * まとめて行い、ここでは形だけを確かめる。
 *
 * @param loanVersion    step 2 で受け取ったローンのバージョン(A4)。ローンがなかったなら null
 * @param scheduleItemId 選んだ返済予定表の行
 * @param receivedOn     入金日
 * @param amount         入金額
 */
public record RepaymentRequest(
        @Schema(types = {"integer", "null"}) Integer loanVersion,
        @Schema(types = {"integer", "null"}) Long scheduleItemId,
        @Schema(types = {"string", "null"}, format = "date") LocalDate receivedOn,
        @Schema(types = {"number", "null"}) BigDecimal amount) {
}
