package com.example.syndicateloan.loan.application;

import com.example.syndicateloan.facility.Facilities;
import com.example.syndicateloan.facility.FacilityForDrawdown;
import com.example.syndicateloan.loan.DrawdownNotExecutableException;
import com.example.syndicateloan.loan.DrawdownNotExecutableException.UnconfirmedParticipant;
import com.example.syndicateloan.loan.domain.DrawdownAnswers;
import com.example.syndicateloan.loan.domain.DrawdownCapacity;
import com.example.syndicateloan.loan.domain.DrawdownContribution;
import com.example.syndicateloan.loan.domain.DrawdownRepository;
import com.example.syndicateloan.loan.domain.DrawdownStatus;
import com.example.syndicateloan.loan.domain.ExecutionBlocker;
import com.example.syndicateloan.loan.domain.ExecutionCircumstances;
import com.example.syndicateloan.loan.domain.Loan;
import com.example.syndicateloan.loan.domain.LoanRepository;
import com.example.syndicateloan.loan.domain.RepaymentSchedule;
import com.example.syndicateloan.notification.Notices;
import com.example.syndicateloan.organization.ActingUser;
import com.example.syndicateloan.organization.Members;
import com.example.syndicateloan.organization.Organizations;
import com.example.syndicateloan.shared.BankCalendar;
import com.example.syndicateloan.shared.BusinessRuleException;
import com.example.syndicateloan.shared.ConcurrentChangeException;
import com.example.syndicateloan.shared.ForbiddenException;
import com.example.syndicateloan.shared.InvalidInputException;
import com.example.syndicateloan.shared.NotFoundException;
import com.example.syndicateloan.shared.SharePie;
import com.example.syndicateloan.workflow.ApprovalRequests;
import com.example.syndicateloan.workflow.ApprovalStatus;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * UC-018 ドローダウンを実行する: step 1〜8 と A1〜A7、A9、A10(A8 は画面を閉じるだけで、サーバーは何もしない)。
 * 実行、取り消し、依頼額の指定し直しは、それぞれ一つのトランザクションで、どれかが失敗すれば何も変えない(NFR-002)。
 */
@Service
@Transactional(readOnly = true)
public class DrawdownExecutionService {

    private final DrawdownRepository drawdowns;
    private final LoanRepository loans;
    private final Facilities facilities;
    private final BankCalendar bankCalendar;
    private final Organizations organizations;
    private final Members members;
    private final Notices notices;
    private final ApprovalRequests approvals;
    private final Clock clock;

    public DrawdownExecutionService(DrawdownRepository drawdowns, LoanRepository loans, Facilities facilities,
            BankCalendar bankCalendar, Organizations organizations, Members members, Notices notices,
            ApprovalRequests approvals, Clock clock) {
        this.drawdowns = drawdowns;
        this.loans = loans;
        this.facilities = facilities;
        this.bankCalendar = bankCalendar;
        this.organizations = organizations;
        this.members = members;
        this.notices = notices;
        this.approvals = approvals;
        this.clock = clock;
    }

    /**
     * UC-018 step 1、2(と A1〜A5、A9、A10、step 8): ドローダウンの実行を始め、各参加金融機関の確定した拠出額と
     * その合計、今は実行できない理由、依頼額を指定し直せるかを示す。実行済みなら、ローンのシェアパイと返済予定表も示す。
     */
    public DrawdownExecutionView open(long drawdownId, ActingUser user) {
        DrawdownAnswers drawdown = drawdowns.findAnswers(drawdownId).orElseThrow(() -> notFound(drawdownId));
        return view(drawdown, visibleFacility(drawdown, user));
    }

