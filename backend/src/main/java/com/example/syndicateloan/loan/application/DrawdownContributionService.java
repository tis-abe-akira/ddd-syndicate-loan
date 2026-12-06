package com.example.syndicateloan.loan.application;

import com.example.syndicateloan.facility.Facilities;
import com.example.syndicateloan.facility.FacilityForDrawdown;
import com.example.syndicateloan.loan.domain.ContributionReply;
import com.example.syndicateloan.loan.domain.ContributionRequest;
import com.example.syndicateloan.loan.domain.ContributionRequest.BlockedReason;
import com.example.syndicateloan.loan.domain.DrawdownCapacity;
import com.example.syndicateloan.loan.domain.DrawdownContribution;
import com.example.syndicateloan.loan.domain.DrawdownRepository;
import com.example.syndicateloan.loan.domain.DrawdownTerms;
import com.example.syndicateloan.loan.domain.LoanRepository;
import com.example.syndicateloan.organization.ActingUser;
import com.example.syndicateloan.organization.Organizations;
import com.example.syndicateloan.shared.BusinessRuleException;
import com.example.syndicateloan.shared.ConcurrentChangeException;
import com.example.syndicateloan.shared.ForbiddenException;
import com.example.syndicateloan.shared.InvalidInputException;
import com.example.syndicateloan.shared.NotFoundException;
import com.example.syndicateloan.workflow.ApprovalDraft;
import com.example.syndicateloan.workflow.ApprovalRequests;
import com.example.syndicateloan.workflow.SubmittedApproval;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * UC-017 ドローダウンへの拠出を回答する: step 1〜6 と A1〜A3(A4 は画面が入力を捨てるだけで、サーバーは何も記録しない)。
 * 稟議の結果で回答を確定する部分(BR-003、BR-005)は {@link ContributionApprovalOutcomeListener} が持つ。
 */
@Service
@Transactional(readOnly = true)
public class DrawdownContributionService {

    private final DrawdownRepository drawdowns;
    private final LoanRepository loans;
    private final Facilities facilities;
    private final Organizations organizations;
    private final ApprovalRequests approvals;

    public DrawdownContributionService(DrawdownRepository drawdowns, LoanRepository loans, Facilities facilities,
            Organizations organizations, ApprovalRequests approvals) {
        this.drawdowns = drawdowns;
        this.loans = loans;
        this.facilities = facilities;
        this.organizations = organizations;
        this.approvals = approvals;
    }

    /** UC-017 step 1(#92): 自社に届いている拠出の依頼の一覧。出資者もリード銀行も、ここから回答を始める。 */
    public List<ContributionRequestSummary> list(ActingUser user) {
        requireBusinessUser(user);
        return drawdowns.findContributionRequests(user.organizationId()).stream()
                .map(request -> {
                    DrawdownContribution contribution = request.contribution();
                    return new ContributionRequestSummary(request.drawdownId(), request.facilityId(),
                            request.drawdownStatus(), request.terms().amount(), request.terms().drawdownDate(),
                            contribution.requestedAmount(), contribution.answer(), contribution.answeredAmount(),
                            contribution.approvalRequestId(), request.blockedReason().orElse(null));
                })
                .toList();
    }

    /** UC-017 step 1、2(と A1): 拠出の依頼を開き、ドローダウンの条件、自社への依頼額、自社の拠出の余地を示す。 */
    public ContributionRequestView open(long drawdownId, ActingUser user) {
        ContributionRequest request = visible(drawdowns.findContributionRequest(drawdownId, user.organizationId()),
                drawdownId, user);
        DrawdownContribution contribution = request.contribution();
        DrawdownTerms terms = request.terms();
        String organizationName = organizations.namesOf(List.of(contribution.organizationId()))
                .get(contribution.organizationId());
        return new ContributionRequestView(request.drawdownId(), request.facilityId(), request.drawdownStatus(),
                terms.amount(), terms.purpose(), terms.drawdownDate(), terms.annualInterestRate(), terms.termMonths(),
                terms.repaymentMethod().name(), terms.repaymentCycle().name(), contribution.organizationId(),
                organizationName, contribution.requestedAmount(), contributionRoom(request),
                contribution.requestRevision(), contribution.answer(), contribution.answeredAmount(),
                contribution.approvalRequestId(), request.blockedReason().orElse(null));
    }

