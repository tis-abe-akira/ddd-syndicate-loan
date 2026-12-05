package com.example.syndicateloan.workflow.persistence;

import static com.example.syndicateloan.workflow.persistence.jooq.generated.Tables.APPROVAL_REQUEST;
import static com.example.syndicateloan.workflow.persistence.jooq.generated.Tables.APPROVAL_STEP;

import com.example.syndicateloan.workflow.ApprovalStatus;
import com.example.syndicateloan.workflow.StepKind;
import com.example.syndicateloan.workflow.domain.ApprovalQueryRepository;
import com.example.syndicateloan.workflow.domain.StepDecision;
import com.example.syndicateloan.workflow.domain.StepState;
import java.util.List;
import java.util.Optional;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** {@link ApprovalQueryRepository} の jOOQ のアダプタ。 */
@Repository
@Transactional(readOnly = true)
public class JooqApprovalQueryRepository implements ApprovalQueryRepository {

    private final DSLContext ctx;

    public JooqApprovalQueryRepository(DSLContext ctx) {
        this.ctx = ctx;
    }

    @Override
    public List<RequestRow> findInvolved(long organizationId, long userId, ApprovalStatus status,
            String subjectType) {
        // UC-030 BR-002: the user's own organization only (NFR-007, NFR-008).
        Condition condition = APPROVAL_REQUEST.ORGANIZATION_ID.eq(organizationId)
                // UC-030 BR-001: the drafter, or a step of any round (consultee, approver or reportee).
                .and(APPROVAL_REQUEST.DRAFTER_ID.eq(userId).or(DSL.exists(DSL.selectOne().from(APPROVAL_STEP)
                        .where(APPROVAL_STEP.REQUEST_ID.eq(APPROVAL_REQUEST.ID))
                        .and(APPROVAL_STEP.ACTOR_ID.eq(userId)))));
        // UC-030 BR-003: filtered by status and subject type when given.
        if (status != null) {
            condition = condition.and(APPROVAL_REQUEST.STATUS.eq(status.name()));
        }
        if (subjectType != null) {
            condition = condition.and(APPROVAL_REQUEST.SUBJECT_TYPE.eq(subjectType));
        }
        return ctx.select(APPROVAL_REQUEST.ID, APPROVAL_REQUEST.TITLE, APPROVAL_REQUEST.SUBJECT_TYPE,
                        APPROVAL_REQUEST.STATUS, APPROVAL_REQUEST.DRAFTER_ID, APPROVAL_REQUEST.SUBMITTED_AT,
                        APPROVAL_REQUEST.DECIDED_AT)
                .from(APPROVAL_REQUEST)
                .where(condition)
                // UC-030 BR-003: newest submission first (a resubmitted request by its resubmission).
                .orderBy(APPROVAL_REQUEST.SUBMITTED_AT.desc().nullsLast(), APPROVAL_REQUEST.ID.desc())
                .fetch(r -> new RequestRow(r.value1(), r.value2(), r.value3(), ApprovalStatus.valueOf(r.value4()),
                        r.value5(), r.value6(), r.value7()));
    }

    @Override
    public Optional<Details> findDetails(long requestId) {
        var redraft = APPROVAL_REQUEST.as("redraft");
        return ctx.select(APPROVAL_REQUEST.DECIDED_AT, APPROVAL_REQUEST.REDRAFTED_FROM_ID, redraft.ID)
                .from(APPROVAL_REQUEST)
                .leftJoin(redraft).on(redraft.REDRAFTED_FROM_ID.eq(APPROVAL_REQUEST.ID))
                .where(APPROVAL_REQUEST.ID.eq(requestId))
                .fetchOptional(r -> new Details(r.value1(), r.value2(), r.value3()));
    }

    @Override
    public List<RoundStep> findAllSteps(long requestId) {
        return ctx.selectFrom(APPROVAL_STEP)
                .where(APPROVAL_STEP.REQUEST_ID.eq(requestId))
                .orderBy(APPROVAL_STEP.ROUND, APPROVAL_STEP.ID)
                .fetch(st -> new RoundStep(st.getRound(), new StepState(st.getId(), StepKind.valueOf(st.getKind()),
                        st.getStepOrder(), st.getPositionId(), st.getActorId(),
                        StepDecision.valueOf(st.getDecision()), st.getComment(), st.getDecidedAt()),
                        st.getConfirmedAt()));
    }
}
