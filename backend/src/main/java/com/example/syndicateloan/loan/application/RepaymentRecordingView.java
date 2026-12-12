package com.example.syndicateloan.loan.application;

import com.example.syndicateloan.loan.domain.LoanStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * UC-019 step 2(と A1)、step 9: 返済の入金の記録の画面に示す内容。
 *
 * @param facilityId       ローンのファシリティ
 * @param dealId           ファシリティの組成元の融資案件(記録をやめて戻る先、A5)
 * @param currency         通貨
 * @param today            今日(日本時間)。入金日の上限(BR-003)
 * @param loanStatus       ローンの状態。ローンがまだなければ null
 * @param loanVersion      ローンのバージョン(記録のときに送り返す。A4)。ローンがまだなければ null
 * @param loanShares       今のローンのシェアパイ。ローンがまだなければ空
 * @param principalBalance 今のローンの元本の残高(シェアパイの合計)
 * @param items            入金を記録する行(step 2、BR-008)。なければ空(A1)
 */
public record RepaymentRecordingView(
        long facilityId,
        long dealId,
        String currency,
        LocalDate today,
        @Schema(types = {"string", "null"}) LoanStatus loanStatus,
        @Schema(types = {"integer", "null"}) Integer loanVersion,
        List<DrawdownExecutionView.LoanShare> loanShares,
        BigDecimal principalBalance,
        List<DueItem> items) {

    public RepaymentRecordingView {
        loanShares = List.copyOf(loanShares);
        items = List.copyOf(items);
    }

    /**
     * 入金を記録する、返済予定表の一行。
     *
     * @param scheduleItemId 返済予定表の行(記録のときに送る)
     * @param drawdownId     行のドローダウン
     * @param drawdownDate   ドローダウンの実行日(入金日の下限、BR-003)
     * @param installmentNo  何回目の返済か
     * @param dueDate        返済日
     * @param principal      元本の額
     * @param interest       利息の額
     * @param payment        行の額(元本と利息の合計。BR-001: 入金額はこれに等しい)
     */
    public record DueItem(long scheduleItemId, long drawdownId, LocalDate drawdownDate, int installmentNo,
            LocalDate dueDate, BigDecimal principal, BigDecimal interest, BigDecimal payment) {
    }
}
