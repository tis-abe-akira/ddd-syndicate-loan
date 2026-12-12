package com.example.syndicateloan.loan.domain;

import com.example.syndicateloan.shared.SharePie;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/**
 * UC-019: 返済予定表の一行に対応させて記録する、借り手からの元本・利息の入金(REPAYMENT)と、参加金融機関ごとの配分
 * (REPAYMENT_DISTRIBUTION)。
 *
 * @param id                    記録する前は null
 * @param loanId                返済先のローン
 * @param scheduleItemId        対応する返済予定表の行
 * @param receivedOn            入金日
 * @param principal             元本の額(行の元本)
 * @param interest              利息の額(行の利息)
 * @param principalDistribution 参加金融機関ごとの元本の配分
 * @param interestDistribution  参加金融機関ごとの利息の配分(参加金融機関は元本の配分と同じ)
 * @param recordedBy            記録したリード銀行の担当者
 * @param recordedAt            記録した日時
 */
public record Repayment(
        Long id,
        long loanId,
        long scheduleItemId,
        LocalDate receivedOn,
        BigDecimal principal,
        BigDecimal interest,
        SharePie principalDistribution,
        SharePie interestDistribution,
        long recordedBy,
        LocalDateTime recordedAt) {

    public Repayment {
        Objects.requireNonNull(receivedOn, "receivedOn");
        Objects.requireNonNull(principal, "principal");
        Objects.requireNonNull(interest, "interest");
        Objects.requireNonNull(principalDistribution, "principalDistribution");
        Objects.requireNonNull(interestDistribution, "interestDistribution");
        // UC-019 BR-007: Who recorded the repayment, and when.
        Objects.requireNonNull(recordedAt, "recordedAt");
        // UC-019 Success Postconditions (NFR-001): each distribution adds up to its amount, to the yen.
        if (principalDistribution.total().compareTo(principal) != 0
                || interestDistribution.total().compareTo(interest) != 0) {
            throw new IllegalArgumentException("The distributions do not add up to the repayment");
        }
        if (!principalDistribution.shares().keySet().equals(interestDistribution.shares().keySet())) {
            throw new IllegalArgumentException("The principal and the interest go to the same participants");
        }
    }

    /**
     * UC-019 step 6: 行の元本と利息を、入金時点のローンのシェアパイでそれぞれ按分した入金(まだ記録していない)。
     *
     * @param loan              入金時点のローン
     * @param item              入金を記録する行
     * @param receivedOn        入金日
     * @param recordedBy        記録する担当者
     * @param recordedAt        記録する日時
     * @param registrationOrder ローンのシェアパイの参加金融機関を、登録の古い順に並べたもの(端数の配り先の最後の決め手)
     */
    public static Repayment of(Loan loan, RepaymentScheduleItem item, LocalDate receivedOn, long recordedBy,
            LocalDateTime recordedAt, List<Long> registrationOrder) {
        if (loan.principalBalance().signum() == 0) {
            // UC-019 BR-008: the balance is above zero while a row is unpaid (the last row holds the rest).
            throw new IllegalStateException("A loan without a balance has no unpaid schedule item: " + loan.id());
        }
        long loanId = Objects.requireNonNull(loan.id(), "A repayment goes to a recorded loan");
        SharePie pie = loan.sharePie();
        // UC-019 BR-004: Principal and interest each by the loan's pie at receipt (UC-016 BR-005).
        SharePie principal = pie.apportion(item.principal(), registrationOrder);
        SharePie interest = pie.apportion(item.interest(), registrationOrder);
        return new Repayment(null, loanId, item.id(), receivedOn, item.principal(), item.interest(), principal,
                interest, recordedBy, recordedAt);
    }
}
