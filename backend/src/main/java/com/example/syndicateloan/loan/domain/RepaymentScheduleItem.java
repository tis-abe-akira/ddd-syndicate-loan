package com.example.syndicateloan.loan.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

/**
 * UC-019: ローンの返済予定表の一行(REPAYMENT_SCHEDULE_ITEM)と、その入金を記録したか。
 *
 * @param id            返済予定表の行
 * @param drawdownId    行のドローダウン
 * @param drawdownDate  ドローダウンの実行日
 * @param installmentNo 何回目の返済か
 * @param dueDate       返済日(BR-003: 入金日の下限)
 * @param principal     元本の額
 * @param interest      利息の額
 * @param paid          入金を記録した(BR-002)
 */
public record RepaymentScheduleItem(
        long id,
        long drawdownId,
        LocalDate drawdownDate,
        int installmentNo,
        LocalDate dueDate,
        BigDecimal principal,
        BigDecimal interest,
        boolean paid) {

    public RepaymentScheduleItem {
        Objects.requireNonNull(drawdownDate, "drawdownDate");
        Objects.requireNonNull(dueDate, "dueDate");
        Objects.requireNonNull(principal, "principal");
        Objects.requireNonNull(interest, "interest");
        if (installmentNo < 1 || principal.signum() < 0 || interest.signum() < 0) {
            throw new IllegalArgumentException("Invalid schedule item " + id);
        }
    }

    /** 行の額(元本と利息の合計)。BR-001: 入金額はこれに等しい。 */
    public BigDecimal payment() {
        return principal.add(interest);
    }

    /** 入金を記録した行。 */
    RepaymentScheduleItem markedPaid() {
        return new RepaymentScheduleItem(id, drawdownId, drawdownDate, installmentNo, dueDate, principal, interest, true);
    }
}
