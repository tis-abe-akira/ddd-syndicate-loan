package com.example.syndicateloan.loan.application;

import com.example.syndicateloan.facility.Facilities;
import com.example.syndicateloan.facility.FacilityForDrawdown;
import com.example.syndicateloan.loan.RepaymentNotRecordableException;
import com.example.syndicateloan.loan.domain.Loan;
import com.example.syndicateloan.loan.domain.LoanRepaymentSchedule;
import com.example.syndicateloan.loan.domain.LoanRepository;
import com.example.syndicateloan.loan.domain.Repayment;
import com.example.syndicateloan.loan.domain.RepaymentBlocker;
import com.example.syndicateloan.loan.domain.RepaymentInput;
import com.example.syndicateloan.loan.domain.RepaymentRepository;
import com.example.syndicateloan.loan.domain.RepaymentScheduleItem;
import com.example.syndicateloan.organization.ActingUser;
import com.example.syndicateloan.organization.Organizations;
import com.example.syndicateloan.shared.BusinessRuleException;
import com.example.syndicateloan.shared.ConcurrentChangeException;
import com.example.syndicateloan.shared.ForbiddenException;
import com.example.syndicateloan.shared.InvalidInputException;
import com.example.syndicateloan.shared.NotFoundException;
import com.example.syndicateloan.shared.SharePie;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * UC-019 返済の入金を記録する: step 1〜9 と A1〜A4、A6、A7(A5 は画面を閉じるだけで、サーバーは何もしない)。
 * 入金と配分とローンのシェアパイ・状態は一つのトランザクションで記録し、どれかが失敗すれば何も変えない(NFR-002)。
 */
@Service
@Transactional(readOnly = true)
public class RepaymentService {

    private final LoanRepository loans;
    private final RepaymentRepository repayments;
    private final Facilities facilities;
    private final Organizations organizations;
    private final Clock clock;

    public RepaymentService(LoanRepository loans, RepaymentRepository repayments, Facilities facilities,
            Organizations organizations, Clock clock) {
        this.loans = loans;
        this.repayments = repayments;
        this.facilities = facilities;
        this.organizations = organizations;
        this.clock = clock;
    }

    /**
     * UC-019 step 1、2(と A1): 入金の記録を始め、入金を記録する行と、今のローンのシェアパイ、状態、元本の残高を示す。
     */
    public RepaymentRecordingView open(long facilityId, ActingUser user) {
        return view(visibleFacility(facilityId, user), LocalDate.now(clock));
    }

    /**
     * UC-019 step 3〜9: 記録を確定する。行の元本と利息を入金時点のローンのシェアパイで按分し、入金と配分を記録し、
     * 元本の配分をローンのシェアパイから引き、ローンの状態を更新する。
     *
     * @param shownLoanVersion step 2 で示したローンのバージョン。ローンがなかったなら null
     * @param input            選んだ行と、入力した入金日と入金額
     * @throws ConcurrentChangeException        step 2 の後か、確かめた後に、別の操作がローンを変えたか、同じ行の入金を
     *                                          記録したとき(A4)
     * @throws InvalidInputException            直すべき項目があるとき(A3)
     * @throws RepaymentNotRecordableException  選んだ行にこの入金を記録できないとき(A2、A6、A7)
     * @throws BusinessRuleException            元本の配分がローンの持分を超える参加金融機関があるとき
     */
    @Transactional
    public RecordedRepaymentView record(
            long facilityId, Integer shownLoanVersion, RepaymentInput input, ActingUser user) {
        FacilityForDrawdown facility = visibleFacility(facilityId, user);
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDate today = now.toLocalDate();
        Optional<Loan> existing = loans.findByFacilityId(facility.id());
        // UC-019 A4 (NFR-003): the loan and its share pie are the ones shown at step 2.
        if (!Objects.equals(existing.map(Loan::version).orElse(null), shownLoanVersion)) {
            throw new ConcurrentChangeException(
                    "ローンが、別の操作で変わりました。最新の内容を読み直してから、やり直してください。");
        }
        LoanRepaymentSchedule schedule = repayments.findSchedule(facility.id());
        // Step 5 (A3, then A7 (BR-002, BR-001), A6 (BR-008) and A2).
        RepaymentScheduleItem item = schedule.itemFor(input, today);
        Optional<RepaymentBlocker> blocker = schedule.blocker(item, input.amount(), today);
        if (blocker.isPresent()) {
            throw notRecordable(schedule, item, blocker.get());
        }
        // A row of the facility's schedule belongs to an executed drawdown, which made the loan (UC-018 BR-003).
        Loan loan = existing.orElseThrow();
        // Step 6 (BR-004).
        // UC-019 BR-007: The acting user and the time are recorded with the repayment.
        Repayment repayment = Repayment.of(loan, item, input.receivedOn(), user.userId(), now,
                organizations.inRegistrationOrder(loan.sharePie().shares().keySet()));
        // Step 7 (BR-005, BR-007) and step 8 (BR-006). The repayment is written before the loan: should the loan
        // have changed since it was read (A4), the whole transaction rolls back and nothing changes (NFR-002).
        Repayment recorded = repayments.insert(repayment);
        loans.save(loan.repaid(recorded, schedule.paid(item.id()), today));
        // Step 9.
        return new RecordedRepaymentView(recorded(recorded, item), view(facility, today));
    }

