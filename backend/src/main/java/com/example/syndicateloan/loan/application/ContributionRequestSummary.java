package com.example.syndicateloan.loan.application;

import com.example.syndicateloan.loan.domain.ContributionAnswer;
import com.example.syndicateloan.loan.domain.ContributionRequest.BlockedReason;
import com.example.syndicateloan.loan.domain.DrawdownStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * UC-017 step 1: 自社に届いている拠出の依頼の一覧の一行(#92)。
 *
 * @param drawdownId        ドローダウン
 * @param facilityId        引き出し元のファシリティ
 * @param drawdownStatus    ドローダウンの状態
 * @param amount            ドローダウンの額(引き出す額)
 * @param drawdownDate      実行日
 * @param requestedAmount   自社への拠出の依頼額
 * @param answer            自社の回答。未回答なら PENDING
 * @param answeredAmount    確定した拠出額。未回答なら null
 * @param approvalRequestId 回答の稟議。稟議にかけていなければ null
 * @param blockedReason     今は回答できない理由(A1)。回答できるなら null
 */
public record ContributionRequestSummary(
        long drawdownId,
        long facilityId,
        DrawdownStatus drawdownStatus,
        BigDecimal amount,
        LocalDate drawdownDate,
        BigDecimal requestedAmount,
        ContributionAnswer answer,
        @Schema(types = {"number", "null"}) BigDecimal answeredAmount,
        @Schema(types = {"integer", "null"}) Long approvalRequestId,
        @Schema(types = {"string", "null"}) BlockedReason blockedReason) {
}
