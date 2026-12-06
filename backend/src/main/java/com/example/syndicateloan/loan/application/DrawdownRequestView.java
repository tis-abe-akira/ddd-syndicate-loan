package com.example.syndicateloan.loan.application;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * UC-016 step 2(と A2): ドローダウンの依頼を始めたときに示す内容。
 *
 * @param facilityId        ファシリティ
 * @param currency          通貨
 * @param commitmentAmount  コミットメント額
 * @param startDate         引き出せる期間の初日
 * @param endDate           引き出せる期間の末日
 * @param availableAmount   利用可能額(BR-001)
 * @param participants      参加金融機関と、その持分と拠出の余地(BR-002)
 * @param blockedReason     依頼できない理由。依頼できるなら null
 * @param requestedDrawdown 依頼中のドローダウン(A2)。なければ null
 */
public record DrawdownRequestView(
        long facilityId,
        String currency,
        BigDecimal commitmentAmount,
        LocalDate startDate,
        LocalDate endDate,
        BigDecimal availableAmount,
        List<Participant> participants,
        @Schema(types = {"string", "null"}) BlockedReason blockedReason,
        @Schema(types = {"object", "null"}) RequestedDrawdown requestedDrawdown) {

    public DrawdownRequestView {
        participants = List.copyOf(participants);
    }

    /** 依頼できない理由。 */
    public enum BlockedReason {
        /** ファシリティが FIXED でない(前提条件を満たさない)。 */
        FACILITY_NOT_FIXED,
        /** A2: 依頼中のドローダウンがすでにある。 */
        DRAWDOWN_REQUESTED
    }

    /**
     * 参加金融機関。
     *
     * @param organizationId   参加金融機関
     * @param organizationName 参加金融機関の会社名
     * @param facilityShare    ファシリティの持分
     * @param loanShare        ローンの持分。ローンがまだなければ0円
     * @param contributionRoom 拠出の余地(BR-002)
     */
    public record Participant(
            long organizationId,
            String organizationName,
            BigDecimal facilityShare,
            BigDecimal loanShare,
            BigDecimal contributionRoom) {
    }

    /**
     * 依頼中のドローダウン(A2)。
     *
     * @param id                 ドローダウン
     * @param amount             引き出す額
     * @param purpose            使途
     * @param drawdownDate       実行日
     * @param annualInterestRate 年利(%)
     * @param termMonths         返済期間(月)
     * @param repaymentMethod    返済方法
     * @param repaymentCycle     返済サイクル
     * @param contributions      参加金融機関ごとの拠出の依頼額
     */
    public record RequestedDrawdown(
            long id,
            BigDecimal amount,
            String purpose,
            LocalDate drawdownDate,
            BigDecimal annualInterestRate,
            int termMonths,
            String repaymentMethod,
            String repaymentCycle,
            List<Contribution> contributions) {

        public RequestedDrawdown {
            contributions = List.copyOf(contributions);
        }
    }

    /**
     * 参加金融機関への拠出の依頼額。
     *
     * @param organizationId   参加金融機関
     * @param organizationName 参加金融機関の会社名
     * @param requestedAmount  拠出の依頼額
     */
    public record Contribution(long organizationId, String organizationName, BigDecimal requestedAmount) {
    }
}
