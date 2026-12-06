package com.example.syndicateloan.loan.persistence;

import static com.example.syndicateloan.loan.persistence.jooq.generated.Tables.LOAN_;
import static com.example.syndicateloan.loan.persistence.jooq.generated.Tables.LOAN_SHARE;

import com.example.syndicateloan.loan.domain.LoanRepository;
import com.example.syndicateloan.shared.SharePie;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import org.jooq.DSLContext;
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
}
