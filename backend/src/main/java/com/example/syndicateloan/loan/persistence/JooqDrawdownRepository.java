package com.example.syndicateloan.loan.persistence;

import static com.example.syndicateloan.loan.persistence.jooq.generated.Tables.DRAWDOWN;
import static com.example.syndicateloan.loan.persistence.jooq.generated.Tables.DRAWDOWN_CONTRIBUTION;

import com.example.syndicateloan.loan.domain.ContributionAnswer;
import com.example.syndicateloan.loan.domain.ContributionRequest;
import com.example.syndicateloan.loan.domain.Drawdown;
import com.example.syndicateloan.loan.domain.DrawdownContribution;
import com.example.syndicateloan.loan.domain.DrawdownRepository;
import com.example.syndicateloan.loan.domain.DrawdownStatus;
import com.example.syndicateloan.loan.domain.DrawdownTerms;
import com.example.syndicateloan.loan.domain.RepaymentMethod;
import com.example.syndicateloan.loan.persistence.jooq.generated.tables.records.DrawdownContributionRecord;
import com.example.syndicateloan.loan.persistence.jooq.generated.tables.records.DrawdownRecord;
import com.example.syndicateloan.shared.ConcurrentChangeException;
import com.example.syndicateloan.shared.SharePie;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.SelectConditionStep;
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
                        terms(row),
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

    @Override
    public List<ContributionRequest> findContributionRequests(long organizationId) {
        return contributionRequests(DRAWDOWN_CONTRIBUTION.ORGANIZATION_ID.eq(organizationId))
                .orderBy(DRAWDOWN.ID.desc())
                .fetch(JooqDrawdownRepository::contributionRequest);
    }

    @Override
    public Optional<ContributionRequest> findContributionRequest(long drawdownId, long organizationId) {
        return contributionRequests(DRAWDOWN_CONTRIBUTION.DRAWDOWN_ID.eq(drawdownId)
                .and(DRAWDOWN_CONTRIBUTION.ORGANIZATION_ID.eq(organizationId)))
                .fetchOptional(JooqDrawdownRepository::contributionRequest);
    }

    @Override
    @Transactional
    public Optional<ContributionRequest> lockContributionRequest(long drawdownId, long organizationId) {
        // The drawdown's status is shared-locked, so that it cannot be cancelled or executed meanwhile
        // (UC-017 BR-003); the participant's contribution is locked for the update.
        ctx.select(DRAWDOWN.ID).from(DRAWDOWN).where(DRAWDOWN.ID.eq(drawdownId)).forShare().fetch();
        return contributionRequests(DRAWDOWN_CONTRIBUTION.DRAWDOWN_ID.eq(drawdownId)
                .and(DRAWDOWN_CONTRIBUTION.ORGANIZATION_ID.eq(organizationId)))
                .forUpdate().of(DRAWDOWN_CONTRIBUTION)
                .fetchOptional(JooqDrawdownRepository::contributionRequest);
    }

    @Override
    @Transactional
    public void updateContribution(DrawdownContribution contribution) {
        ctx.update(DRAWDOWN_CONTRIBUTION)
                .set(DRAWDOWN_CONTRIBUTION.ANSWER, contribution.answer().name())
                .set(DRAWDOWN_CONTRIBUTION.ANSWERED_AMOUNT, contribution.answeredAmount() == null ? null
                        : contribution.answeredAmount().longValueExact())
                .set(DRAWDOWN_CONTRIBUTION.APPROVAL_REQUEST_ID, contribution.approvalRequestId())
                .where(DRAWDOWN_CONTRIBUTION.DRAWDOWN_ID.eq(contribution.drawdownId()))
                .and(DRAWDOWN_CONTRIBUTION.ORGANIZATION_ID.eq(contribution.organizationId()))
                .execute();
    }

    private SelectConditionStep<Record> contributionRequests(Condition condition) {
        return ctx.select(DRAWDOWN.fields()).select(DRAWDOWN_CONTRIBUTION.fields())
                .from(DRAWDOWN_CONTRIBUTION)
                .join(DRAWDOWN).on(DRAWDOWN.ID.eq(DRAWDOWN_CONTRIBUTION.DRAWDOWN_ID))
                .where(condition);
    }

    private static ContributionRequest contributionRequest(Record row) {
        DrawdownRecord drawdown = row.into(DRAWDOWN);
        DrawdownContributionRecord contribution = row.into(DRAWDOWN_CONTRIBUTION);
        return new ContributionRequest(
                drawdown.getId(),
                drawdown.getFacilityId(),
                terms(drawdown),
                DrawdownStatus.valueOf(drawdown.getStatus()),
                new DrawdownContribution(
                        contribution.getDrawdownId(),
                        contribution.getOrganizationId(),
                        BigDecimal.valueOf(contribution.getRequestedAmount()),
                        ContributionAnswer.valueOf(contribution.getAnswer()),
                        contribution.getAnsweredAmount() == null ? null
                                : BigDecimal.valueOf(contribution.getAnsweredAmount()),
                        contribution.getRequestRevision(),
                        contribution.getApprovalRequestId()));
    }

    private static DrawdownTerms terms(DrawdownRecord row) {
        return new DrawdownTerms(
                BigDecimal.valueOf(row.getAmount()),
                row.getPurpose(),
                row.getDrawdownDate(),
                row.getAnnualInterestRate(),
                row.getTermMonths(),
                RepaymentMethod.valueOf(row.getRepaymentMethod()));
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
