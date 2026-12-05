package com.example.syndicateloan.workflow.application;

import com.example.syndicateloan.organization.ActingUser;
import com.example.syndicateloan.organization.Member;
import com.example.syndicateloan.organization.Members;
import com.example.syndicateloan.organization.Position;
import com.example.syndicateloan.workflow.ApprovalHistory;
import com.example.syndicateloan.workflow.ApprovalInquiries;
import com.example.syndicateloan.workflow.ApprovalNotFoundException;
import com.example.syndicateloan.workflow.ApprovalStatus;
import com.example.syndicateloan.workflow.ApprovalSummary;
import com.example.syndicateloan.workflow.StepKind;
import com.example.syndicateloan.workflow.domain.ApprovalQueryRepository;
import com.example.syndicateloan.workflow.domain.ApprovalQueryRepository.Details;
import com.example.syndicateloan.workflow.domain.ApprovalQueryRepository.RequestRow;
import com.example.syndicateloan.workflow.domain.ApprovalQueryRepository.RoundStep;
import com.example.syndicateloan.workflow.domain.ApprovalRequestRepository;
import com.example.syndicateloan.workflow.domain.ApprovalRequestState;
import com.example.syndicateloan.workflow.domain.StepDecision;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * UC-030 稟議を照会する: step 1〜5 と A1、A2。
 *
 * <p>UC-030 BR-006: 照会は読むだけで、稟議、承認経路、判断、お知らせのどれも変えない。
 */
@Service
// UC-030 BR-006: read-only; nothing (requests, steps, decisions, notices) changes.
@Transactional(readOnly = true)
public class ApprovalInquiryService implements ApprovalInquiries {

    /** UC-030 BR-004: 差し戻しか否決で終わった回で、報告されなかった報告先の段。 */
    static final String NOT_REPORTED = "NOT_REPORTED";

    private final ApprovalQueryRepository queries;
    private final ApprovalRequestRepository requests;
    private final Members members;

    public ApprovalInquiryService(ApprovalQueryRepository queries, ApprovalRequestRepository requests,
            Members members) {
        this.queries = queries;
        this.requests = requests;
        this.members = members;
    }

    /** UC-030 step 1、2(A1 は一覧が空になる)。 */
    @Override
    public List<ApprovalSummary> list(ApprovalStatus status, String subjectType, ActingUser user) {
        List<RequestRow> rows = queries.findInvolved(user.organizationId(), user.userId(), status, subjectType);
        Set<Long> drafterIds = new HashSet<>();
        rows.forEach(row -> drafterIds.add(row.drafterId()));
        Map<Long, Member> names = members.findAll(drafterIds);
        return rows.stream()
                .map(row -> new ApprovalSummary(row.id(), row.title(), row.subjectType(), row.status(),
                        row.drafterId(), nameOf(names, row.drafterId()), row.submittedAt(), row.decidedAt()))
                .toList();
    }

    /** UC-030 step 3〜5。 */
    @Override
    public ApprovalHistory history(long requestId, ActingUser user) {
        ApprovalRequestState state = requests.find(requestId, false)
                // UC-030 BR-002: another organization's request does not even exist (NFR-007, NFR-008).
                .filter(found -> user.belongsTo(found.organizationId()))
                // UC-030 BR-001: nor does a request the user is not involved in (A2).
                .filter(found -> requests.involves(found.id(), user.userId()))
                .orElseThrow(() -> new ApprovalNotFoundException(requestId));
        List<RoundStep> steps = queries.findAllSteps(requestId);

        Set<Long> userIds = new HashSet<>();
        userIds.add(state.drafterId());
        steps.forEach(s -> userIds.add(s.step().actorId()));
        Map<Long, Member> names = members.findAll(userIds);
        Set<Long> positionIds = new HashSet<>();
        steps.stream().map(s -> s.step().positionId()).filter(Objects::nonNull).forEach(positionIds::add);
        Map<Long, Position> positions = members.positions(positionIds);

        // UC-030 BR-004: every round, each step as it was recorded.
        Map<Integer, List<ApprovalHistory.Step>> byRound = new LinkedHashMap<>();
        for (RoundStep roundStep : steps) {
            var s = roundStep.step();
            Position position = s.positionId() == null ? null : positions.get(s.positionId());
            byRound.computeIfAbsent(roundStep.round(), r -> new java.util.ArrayList<>())
                    .add(new ApprovalHistory.Step(s.kind(), s.order(), position == null ? null : position.name(),
                            s.actorId(), nameOf(names, s.actorId()),
                            decisionShown(s.kind(), s.decision(), roundStep.round(), state), s.comment(),
                            // UC-030 BR-004: a reported step shows when the reportee confirmed it (UC-027).
                            s.decidedAt(), roundStep.confirmedAt()));
        }
        List<ApprovalHistory.Round> rounds = byRound.entrySet().stream()
                .map(e -> new ApprovalHistory.Round(e.getKey(), e.getValue()))
                .toList();

        // UC-030 BR-005: the redraft links, only to requests the user may view as well.
        Details details = queries.findDetails(requestId).orElseThrow();
        return new ApprovalHistory(state.id(), state.title(), state.body(), state.subjectType(), state.subjectRef(),
                state.drafterId(), nameOf(names, state.drafterId()), state.attributes(), state.conditions(),
                state.status(), state.round(), state.submittedAt(), details.decidedAt(), rounds,
                viewable(details.redraftedFromId(), user), viewable(details.redraftedToId(), user));
    }

    // UC-030 BR-004: a report step of a round ended by a send-back or a rejection was not reported.
    private static String decisionShown(StepKind kind, StepDecision decision, int round,
            ApprovalRequestState state) {
        boolean ended = round < state.round()
                || state.status() == ApprovalStatus.DRAFT || state.status() == ApprovalStatus.REJECTED;
        return kind == StepKind.REPORT && decision == StepDecision.PENDING && ended ? NOT_REPORTED : decision.name();
    }

    private Long viewable(Long requestId, ActingUser user) {
        return requestId != null && requests.involves(requestId, user.userId()) ? requestId : null;
    }

    private static String nameOf(Map<Long, Member> members, long userId) {
        Member member = members.get(userId);
        return member == null ? "" : member.name();
    }
}
