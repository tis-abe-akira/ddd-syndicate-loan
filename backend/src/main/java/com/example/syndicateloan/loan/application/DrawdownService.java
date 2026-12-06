package com.example.syndicateloan.loan.application;

import com.example.syndicateloan.facility.Facilities;
import com.example.syndicateloan.facility.FacilityForDrawdown;
import com.example.syndicateloan.loan.ContributionRoomExceededException;
import com.example.syndicateloan.loan.RateIndexUnavailableException;
import com.example.syndicateloan.loan.application.DrawdownRequestView.BlockedReason;
import com.example.syndicateloan.loan.application.DrawdownRequestView.Contribution;
import com.example.syndicateloan.loan.application.DrawdownRequestView.Participant;
import com.example.syndicateloan.loan.application.DrawdownRequestView.RequestedDrawdown;
import com.example.syndicateloan.loan.domain.BaseRate;
import com.example.syndicateloan.loan.domain.Drawdown;
import com.example.syndicateloan.loan.domain.DrawdownCapacity;
import com.example.syndicateloan.loan.domain.DrawdownInput;
import com.example.syndicateloan.loan.domain.DrawdownRepository;
import com.example.syndicateloan.loan.domain.DrawdownRequesting;
import com.example.syndicateloan.loan.domain.DrawdownTerms;
import com.example.syndicateloan.loan.domain.LoanRepository;
import com.example.syndicateloan.loan.domain.RateIndexClient;
import com.example.syndicateloan.notification.Notices;
import com.example.syndicateloan.organization.ActingUser;
import com.example.syndicateloan.organization.Members;
import com.example.syndicateloan.organization.Organizations;
import com.example.syndicateloan.shared.BankCalendar;
import com.example.syndicateloan.shared.BusinessRuleException;
import com.example.syndicateloan.shared.ForbiddenException;
import com.example.syndicateloan.shared.InvalidInputException;
import com.example.syndicateloan.shared.NotFoundException;
import com.example.syndicateloan.shared.SharePie;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** UC-016 ドローダウンを依頼する: step 1〜11 と A1〜A6(A7 は画面が入力を捨てるだけで、サーバーは何もしない)。 */
@Service
@Transactional(readOnly = true)
public class DrawdownService {

    private static final String REQUESTED_DRAWDOWN_EXISTS =
            "依頼中のドローダウンがあります。それを実行するか取り消すまで、新しい依頼はできません。";

    private final Facilities facilities;
    private final LoanRepository loans;
    private final DrawdownRepository drawdowns;
    private final BankCalendar bankCalendar;
    private final Organizations organizations;
    private final Members members;
    private final Notices notices;
    private final RateIndexClient rateIndex;
    private final Clock clock;

    public DrawdownService(Facilities facilities, LoanRepository loans, DrawdownRepository drawdowns,
            BankCalendar bankCalendar, Organizations organizations, Members members, Notices notices,
            RateIndexClient rateIndex, Clock clock) {
        this.facilities = facilities;
        this.loans = loans;
        this.drawdowns = drawdowns;
        this.bankCalendar = bankCalendar;
        this.organizations = organizations;
        this.members = members;
        this.notices = notices;
        this.rateIndex = rateIndex;
        this.clock = clock;
    }

    /** UC-016 step 1、2(と A2): 依頼を始め、利用可能額と各参加金融機関の拠出の余地を示す。 */
    public DrawdownRequestView start(long facilityId, ActingUser user) {
        FacilityForDrawdown facility = visibleFacility(facilityId, user);
        DrawdownCapacity capacity = capacityOf(facility);
        Optional<Drawdown> requested = drawdowns.findRequestedByFacilityId(facilityId);
        Map<Long, String> names = organizations.namesOf(facility.sharePie().shares().keySet());

        List<Participant> participants = capacity.contributionRooms().entrySet().stream()
                .map(room -> new Participant(room.getKey(), names.get(room.getKey()),
                        capacity.facilitySharePie().shareOf(room.getKey()),
                        capacity.loanSharePie().shareOf(room.getKey()), room.getValue()))
                .toList();
        return new DrawdownRequestView(facility.id(), facility.currency(), facility.commitmentAmount(),
                facility.startDate(), facility.endDate(), capacity.availableAmount(), participants,
                blockedReason(facility, requested), requested.map(d -> summary(d, names)).orElse(null));
    }

    /**
     * UC-016 step 4、5(と A1): 金利指標サービスから基準金利を得る。待つ間、データベースの接続を持たない
     * (NFR-012)。
     *
     * @throws RateIndexUnavailableException 基準金利を今は得られないとき(A1)。依頼はそのまま続けられる(BR-009)
     */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public BaseRate baseRate(long facilityId, ActingUser user) {
        visibleFacility(facilityId, user);
        return rateIndex.baseRate();
    }

