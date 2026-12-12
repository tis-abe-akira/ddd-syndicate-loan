package com.example.syndicateloan.loan.domain;

import com.example.syndicateloan.shared.BusinessRuleException;
import com.example.syndicateloan.shared.SharePie;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import java.util.Objects;

/**
 * ファシリティから引き出された元本の残高(ADR-001)。ファシリティごとに一つで、参加金融機関ごとの持分を
 * シェアパイで持つ。元本の残高はシェアパイの合計で、別に持たない。
 *
 * @param id         記録する前は null
 * @param facilityId ファシリティ
 * @param status     状態
 * @param sharePie   ローンのシェアパイ(参加金融機関ごとの、貸している元本)
 * @param version    楽観的排他制御のバージョン。記録する前は 0
 */
public record Loan(Long id, long facilityId, LoanStatus status, SharePie sharePie, int version) {

    public Loan {
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(sharePie, "sharePie");
    }

    /**
     * UC-018 BR-003: 初回のドローダウンの実行で作るローン(まだ記録していない)。シェアパイは空で、まだ引き出して
     * いないので DRAFT。{@link #drawdown} で返済中(ACTIVE)になる。
     */
    public static Loan open(long facilityId) {
        return new Loan(null, facilityId, LoanStatus.DRAFT, new SharePie(Map.of()), 0);
    }

    /** 元本の残高(シェアパイの合計)。 */
    public BigDecimal principalBalance() {
        return sharePie.total();
    }

    /**
     * UC-018 step 5: 確定した拠出額をローンのシェアパイに足したローン。id とバージョンは変えない(記録するときに、
     * 読んだときのバージョンと比べる)。
     *
     * @param contributions    参加金融機関ごとの確定した拠出額
     * @param facilitySharePie ファシリティのシェアパイ
     * @throws BusinessRuleException 足すと、ある参加金融機関のローンの持分がファシリティの持分を超えるとき
     */
    public Loan drawdown(SharePie contributions, SharePie facilitySharePie) {
        // UC-018 BR-004: Each participant's loan share grows by its confirmed contribution.
        SharePie drawn = sharePie.plus(contributions);
        // UC-018 BR-004: A loan share never exceeds the participant's facility share.
        drawn.shares().forEach((organizationId, amount) -> {
            if (amount.compareTo(facilitySharePie.shareOf(organizationId)) > 0) {
                throw new BusinessRuleException(
                        "拠出を足すと、ローンの持分がファシリティの持分を超える参加金融機関があるため、実行できません。");
            }
        });
        return new Loan(id, facilityId, statusAfterDrawdown(drawn), drawn, version);
    }

    /**
     * UC-019 step 7、8: 入金の元本の配分をシェアパイから引き、状態を入金後の状態にしたローン。id とバージョンは
     * 変えない(記録するときに、読んだときのバージョンと比べる)。
     *
     * @param repayment 記録する入金
     * @param schedule  入金を記録した後の、ローンの返済予定表
     * @param today     今日(日本時間)
     * @throws com.example.syndicateloan.shared.BusinessRuleException 元本の配分が持分を超える参加金融機関があるとき
     */
    public Loan repaid(Repayment repayment, LoanRepaymentSchedule schedule, LocalDate today) {
        // UC-019 BR-005: Only the principal comes off the loan shares, not the interest.
        SharePie remaining = sharePie.minus(repayment.principalDistribution());
        return new Loan(id, facilityId, statusAfterRepayment(remaining, schedule, today), remaining, version);
    }

    private LoanStatus statusAfterRepayment(SharePie remaining, LoanRepaymentSchedule schedule, LocalDate today) {
        // UC-019 BR-006: Paid off once the balance is 0 yen and every schedule row is paid.
        if (remaining.total().signum() == 0 && schedule.allPaid()) {
            return LoanStatus.COMPLETED;
        }
        // UC-019 BR-006: An overdue loan is repaid again once no past-due row is unpaid.
        if (status == LoanStatus.OVERDUE && !schedule.hasPastDueUnpaid(today)) {
            return LoanStatus.ACTIVE;
        }
        return status;
    }

    private LoanStatus statusAfterDrawdown(SharePie drawn) {
        // UC-018 BR-003: The first execution makes the loan being repaid (#102).
        if (status == LoanStatus.DRAFT) {
            return LoanStatus.ACTIVE;
        }
        // UC-018 BR-009: A paid-off loan is being repaid again once its balance is above zero.
        if (status == LoanStatus.COMPLETED && drawn.total().signum() > 0) {
            return LoanStatus.ACTIVE;
        }
        return status;
    }
}