    private FacilityForDrawdown visibleFacility(long facilityId, ActingUser user) {
        // NFR-007: only the lead bank of the facility's deal sees its loan; others get "not found".
        FacilityForDrawdown facility = facilities.findForDrawdown(facilityId)
                .filter(f -> user.belongsTo(f.leadOrganizationId()))
                .orElseThrow(() -> new NotFoundException("ファシリティが見つかりません: " + facilityId));
        // UC-019 Preconditions: a business user of the lead bank records the repayments.
        if (!user.hasRole(ActingUser.BUSINESS_USER)) {
            throw new ForbiddenException("返済の入金の記録は、業務ユーザーだけができます。");
        }
        return facility;
    }

    private RepaymentNotRecordableException notRecordable(
            LoanRepaymentSchedule schedule, RepaymentScheduleItem item, RepaymentBlocker blocker) {
        RepaymentScheduleItem older = blocker == RepaymentBlocker.OLDER_ITEM_UNPAID
                ? schedule.olderUnpaid(item).orElseThrow()
                : null;
        String row = "第 " + item.installmentNo() + " 回(返済日 " + item.dueDate() + ")";
        String message = switch (blocker) {
            case ALREADY_PAID -> "選んだ行 " + row + " の入金は、すでに記録されています。";
            case NOT_DUE -> "選んだ行 " + row + " の返済日が来ていないため、入金を記録できません。返済日前の繰上返済は"
                    + "扱いません。";
            case OLDER_ITEM_UNPAID -> "同じドローダウンに、返済日の古い入金のない行 第 " + older.installmentNo()
                    + " 回(返済日 " + older.dueDate() + ")があります。返済日の古い行から順に記録してください。";
            case AMOUNT_MISMATCH -> "入金額が、行の額 " + yen(item.payment()) + " 円(元本 " + yen(item.principal())
                    + " 円、利息 " + yen(item.interest()) + " 円)と違います。一部入金と超過の入金は記録できません。";
        };
        return new RepaymentNotRecordableException(message, blocker.name(), summary(item),
                older == null ? null : summary(older));
    }

    private static RepaymentNotRecordableException.ScheduleItem summary(RepaymentScheduleItem item) {
        return new RepaymentNotRecordableException.ScheduleItem(item.id(), item.drawdownId(), item.installmentNo(),
                item.dueDate(), item.principal(), item.interest(), item.payment());
    }

    private RepaymentRecordingView view(FacilityForDrawdown facility, LocalDate today) {
        Optional<Loan> loan = loans.findByFacilityId(facility.id());
        SharePie pie = loan.map(Loan::sharePie).orElseGet(() -> new SharePie(Map.of()));
        Map<Long, String> names = organizations.namesOf(pie.shares().keySet());
        List<DrawdownExecutionView.LoanShare> shares = pie.shares().entrySet().stream()
                .map(share -> new DrawdownExecutionView.LoanShare(share.getKey(),
                        names.getOrDefault(share.getKey(), ""), share.getValue()))
                .toList();
        List<RepaymentRecordingView.DueItem> items = repayments.findSchedule(facility.id()).recordable(today).stream()
                .map(i -> new RepaymentRecordingView.DueItem(i.id(), i.drawdownId(), i.drawdownDate(),
                        i.installmentNo(), i.dueDate(), i.principal(), i.interest(), i.payment()))
                .toList();
        return new RepaymentRecordingView(facility.id(), facility.dealId(), facility.currency(), today,
                loan.map(Loan::status).orElse(null), loan.map(Loan::version).orElse(null), shares, pie.total(), items);
    }

    private RecordedRepaymentView.RecordedRepayment recorded(Repayment repayment, RepaymentScheduleItem item) {
        Map<Long, String> names = organizations.namesOf(repayment.principalDistribution().shares().keySet());
        List<RecordedRepaymentView.Distribution> distributions =
                repayment.principalDistribution().shares().entrySet().stream()
                        .map(share -> new RecordedRepaymentView.Distribution(share.getKey(),
                                names.getOrDefault(share.getKey(), ""), share.getValue(),
                                repayment.interestDistribution().shareOf(share.getKey())))
                        .toList();
        return new RecordedRepaymentView.RecordedRepayment(repayment.id(), item.id(), item.drawdownId(),
                item.installmentNo(), item.dueDate(), repayment.receivedOn(), repayment.principal(),
                repayment.interest(), repayment.recordedBy(), repayment.recordedAt(), distributions);
    }

    private static String yen(BigDecimal amount) {
        return String.format("%,d", amount.longValueExact());
    }
}
