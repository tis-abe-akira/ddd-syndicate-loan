package com.example.syndicateloan.loan.application;

import com.example.syndicateloan.loan.domain.ContributionAnswer;
import com.example.syndicateloan.loan.domain.ContributionRequest.BlockedReason;
import com.example.syndicateloan.loan.domain.DrawdownStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * UC-017 step 2(と A1): 担当者が開いた、自社への拠出の依頼。
 *
 * @param drawdownId         ドローダウン
 * @param facilityId         引き出し元のファシリティ
 * @param drawdownStatus     ドローダウンの状態
 * @param amount             ドローダウンの額(引き出す額)
 * @param purpose            使途
 * @param drawdownDate       実行日
 * @param annualInterestRate 年利(%)
 * @param termMonths         返済期間(月)
 * @param repaymentMethod    返済方法
 * @param repaymentCycle     返済サイクル
 * @param organizationId     自社(参加金融機関)
 * @param organizationName   自社の会社名
 * @param requestedAmount    自社への拠出の依頼額
 * @param contributionRoom   自社の拠出の余地(BR-002)
 * @param requestRevision    依頼額の版。回答の稟議を起案するときに送り返す
 * @param answer             自社の回答。未回答なら PENDING
 * @param answeredAmount     確定した拠出額。未回答なら null
 * @param approvalRequestId  回答の稟議。稟議にかけていなければ null
 * @param blockedReason      今は回答できない理由(A1)。回答できるなら null
 */
public record ContributionRequestView(
        long drawdownId,
        long facilityId,
        DrawdownStatus drawdownStatus,
        BigDecimal amount,
        String purpose,
        LocalDate drawdownDate,
        BigDecimal annualInterestRate,
        int termMonths,
        String repaymentMethod,
        String repaymentCycle,
        long organizationId,
        String organizationName,
        BigDecimal requestedAmount,
        BigDecimal contributionRoom,
        int requestRevision,
        ContributionAnswer answer,
        @Schema(types = {"number", "null"}) BigDecimal answeredAmount,
        @Schema(types = {"integer", "null"}) Long approvalRequestId,
        @Schema(types = {"string", "null"}) BlockedReason blockedReason) {
}
