package com.example.syndicateloan.loan.persistence;

import static com.example.syndicateloan.loan.persistence.jooq.generated.Tables.DRAWDOWN;
import static com.example.syndicateloan.loan.persistence.jooq.generated.Tables.DRAWDOWN_CONTRIBUTION;

import com.example.syndicateloan.loan.domain.Drawdown;
import com.example.syndicateloan.loan.domain.DrawdownRepository;
import com.example.syndicateloan.loan.domain.DrawdownStatus;
import com.example.syndicateloan.loan.domain.DrawdownTerms;
import com.example.syndicateloan.loan.domain.RepaymentMethod;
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

/** {@link DrawdownRepository} の jOOQ のアダプタ。 */
@Repository
@Transactional(readOnly = true)
public class JooqDrawdownRepository implements DrawdownRepository {

    /** 拠出の依頼に、まだ回答していない。 */
    private static final String PENDING = "PENDING";

    private final DSLContext ctx;

    public JooqDrawdownRepository(DSLContext ctx) {
        this.ctx = ctx;
    }

    @Override
    public Optional<Drawdown> findRequestedByFacilityId(long facilityId) {
        return ctx.selectFrom(DRAWDOWN)
                .where(DRAWDOWN.FACILITY_ID.eq(facilityId))
                // UC-016 BR-007: A facility has at most one requested drawdown at a time.
                .and(DRAWDOWN.STATUS.eq(DrawdownStatus.REQUESTED.name()))
                .fetchOptional()
                .map(row -> new Drawdown(
                        row.getId(),
                        row.getFacilityId(),
                        new DrawdownTerms(
                                BigDecimal.valueOf(row.getAmount()),
                                row.getPurpose(),
                                row.getDrawdownDate(),
                                row.getAnnualInterestRate(),
                                row.getTermMonths(),
                                RepaymentMethod.valueOf(row.getRepaymentMethod())),
                        contributions(row.getId()),
                        DrawdownStatus.valueOf(row.getStatus()),
                        row.getVersion()));
    }

    @Override
    @Transactional
    public Drawdown insert(Drawdown drawdown) {
        DrawdownTerms terms = drawdown.terms();
        long id;
        try {
            id = ctx.insertInto(DRAWDOWN)
                    .set(DRAWDOWN.FACILITY_ID, drawdown.facilityId())
                    .set(DRAWDOWN.AMOUNT, terms.amount().longValueExact())
                    .set(DRAWDOWN.PURPOSE, terms.purpose())
                    .set(DRAWDOWN.ANNUAL_INTEREST_RATE, terms.annualInterestRate())
                    .set(DRAWDOWN.DRAWDOWN_DATE, terms.drawdownDate())
                    .set(DRAWDOWN.TERM_MONTHS, terms.termMonths())
                    .set(DRAWDOWN.REPAYMENT_CYCLE, terms.repaymentCycle().name())
                    .set(DRAWDOWN.REPAYMENT_METHOD, terms.repaymentMethod().name())
                    .set(DRAWDOWN.STATUS, drawdown.status().name())
                    .set(DRAWDOWN.VERSION, 0)
                    .returning(DRAWDOWN.ID)
                    .fetchSingle(DRAWDOWN.ID);
        } catch (DuplicateKeyException e) {
            // UC-016 BR-007: another operation recorded a requested drawdown of the facility first.
            throw new ConcurrentChangeException("依頼中のドローダウンが、別の操作で記録されました。");
        }
        var insert = ctx.insertInto(DRAWDOWN_CONTRIBUTION,
                DRAWDOWN_CONTRIBUTION.DRAWDOWN_ID, DRAWDOWN_CONTRIBUTION.ORGANIZATION_ID,
                DRAWDOWN_CONTRIBUTION.REQUESTED_AMOUNT, DRAWDOWN_CONTRIBUTION.ANSWER,
                DRAWDOWN_CONTRIBUTION.REQUEST_REVISION);
        for (var contribution : drawdown.contributions().shares().entrySet()) {
            insert = insert.values(id, contribution.getKey(), contribution.getValue().longValueExact(), PENDING, 1);
        }
        insert.execute();
        return new Drawdown(id, drawdown.facilityId(), terms, drawdown.contributions(), drawdown.status(), 0);
    }

    private SharePie contributions(long drawdownId) {
        Map<Long, BigDecimal> requested = new LinkedHashMap<>();
        ctx.select(DRAWDOWN_CONTRIBUTION.ORGANIZATION_ID, DRAWDOWN_CONTRIBUTION.REQUESTED_AMOUNT)
                .from(DRAWDOWN_CONTRIBUTION)
                .where(DRAWDOWN_CONTRIBUTION.DRAWDOWN_ID.eq(drawdownId))
                .orderBy(DRAWDOWN_CONTRIBUTION.ORGANIZATION_ID)
                .forEach(row -> requested.put(row.value1(), BigDecimal.valueOf(row.value2())));
        return new SharePie(requested);
    }
}