    /**
     * UC-018 step 3〜8: 実行を確定する。ローンがなければ作り、シェアパイに確定した拠出額を足し、返済予定表を作り、
     * ドローダウンを実行済みにして、借り手と各参加金融機関にお知らせを届ける。
     *
     * @param shownVersion     step 2 で示したドローダウンのバージョン
     * @param shownLoanVersion step 2 で示したローンのバージョン。ローンがなかったなら null
     * @throws ConcurrentChangeException      step 2 の後か、確かめた後に、別の操作がドローダウンかローンを変えたとき(A7)
     * @throws DrawdownNotExecutableException 今は実行できないとき(A1、A2、A4、A5、A9、A10)
     * @throws BusinessRuleException          BR-004 を満たさないとき
     */
    @Transactional
    public DrawdownExecutionView execute(long drawdownId, int shownVersion, Integer shownLoanVersion, ActingUser user) {
        DrawdownAnswers drawdown = drawdowns.lockAnswers(drawdownId).orElseThrow(() -> notFound(drawdownId));
        FacilityForDrawdown facility = visibleFacility(drawdown, user);
        requireShown(drawdown, shownVersion);
        // Step 4.
        Optional<ExecutionBlocker> blocker = drawdown.executionBlocker(circumstances(drawdown));
        if (blocker.isPresent()) {
            throw notExecutable(drawdown, blocker.get());
        }
        Optional<Loan> existing = loans.findByFacilityId(facility.id());
        // UC-018 A7: the loan is the one shown at step 2.
        if (!Objects.equals(existing.map(Loan::version).orElse(null), shownLoanVersion)) {
            throw loanChanged();
        }
        // UC-018 BR-003: The first execution makes the facility's loan; later ones add to it.
        Loan loan = existing.orElseGet(() -> Loan.open(facility.id()));
        // Step 5 (UC-018 BR-003 being repaid, BR-004, BR-009).
        Loan drawn = loan.drawdown(drawdown.confirmedAllocation(), facility.sharePie());
        // Step 6 (UC-018 BR-005 to BR-008, C-005).
        RepaymentSchedule schedule = RepaymentSchedule.of(drawdown.terms(), bankCalendar::isBusinessDay);
        // Step 7. The schedule is written before the loan: should the loan have changed since it was read (A7),
        // the whole transaction rolls back and neither changes (NFR-002).
        drawdowns.insertSchedule(drawdown.id(), schedule);
        DrawdownAnswers executed = drawdown.executed(LocalDateTime.now(clock));
        drawdowns.updateStatus(executed);
        loans.save(drawn);
        notifyExecuted(facility, executed);
        // Step 8.
        return view(drawdowns.findAnswers(drawdownId).orElseThrow(), facility);
    }

    /**
     * UC-018 A3、A5、A6、A10(BR-010): ドローダウンを取り消し済みにし、各参加金融機関にお知らせを届ける。
     *
     * @param shownVersion step 2 で示したドローダウンのバージョン
     * @throws ConcurrentChangeException step 2 の後に、別の操作がドローダウンを変えたとき
     * @throws BusinessRuleException     依頼中でないとき
     */
    @Transactional
    public DrawdownExecutionView cancel(long drawdownId, int shownVersion, ActingUser user) {
        DrawdownAnswers drawdown = drawdowns.lockAnswers(drawdownId).orElseThrow(() -> notFound(drawdownId));
        FacilityForDrawdown facility = visibleFacility(drawdown, user);
        requireShown(drawdown, shownVersion);
        DrawdownAnswers cancelled = drawdown.cancelled();
        drawdowns.updateStatus(cancelled);
        notifyCancelled(cancelled);
        return view(drawdowns.findAnswers(drawdownId).orElseThrow(), facility);
    }

