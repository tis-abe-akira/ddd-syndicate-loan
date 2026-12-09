package com.example.syndicateloan.loan.persistence;

import static com.example.syndicateloan.loan.persistence.jooq.generated.Tables.LOAN_;
import static com.example.syndicateloan.loan.persistence.jooq.generated.Tables.LOAN_SHARE;

import com.example.syndicateloan.loan.domain.Loan;
import com.example.syndicateloan.loan.domain.LoanRepository;
import com.example.syndicateloan.loan.domain.LoanStatus;
import com.example.syndicateloan.shared.ConcurrentChangeException;
import com.example.syndicateloan.shared.SharePie;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import org.jooq.DSLContext;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** {@link LoanRepository} の jOOQ のアダプタ。 */
@Repository
@Transactional(readOnly = true)
public class JooqLoanRepository implements LoanRepository {

    private final DSLContext ctx;

    public JooqLoanRepository(DSLContext ctx) {
        this.ctx = ctx;
    }

    @Override
    public SharePie findSharePieByFacilityId(long facilityId) {
        Map<Long, BigDecimal> shares = new LinkedHashMap<>();
        ctx.select(LOAN_SHARE.ORGANIZATION_ID, LOAN_SHARE.AMOUNT)
                .from(LOAN_SHARE)
                .join(LOAN_).on(LOAN_.ID.eq(LOAN_SHARE.LOAN_ID))
                .where(LOAN_.FACILITY_ID.eq(facilityId))
                .orderBy(LOAN_SHARE.ORGANIZATION_ID)
                .forEach(row -> shares.put(row.value1(), BigDecimal.valueOf(row.value2())));
        return new SharePie(shares);
    }

    @Override
    public Optional<Loan> findByFacilityId(long facilityId) {
        return ctx.selectFrom(LOAN_)
                // UC-018 BR-003: A facility has one loan.
                .where(LOAN_.FACILITY_ID.eq(facilityId))
                .fetchOptional()
                .map(row -> new Loan(row.getId(), row.getFacilityId(), LoanStatus.valueOf(row.getStatus()),
                        findSharePieByFacilityId(facilityId), row.getVersion()));
    }

    @Override
    @Transactional
    public void save(Loan loan) {
        long loanId;
        if (loan.id() == null) {
            try {
                loanId = ctx.insertInto(LOAN_)
                        .set(LOAN_.FACILITY_ID, loan.facilityId())
                        .set(LOAN_.STATUS, loan.status().name())
                        .set(LOAN_.VERSION, 0)
                        .returning(LOAN_.ID)
                        .fetchSingle(LOAN_.ID);
            } catch (DuplicateKeyException e) {
                // UC-018 BR-003 (A7): another operation made the facility's loan first.
                throw new ConcurrentChangeException("ローンが、別の操作で作られました。");
            }
        } else {
            loanId = loan.id();
            int updated = ctx.update(LOAN_)
                    .set(LOAN_.STATUS, loan.status().name())
                    .set(LOAN_.VERSION, LOAN_.VERSION.plus(1))
                    .where(LOAN_.ID.eq(loanId))
                    // UC-018 A7 (NFR-003): the loan has not changed since it was read.
                    .and(LOAN_.VERSION.eq(loan.version()))
                    .execute();
            if (updated == 0) {
                throw new ConcurrentChangeException("ローンが、別の操作で変わりました。");
            }
        }
        for (var share : loan.sharePie().shares().entrySet()) {
            ctx.insertInto(LOAN_SHARE)
                    .set(LOAN_SHARE.LOAN_ID, loanId)
                    .set(LOAN_SHARE.ORGANIZATION_ID, share.getKey())
                    .set(LOAN_SHARE.AMOUNT, share.getValue().longValueExact())
                    .onConflict(LOAN_SHARE.LOAN_ID, LOAN_SHARE.ORGANIZATION_ID)
                    .doUpdate()
                    .set(LOAN_SHARE.AMOUNT, share.getValue().longValueExact())
                    .execute();
        }
    }
}