    /**
     * UC-017 step 3〜5(UC-024 step 1〜4): 回答が業務ルールを満たすことを確かめ、回答の稟議の承認経路の案を示す。
     * 何も記録しない(A4)。
     *
     * @throws BusinessRuleException     今は回答できないとき(A1)
     * @throws ConcurrentChangeException step 2 の後に依頼額が指定し直されたとき(NFR-003)
     * @throws InvalidInputException     回答と拠出額が業務ルールを満たさないとき(A2、A3)
     */
    public ContributionApprovalProposal propose(
            long drawdownId, int requestRevision, String answer, BigDecimal amount, ActingUser user) {
        ContributionRequest request = visible(drawdowns.findContributionRequest(drawdownId, user.organizationId()),
                drawdownId, user);
        ContributionReply reply = answerable(request, requestRevision, answer, amount);
        return new ContributionApprovalProposal(drawdownId, requestRevision, reply,
                approvals.propose(ContributionApprovalSubject.of(request, reply), user));
    }

    /**
     * UC-017 step 5、6: 回答の稟議を申請する。自社の回答は、稟議の承認を待つ未回答のまま。どれかが失敗すれば、
     * 稟議も回答も記録しない(NFR-002)。
     *
     * @throws BusinessRuleException     今は回答できないとき(A1)
     * @throws ConcurrentChangeException step 2 の後に依頼額が指定し直されたとき(NFR-003)
     * @throws InvalidInputException     回答と拠出額が業務ルールを満たさないとき(A2、A3)
     */
    @Transactional
    public SubmittedApproval submit(ContributionApprovalCommand command, ActingUser user) {
        ContributionRequest request = visible(
                drawdowns.lockContributionRequest(command.drawdownId(), user.organizationId()),
                command.drawdownId(), user);
        ContributionReply reply = answerable(request, command.requestRevision(), command.answer(), command.amount());
        SubmittedApproval submitted = approvals.submit(new ApprovalDraft(ContributionApprovalSubject.of(request, reply),
                command.routeRuleId(), command.routeRuleVersion(), command.title(), command.body(), command.steps()),
                user);
        drawdowns.updateContribution(request.contribution().underApproval(submitted.requestId()));
        return submitted;
    }

    /** UC-017 step 4: 今回答でき、回答が業務ルールを満たすことを確かめる。 */
    private ContributionReply answerable(
            ContributionRequest request, int shownRevision, String answer, BigDecimal amount) {
        Optional<BlockedReason> blocked = request.blockedReason();
        if (blocked.isPresent()) {
            throw new BusinessRuleException(blockedMessage(blocked.get()));
        }
        // NFR-003: the requested amount shown at step 2 must not have been specified again since.
        if (request.contribution().requestRevision() != shownRevision) {
            throw new ConcurrentChangeException("拠出の依頼額が指定し直されました。依頼を開き直してください。");
        }
        return request.contribution().reply(answer, amount, contributionRoom(request));
    }

    // UC-017 BR-002: The room is the facility share minus the loan share (UC-016 BR-002).
    private BigDecimal contributionRoom(ContributionRequest request) {
        FacilityForDrawdown facility = facilities.findForDrawdown(request.facilityId()).orElseThrow();
        return new DrawdownCapacity(facility.sharePie(), loans.findSharePieByFacilityId(facility.id()))
                .contributionRoom(request.contribution().organizationId());
    }

    private static String blockedMessage(BlockedReason reason) {
        return switch (reason) {
            case DRAWDOWN_CANCELLED -> "ドローダウンが取り消されたため、拠出を回答できません。";
            case DRAWDOWN_EXECUTED -> "ドローダウンが実行されたため、拠出を回答できません。";
            case ANSWER_CONFIRMED -> "自社の回答はすでに確定しているため、変えられません。";
            case APPROVAL_IN_PROGRESS -> "今の依頼額への回答の稟議が、すでに進んでいます。";
        };
    }

    private static ContributionRequest visible(Optional<ContributionRequest> found, long drawdownId, ActingUser user) {
        // NFR-007: only a participant of the drawdown's facility sees its request; others get "not found".
        ContributionRequest request = found
                .orElseThrow(() -> new NotFoundException("拠出の依頼が見つかりません: " + drawdownId));
        requireBusinessUser(user);
        return request;
    }

    // precondition: only a business user of a participant answers a contribution request.
    private static void requireBusinessUser(ActingUser user) {
        if (!user.hasRole(ActingUser.BUSINESS_USER)) {
            throw new ForbiddenException("拠出の回答は、業務ユーザーだけができます。");
        }
    }
}