    /**
     * UC-018 A1 step 2、A2 step 2〜4(BR-011): 指定し直した依頼額を確かめ、依頼額を変えた参加金融機関の回答を
     * 未回答に戻し、その参加金融機関に拠出の依頼を届ける。依頼額を変えた参加金融機関がなければ、何も変えない。
     *
     * @param shownVersion step 2 で示したドローダウンのバージョン
     * @param specified    参加金融機関ごとの、指定し直した後の依頼額
     * @throws ConcurrentChangeException step 2 の後に、別の操作がドローダウンを変えたとき
     * @throws BusinessRuleException     今は指定し直せないとき
     * @throws InvalidInputException     指定し直した依頼額が BR-011 を満たさないとき(A2 step 3)
     */
    @Transactional
    public DrawdownExecutionView respecify(
            long drawdownId, int shownVersion, Map<Long, BigDecimal> specified, ActingUser user) {
        DrawdownAnswers drawdown = drawdowns.lockAnswers(drawdownId).orElseThrow(() -> notFound(drawdownId));
        FacilityForDrawdown facility = visibleFacility(drawdown, user);
        requireShown(drawdown, shownVersion);
        List<DrawdownContribution> changed =
                drawdown.respecify(specified, capacityOf(facility), circumstances(drawdown));
        // UC-018 BR-011: the same amounts as now change nothing: no new revision, no answer reset, no notice.
        if (!changed.isEmpty()) {
            drawdowns.respecify(drawdown, changed);
            notifyRespecified(facility, drawdown, changed);
        }
        return view(drawdowns.findAnswers(drawdownId).orElseThrow(), facility);
    }

    /** UC-018 step 4: 今日(日本時間、ClockConfiguration)、実行日が今も銀行営業日か、回答の稟議が止まった参加金融機関。 */
    private ExecutionCircumstances circumstances(DrawdownAnswers drawdown) {
        // UC-018 BR-002 (C-005): a holiday registered after the request makes the drawdown date no business day (A10).
        return new ExecutionCircumstances(LocalDate.now(clock),
                bankCalendar.isBusinessDay(drawdown.terms().drawdownDate()), stalledAnswers(drawdown));
    }

    /**
     * UC-018 A1、BR-011: 回答が確定していない参加金融機関のうち、今の依頼額への回答の稟議が否決されたか差し戻された
     * もの。稟議は参加金融機関ごとに、その利用組織で回る(UC-017 BR-004)。
     */
    private Set<Long> stalledAnswers(DrawdownAnswers drawdown) {
        if (drawdown.status() != DrawdownStatus.REQUESTED) {
            return Set.of();
        }
        return drawdown.unconfirmed().stream()
                .filter(c -> approvals.latestStatus(c.organizationId(), ContributionApprovalSubject.SUBJECT_TYPE,
                                ContributionApprovalSubject.ref(c))
                        // UC-017 BR-003: the answer's last approval was rejected, or sent back (DRAFT) and not yet
                        // submitted again; an approval drafted again is in approval, not stuck.
                        .filter(status -> status == ApprovalStatus.REJECTED || status == ApprovalStatus.DRAFT)
                        .isPresent())
                .map(DrawdownContribution::organizationId)
                .collect(Collectors.toSet());
    }

    private DrawdownCapacity capacityOf(FacilityForDrawdown facility) {
        return new DrawdownCapacity(facility.sharePie(), loans.findSharePieByFacilityId(facility.id()));
    }

    private FacilityForDrawdown visibleFacility(DrawdownAnswers drawdown, ActingUser user) {
        // NFR-007: only the lead bank of the facility's deal sees its drawdowns; others get "not found".
        FacilityForDrawdown facility = facilities.findForDrawdown(drawdown.facilityId())
                .filter(f -> user.belongsTo(f.leadOrganizationId()))
                .orElseThrow(() -> notFound(drawdown.id()));
        if (!user.hasRole(ActingUser.BUSINESS_USER)) {
            throw new ForbiddenException("ドローダウンの実行は、業務ユーザーだけができます。");
        }
        return facility;
    }

    // UC-018 A7 (NFR-003): the drawdown has not changed since step 2.
    private static void requireShown(DrawdownAnswers drawdown, int shownVersion) {
        if (drawdown.version() != shownVersion) {
            throw new ConcurrentChangeException(
                    "ドローダウンが、別の操作で変わりました。最新の内容を読み直してから、やり直してください。");
        }
    }

