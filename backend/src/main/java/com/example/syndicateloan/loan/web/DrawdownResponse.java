package com.example.syndicateloan.loan.web;

import com.example.syndicateloan.loan.domain.Drawdown;
import com.example.syndicateloan.loan.domain.DrawdownTerms;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * UC-016 step 10、11: 依頼中として記録したドローダウンと、各参加金融機関への拠出の依頼額。
 *
 * @param id                 ドローダウン
 * @param facilityId         ファシリティ
 * @param status             状態
 * @param amount             引き出す額
 * @param purpose            使途
 * @param drawdownDate       実行日
 * @param annualInterestRate 年利(%)
 * @param termMonths         返済期間(月)
 * @param repaymentMethod    返済方法
 * @param repaymentCycle     返済サイクル
 * @param contributions      参加金融機関ごとの拠出の依頼額
 */
public record DrawdownResponse(
        long id,
        long facilityId,
        String status,
        BigDecimal amount,
        String purpose,
        LocalDate drawdownDate,
        BigDecimal annualInterestRate,
        int termMonths,
        String repaymentMethod,
        String repaymentCycle,
        List<ContributionResponse> contributions) {

    static DrawdownResponse of(Drawdown drawdown, Map<Long, String> names) {
        DrawdownTerms terms = drawdown.terms();
        return new DrawdownResponse(
                drawdown.id(),
                drawdown.facilityId(),
                drawdown.status().name(),
                terms.amount(),
                terms.purpose(),
                terms.drawdownDate(),
                terms.annualInterestRate(),
                terms.termMonths(),
                terms.repaymentMethod().name(),
                terms.repaymentCycle().name(),
                drawdown.contributions().shares().entrySet().stream()
                        .map(e -> new ContributionResponse(e.getKey(), names.get(e.getKey()), e.getValue()))
                        .toList());
    }

    /**
     * 一つの参加金融機関への拠出の依頼額。
     *
     * @param organizationId   参加金融機関
     * @param organizationName 参加金融機関の会社名
     * @param requestedAmount  拠出の依頼額
     */
    public record ContributionResponse(long organizationId, String organizationName, BigDecimal requestedAmount) {
    }
}