    /**
     * UC-016 step 7〜10(と A2〜A6): 依頼を確かめ、拠出の依頼額を決め、ドローダウンを依頼中として記録して、
     * 参加金融機関にお知らせを届ける。どれかが失敗すれば、何も記録しない(NFR-002)。
     *
     * @throws BusinessRuleException             ファシリティが FIXED でないか、依頼中のドローダウンがあるとき(A2)
     * @throws InvalidInputException             直すべき項目があるとき(A3、A4、A5、A6 step 3)
     * @throws ContributionRoomExceededException 按分した依頼額が拠出の余地を超えるとき(A6 step 1)
     */
    @Transactional
    public Drawdown request(long facilityId, DrawdownInput input, ActingUser user) {
        FacilityForDrawdown facility = visibleFacility(facilityId, user);
        if (!facility.fixed()) {
            throw new BusinessRuleException("ファシリティが確定していないため、ドローダウンを依頼できません。");
        }
        // UC-016 BR-007: a facility has at most one requested drawdown (A2).
        if (drawdowns.findRequestedByFacilityId(facilityId).isPresent()) {
            throw new BusinessRuleException(REQUESTED_DRAWDOWN_EXISTS);
        }
        DrawdownCapacity capacity = capacityOf(facility);

        // UC-016 BR-004: "today" is the date in Japan (ClockConfiguration).
        LocalDate today = LocalDate.now(clock);
        DrawdownTerms terms = DrawdownRequesting.validate(facility, capacity, input, today, bankCalendar::isBusinessDay);
        // UC-016 BR-005: the last tie-break of the leftover yen is the participants' registration order.
        List<Long> registrationOrder = organizations.inRegistrationOrder(facility.sharePie().shares().keySet());
        SharePie contributions = DrawdownRequesting.contributions(
                capacity, terms.amount(), input.contributions(), registrationOrder);

        Drawdown drawdown = drawdowns.insert(Drawdown.request(facilityId, terms, contributions));
        notifyParticipants(facility, drawdown);
        return drawdown;
    }

    private DrawdownCapacity capacityOf(FacilityForDrawdown facility) {
        return new DrawdownCapacity(facility.sharePie(), loans.findSharePieByFacilityId(facility.id()));
    }

    private FacilityForDrawdown visibleFacility(long facilityId, ActingUser user) {
        // NFR-007: only the lead bank of the facility's deal sees its drawdowns; others get "not found".
        FacilityForDrawdown facility = facilities.findForDrawdown(facilityId)
                .filter(f -> user.belongsTo(f.leadOrganizationId()))
                .orElseThrow(() -> new NotFoundException("ファシリティが見つかりません: " + facilityId));
        if (!user.hasRole(ActingUser.BUSINESS_USER)) {
            throw new ForbiddenException("ドローダウンの依頼は、業務ユーザーだけができます。");
        }
        return facility;
    }

    private static BlockedReason blockedReason(FacilityForDrawdown facility, Optional<Drawdown> requested) {
        if (!facility.fixed()) {
            return BlockedReason.FACILITY_NOT_FIXED;
        }
        // UC-016 BR-007: a facility has at most one requested drawdown (A2).
        if (requested.isPresent()) {
            return BlockedReason.DRAWDOWN_REQUESTED;
        }
        return null;
    }

    private static RequestedDrawdown summary(Drawdown drawdown, Map<Long, String> names) {
        DrawdownTerms terms = drawdown.terms();
        List<Contribution> contributions = drawdown.contributions().shares().entrySet().stream()
                .map(c -> new Contribution(c.getKey(), names.get(c.getKey()), c.getValue()))
                .toList();
        return new RequestedDrawdown(drawdown.id(), terms.amount(), terms.purpose(), terms.drawdownDate(),
                terms.annualInterestRate(), terms.termMonths(), terms.repaymentMethod().name(),
                terms.repaymentCycle().name(), contributions);
    }

    /** UC-016 step 10: 参加金融機関に拠出の依頼を届ける。 */
    private void notifyParticipants(FacilityForDrawdown facility, Drawdown drawdown) {
        drawdown.contributions().shares().forEach((organizationId, amount) -> {
            // UC-016 BR-010: Not to the lead bank, nor to a participant asked for 0 yen.
            if (organizationId == facility.leadOrganizationId() || amount.signum() == 0) {
                return;
            }
            String message = "ドローダウンの拠出の依頼が届きました。実行日は " + drawdown.terms().drawdownDate()
                    + "、貴社への拠出の依頼額は " + yen(amount) + " 円です。";
            members.activeMembers(organizationId).forEach(member ->
                    notices.send(member.userId(), "drawdown:" + drawdown.id(), message));
        });
    }

    private static String yen(BigDecimal amount) {
        return String.format("%,d", amount.longValueExact());
    }
}