    private static ConcurrentChangeException loanChanged() {
        return new ConcurrentChangeException(
                "ローンが、別の操作で変わりました。最新の内容を読み直してから、やり直してください。");
    }

    private static NotFoundException notFound(long drawdownId) {
        return new NotFoundException("ドローダウンが見つかりません: " + drawdownId);
    }

    private DrawdownNotExecutableException notExecutable(DrawdownAnswers drawdown, ExecutionBlocker blocker) {
        LocalDate date = drawdown.terms().drawdownDate();
        List<UnconfirmedParticipant> unconfirmed = List.of();
        BigDecimal difference = drawdown.answersComplete() ? drawdown.difference() : null;
        String message = switch (blocker) {
            case DRAWDOWN_EXECUTED -> "ドローダウンはすでに実行済みです。";
            case DRAWDOWN_CANCELLED -> "ドローダウンは取り消されたため、実行できません。";
            case PAST_DRAWDOWN_DATE -> "実行日(" + date + ")を過ぎたため、実行できません。取り消すだけです。";
            case DRAWDOWN_DATE_NOT_BUSINESS_DAY -> "実行日(" + date + ")が銀行営業日でなくなったため、実行できません。"
                    + "取り消すだけです。";
            case UNCONFIRMED_ANSWERS -> {
                Map<Long, String> names = names(drawdown);
                unconfirmed = drawdown.unconfirmed().stream()
                        .map(c -> new UnconfirmedParticipant(c.organizationId(), names.get(c.organizationId())))
                        .toList();
                yield "拠出の回答が確定していない参加金融機関があります: "
                        + String.join("、", unconfirmed.stream().map(UnconfirmedParticipant::organizationName).toList());
            }
            case AMOUNT_MISMATCH -> "確定した拠出額の合計(" + yen(drawdown.confirmedTotal()) + " 円)が、引き出す額に "
                    + yen(difference.abs()) + " 円" + (difference.signum() < 0 ? "足りません" : "を超えています")
                    + "。依頼額を指定し直すか、ドローダウンを取り消してください。";
            case SCHEDULE_NOT_POSSIBLE -> "この返済期間と年利では、最終回より前に元本の残りがなくなるため、返済予定表を"
                    + "作れません。実行できません。";
            case BEFORE_DRAWDOWN_DATE -> "実行日(" + date + ")より前のため、まだ実行できません。実行日の当日に実行できます。";
        };
        return new DrawdownNotExecutableException(message, blocker.name(), date, unconfirmed, difference);
    }

    private DrawdownExecutionView view(DrawdownAnswers drawdown, FacilityForDrawdown facility) {
        Map<Long, String> names = names(drawdown);
        ExecutionCircumstances circumstances = circumstances(drawdown);
        Optional<Loan> loan = loans.findByFacilityId(facility.id());
        SharePie loanPie = loan.map(Loan::sharePie).orElseGet(() -> new SharePie(Map.of()));
        DrawdownCapacity capacity = new DrawdownCapacity(facility.sharePie(), loanPie);
        List<DrawdownExecutionView.AnsweredContribution> contributions = drawdown.contributions().stream()
                .map(c -> new DrawdownExecutionView.AnsweredContribution(c.organizationId(),
                        names.get(c.organizationId()), c.requestedAmount(), c.requestRevision(), c.answer(),
                        c.answeredAmount(), capacity.contributionRoom(c.organizationId()),
                        circumstances.stalledAnswers().contains(c.organizationId())))
                .toList();
        List<DrawdownExecutionView.LoanShare> loanShares = loanPie.shares().entrySet().stream()
                .map(share -> new DrawdownExecutionView.LoanShare(share.getKey(),
                        names.getOrDefault(share.getKey(), ""), share.getValue()))
                .toList();
        List<DrawdownExecutionView.Installment> schedule = drawdowns.findSchedule(drawdown.id()).installments().stream()
                .map(i -> new DrawdownExecutionView.Installment(i.installmentNo(), i.dueDate(), i.principal(),
                        i.interest(), i.payment()))
                .toList();
        var terms = drawdown.terms();
        return new DrawdownExecutionView(drawdown.id(), drawdown.facilityId(), facility.currency(), drawdown.status(),
                drawdown.version(), drawdown.executedAt(), terms.amount(), terms.purpose(), terms.drawdownDate(),
                terms.annualInterestRate(), terms.termMonths(), terms.repaymentMethod().name(),
                terms.repaymentCycle().name(), contributions, drawdown.confirmedTotal(),
                drawdown.answersComplete() ? drawdown.difference() : null,
                drawdown.executionBlocker(circumstances).orElse(null), drawdown.respecifiable(circumstances),
                loan.map(Loan::version).orElse(null), loanShares, loanPie.total(), schedule);
    }

