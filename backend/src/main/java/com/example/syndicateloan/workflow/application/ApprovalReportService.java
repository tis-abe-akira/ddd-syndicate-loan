package com.example.syndicateloan.workflow.application;

import com.example.syndicateloan.organization.ActingUser;
import com.example.syndicateloan.workflow.ApprovalHistory;
import com.example.syndicateloan.workflow.ApprovalInquiries;
import com.example.syndicateloan.workflow.ApprovalReports;
import com.example.syndicateloan.workflow.ApprovalStatus;
import com.example.syndicateloan.workflow.ReportConfirmation;
import com.example.syndicateloan.workflow.ReportNotConfirmableException;
import com.example.syndicateloan.workflow.ReportView;
import com.example.syndicateloan.workflow.StepKind;
import com.example.syndicateloan.workflow.domain.ApprovalRequestRepository;
import com.example.syndicateloan.workflow.domain.StepDecision;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * UC-027 稟議の報告を確認する: step 1〜5 と A1〜A5。
 *
 * <p>UC-027 BR-002、BR-005、BR-007: 確認は報告先の段の確認の日時だけを記録する。稟議の状態、段の判断、
 * お知らせ(既読も)は変えず、誰にもお知らせを届けない。BR-004: 確認は任意で、期限も催促も持たない。
 */
@Service
@Transactional(readOnly = true)
public class ApprovalReportService implements ApprovalReports {

    private final ApprovalInquiries inquiries;
    private final ApprovalRequestRepository requests;
    private final Clock clock;

    public ApprovalReportService(ApprovalInquiries inquiries, ApprovalRequestRepository requests, Clock clock) {
        this.inquiries = inquiries;
        this.requests = requests;
        this.clock = clock;
    }

    /** UC-027 step 1、2、A1〜A3。 */
    @Override
    public ReportView open(long requestId, ActingUser user) {
        // UC-027 BR-006: only requests the user may view (UC-030 BR-001, BR-002); else A1.
        ApprovalHistory history = inquiries.history(requestId, user);
        ApprovalHistory.Round round = history.rounds().getLast();
        Optional<ApprovalHistory.Step> mine = ownReport(history, round, user);
        LocalDateTime confirmedAt = mine.map(ApprovalHistory.Step::confirmedAt).orElse(null);
        return new ReportView(history.id(), history.title(), history.body(), history.subjectType(),
                history.subjectRef(), history.drafterId(), history.drafterName(), history.attributes(),
                history.conditions(), history.status(), history.decidedAt(), round.round(), round.steps(),
                mine.isPresent() && confirmedAt == null, confirmedAt);
    }

    /** UC-027 step 3〜5、A2、A5。 */
    @Override
    @Transactional
    public ReportConfirmation confirm(long requestId, ActingUser user) {
        ReportView before = open(requestId, user);
        if (before.confirmedAt() != null) {
            // UC-027 BR-003: confirmed once; the earlier time stays (A5).
            return new ReportConfirmation(before, true);
        }
        if (!before.confirmable()) {
            throw new ReportNotConfirmableException(requestId);
        }
        if (!requests.confirmReport(requestId, user.userId(), LocalDateTime.now(clock))) {
            // UC-027 A5: confirmed meanwhile by another operation; keep that time.
            ReportView after = open(requestId, user);
            if (after.confirmedAt() == null) {
                throw new ReportNotConfirmableException(requestId);
            }
            return new ReportConfirmation(after, true);
        }
        // UC-027 BR-005, BR-007: no notice is sent, and no notice is marked read.
        return new ReportConfirmation(open(requestId, user), false);
    }

    // UC-027 BR-001: the user's own reported step in the round that was approved.
    private static Optional<ApprovalHistory.Step> ownReport(ApprovalHistory history, ApprovalHistory.Round round,
            ActingUser user) {
        if (history.status() != ApprovalStatus.APPROVED) {
            return Optional.empty();
        }
        return round.steps().stream()
                .filter(step -> step.kind() == StepKind.REPORT && step.actorId() == user.userId()
                        && StepDecision.NOTIFIED.name().equals(step.decision()))
                .findFirst();
    }
}
