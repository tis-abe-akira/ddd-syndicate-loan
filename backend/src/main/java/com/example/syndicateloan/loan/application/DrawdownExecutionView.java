package com.example.syndicateloan.loan.application;

import com.example.syndicateloan.loan.domain.ContributionAnswer;
import com.example.syndicateloan.loan.domain.DrawdownStatus;
import com.example.syndicateloan.loan.domain.ExecutionBlocker;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * UC-018 step 2(と A1〜A5、A9、A10)、step 8: ドローダウンの実行の画面に示す内容。
 *
 * @param drawdownId         ドローダウン
 * @param facilityId         引き出し元のファシリティ
 * @param currency           通貨
 * @param status             状態
 * @param version            ドローダウンのバージョン(実行・取り消し・指定し直しのときに送り返す。A7)
 * @param executedAt         実行した日時。実行していなければ null
 * @param amount             引き出す額
 * @param purpose            使途
 * @param drawdownDate       実行日
 * @param annualInterestRate 年利(%)
 * @param termMonths         返済期間(月)
 * @param repaymentMethod    返済方法
 * @param repaymentCycle     返済サイクル
 * @param contributions      参加金融機関ごとの拠出の依頼額と回答(step 2)
 * @param confirmedTotal     確定した拠出額の合計(step 2)
 * @param difference         確定した拠出額の合計 − 引き出す額(A2。負なら足りない額)。回答がそろっていなければ null
 * @param blockedReason      今は実行できない理由(step 4)。実行できるなら null
 * @param respecifiable      今、依頼額を指定し直せる(BR-011: A1 で回答の稟議が否決されたか差し戻された参加金融機関が
 *                           いるか、A2)
 * @param loanVersion        ローンのバージョン(実行のときに送り返す。A7)。ローンがまだなければ null
 * @param loanShares         今のローンのシェアパイ(step 8)。ローンがまだなければ空
 * @param principalBalance   今のローンの元本の残高(シェアパイの合計)
 * @param schedule           ドローダウンの返済予定表(step 8)。実行していなければ空
 */
public record DrawdownExecutionView(
        long drawdownId,
        long facilityId,
        String currency,
        DrawdownStatus status,
        int version,
        @Schema(types = {"string", "null"}, format = "date-time") LocalDateTime executedAt,
        BigDecimal amount,
        String purpose,
        LocalDate drawdownDate,
        BigDecimal annualInterestRate,
        int termMonths,
        String repaymentMethod,
        String repaymentCycle,
        List<AnsweredContribution> contributions,
        BigDecimal confirmedTotal,
        @Schema(types = {"number", "null"}) BigDecimal difference,
        @Schema(types = {"string", "null"}) ExecutionBlocker blockedReason,
        boolean respecifiable,
        @Schema(types = {"integer", "null"}) Integer loanVersion,
        List<LoanShare> loanShares,
        BigDecimal principalBalance,
        List<Installment> schedule) {

    public DrawdownExecutionView {
        contributions = List.copyOf(contributions);
        loanShares = List.copyOf(loanShares);
        schedule = List.copyOf(schedule);
    }

    /**
     * 一つの参加金融機関の拠出と回答。
     *
     * @param organizationId   参加金融機関
     * @param organizationName 参加金融機関の会社名
     * @param requestedAmount  拠出の依頼額
     * @param requestRevision  依頼額の版
     * @param answer           回答(PENDING は未回答)
     * @param confirmedAmount  確定した拠出額。未回答なら null
     * @param contributionRoom 拠出の余地(UC-016 BR-002。A1、A2 で指定し直せる上限)
     * @param approvalStalled  回答が確定しておらず、今の依頼額への回答の稟議が否決されたか差し戻された(A1、BR-011)
     */
    public record AnsweredContribution(
            long organizationId,
            String organizationName,
            BigDecimal requestedAmount,
            int requestRevision,
            ContributionAnswer answer,
            @Schema(types = {"number", "null"}) BigDecimal confirmedAmount,
            BigDecimal contributionRoom,
            boolean approvalStalled) {
    }

    /**
     * ローンのシェアパイの中の、一つの参加金融機関の持分。
     *
     * @param organizationId   参加金融機関
     * @param organizationName 参加金融機関の会社名
     * @param amount           持分(貸している元本)
     */
    public record LoanShare(long organizationId, String organizationName, BigDecimal amount) {
    }

    /**
     * 返済予定表の一行。
     *
     * @param installmentNo 何回目の返済か
     * @param dueDate       返済日
     * @param principal     元本の額
     * @param interest      利息の額
     * @param payment       支払額(元本と利息の合計)
     */
    public record Installment(
            int installmentNo, LocalDate dueDate, BigDecimal principal, BigDecimal interest, BigDecimal payment) {
    }
}