    private Map<Long, String> names(DrawdownAnswers drawdown) {
        Set<Long> ids = new HashSet<>();
        drawdown.contributions().forEach(c -> ids.add(c.organizationId()));
        return organizations.namesOf(ids);
    }

    /** UC-018 step 7: 借り手と各参加金融機関に、実行したことを届ける。 */
    private void notifyExecuted(FacilityForDrawdown facility, DrawdownAnswers executed) {
        String drawdown = "ドローダウン(実行日 " + executed.terms().drawdownDate() + ")が実行されました。";
        // #104: the borrower's notice is about the drawdown's repayment schedule, which the borrower sees in UC-008
        // (not built yet). It is not the contribution request (drawdown:{id}) the participants open, so it opens nothing.
        send(facility.borrowerOrganizationId(), "repayment-schedule:" + executed.id(),
                drawdown + "引き出した額は " + yen(executed.terms().amount()) + " 円です。");
        executed.contributions().forEach(c -> send(c.organizationId(), executed, drawdown + "引き出した額 "
                + yen(executed.terms().amount()) + " 円のうち、貴社の拠出額は " + yen(c.answeredAmount()) + " 円です。"));
    }

    // UC-018 BR-010: Once cancelled, every participant gets a notice.
    private void notifyCancelled(DrawdownAnswers cancelled) {
        String message = "ドローダウン(実行日 " + cancelled.terms().drawdownDate() + "、引き出す額 "
                + yen(cancelled.terms().amount()) + " 円)が取り消されました。";
        cancelled.contributions().forEach(c -> send(c.organizationId(), cancelled, message));
    }

    /** UC-018 A1 step 2、A2 step 4: 依頼額を変えた参加金融機関に、拠出の依頼を届ける。 */
    private void notifyRespecified(
            FacilityForDrawdown facility, DrawdownAnswers drawdown, List<DrawdownContribution> changed) {
        for (DrawdownContribution contribution : changed) {
            // UC-018 BR-011 (UC-016 BR-010): Not to the lead bank, nor to a participant asked for 0 yen.
            if (contribution.organizationId() == facility.leadOrganizationId()
                    || contribution.requestedAmount().signum() == 0) {
                continue;
            }
            send(contribution.organizationId(), drawdown, "ドローダウンの拠出の依頼額が指定し直されました。実行日は "
                    + drawdown.terms().drawdownDate() + "、貴社への拠出の依頼額は " + yen(contribution.requestedAmount())
                    + " 円です。");
        }
    }

    private void send(long organizationId, DrawdownAnswers drawdown, String message) {
        send(organizationId, "drawdown:" + drawdown.id(), message);
    }

    private void send(long organizationId, String subjectRef, String message) {
        members.activeMembers(organizationId).forEach(member -> notices.send(member.userId(), subjectRef, message));
    }

    private static String yen(BigDecimal amount) {
        return String.format("%,d", amount.longValueExact());
    }
}
