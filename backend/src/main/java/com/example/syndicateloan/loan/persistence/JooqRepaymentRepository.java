package com.example.syndicateloan.loan.persistence;

import static com.example.syndicateloan.loan.persistence.jooq.generated.Tables.DRAWDOWN;
import static com.example.syndicateloan.loan.persistence.jooq.generated.Tables.REPAYMENT;
import static com.example.syndicateloan.loan.persistence.jooq.generated.Tables.REPAYMENT_DISTRIBUTION;
import static com.example.syndicateloan.loan.persistence.jooq.generated.Tables.REPAYMENT_SCHEDULE_ITEM;

import com.example.syndicateloan.loan.domain.DrawdownStatus;
import com.example.syndicateloan.loan.domain.LoanRepaymentSchedule;
import com.example.syndicateloan.loan.domain.Repayment;
import com.example.syndicateloan.loan.domain.RepaymentRepository;
import com.example.syndicateloan.loan.domain.RepaymentScheduleItem;
import com.example.syndicateloan.shared.ConcurrentChangeException;
import java.math.BigDecimal;
import org.jooq.DSLContext;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** {@link RepaymentRepository} の jOOQ のアダプタ。 */
@Repository
@Transactional(readOnly = true)
public class JooqRepaymentRepository implements RepaymentRepository {

    private final DSLContext ctx;

    public JooqRepaymentRepository(DSLContext ctx) {
        this.ctx = ctx;
    }

    @Override
    public LoanRepaymentSchedule findSchedule(long facilityId) {
        return new LoanRepaymentSchedule(ctx.select(REPAYMENT_SCHEDULE_ITEM.fields())
                .select(DRAWDOWN.DRAWDOWN_DATE, REPAYMENT.ID)
                .from(REPAYMENT_SCHEDULE_ITEM)
                .join(DRAWDOWN).on(DRAWDOWN.ID.eq(REPAYMENT_SCHEDULE_ITEM.DRAWDOWN_ID))
                // UC-019 BR-002: A row with a repayment is paid.
                .leftJoin(REPAYMENT).on(REPAYMENT.SCHEDULE_ITEM_ID.eq(REPAYMENT_SCHEDULE_ITEM.ID))
                .where(DRAWDOWN.FACILITY_ID.eq(facilityId))
                .and(DRAWDOWN.STATUS.eq(DrawdownStatus.EXECUTED.name()))
                .orderBy(DRAWDOWN.ID, REPAYMENT_SCHEDULE_ITEM.INSTALLMENT_NO)
                .fetch(row -> new RepaymentScheduleItem(
                        row.get(REPAYMENT_SCHEDULE_ITEM.ID),
                        row.get(REPAYMENT_SCHEDULE_ITEM.DRAWDOWN_ID),
                        row.get(DRAWDOWN.DRAWDOWN_DATE),
                        row.get(REPAYMENT_SCHEDULE_ITEM.INSTALLMENT_NO),
                        row.get(REPAYMENT_SCHEDULE_ITEM.DUE_DATE),
                        BigDecimal.valueOf(row.get(REPAYMENT_SCHEDULE_ITEM.PRINCIPAL)),
                        BigDecimal.valueOf(row.get(REPAYMENT_SCHEDULE_ITEM.INTEREST)),
                        row.get(REPAYMENT.ID) != null)));
    }

    @Override
    @Transactional
    public Repayment insert(Repayment repayment) {
        long id;
        try {
            id = ctx.insertInto(REPAYMENT)
                    .set(REPAYMENT.LOAN_ID, repayment.loanId())
                    .set(REPAYMENT.SCHEDULE_ITEM_ID, repayment.scheduleItemId())
                    .set(REPAYMENT.RECEIVED_ON, repayment.receivedOn())
                    .set(REPAYMENT.PRINCIPAL, repayment.principal().longValueExact())
                    .set(REPAYMENT.INTEREST, repayment.interest().longValueExact())
                    .set(REPAYMENT.RECORDED_BY, repayment.recordedBy())
                    .set(REPAYMENT.RECORDED_AT, repayment.recordedAt())
                    .returning(REPAYMENT.ID)
                    .fetchSingle(REPAYMENT.ID);
        } catch (DuplicateKeyException e) {
            // UC-019 BR-002 (A4): another operation recorded the row's repayment first.
            throw new ConcurrentChangeException("返済予定表の行の入金が、別の操作で記録されました。");
        }
        var insert = ctx.insertInto(REPAYMENT_DISTRIBUTION,
                REPAYMENT_DISTRIBUTION.REPAYMENT_ID, REPAYMENT_DISTRIBUTION.ORGANIZATION_ID,
                REPAYMENT_DISTRIBUTION.PRINCIPAL, REPAYMENT_DISTRIBUTION.INTEREST);
        for (var share : repayment.principalDistribution().shares().entrySet()) {
            long organizationId = share.getKey();
            insert = insert.values(id, organizationId, share.getValue().longValueExact(),
                    repayment.interestDistribution().shareOf(organizationId).longValueExact());
        }
        insert.execute();
        return new Repayment(id, repayment.loanId(), repayment.scheduleItemId(), repayment.receivedOn(),
                repayment.principal(), repayment.interest(), repayment.principalDistribution(),
                repayment.interestDistribution(), repayment.recordedBy(), repayment.recordedAt());
    }
}
