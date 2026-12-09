package com.example.syndicateloan.loan.application;

import com.example.syndicateloan.facility.Facilities;
import com.example.syndicateloan.loan.application.ContributionApprovalSubject.Ref;
import com.example.syndicateloan.loan.domain.ContributionAnswer;
import com.example.syndicateloan.loan.domain.ContributionRequest;
import com.example.syndicateloan.loan.domain.DrawdownAnswers;
import com.example.syndicateloan.loan.domain.DrawdownContribution;
import com.example.syndicateloan.loan.domain.DrawdownRepository;
import com.example.syndicateloan.notification.Notices;
import com.example.syndicateloan.organization.Members;
import com.example.syndicateloan.organization.Organizations;
import com.example.syndicateloan.workflow.ApprovalCompleted;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * 回答の稟議の結果を受けて、拠出の回答を確定するか、未回答のまま残す(UC-017 BR-003、BR-005)。
 *
 * すべての回答が確定したら、リード銀行に回答がそろったことを届ける(UC-017 BR-003、UC-018 の Trigger)。
 *
 * <p>稟議の判断と同じトランザクションで動く。承認されても回答を確定しない場合(取り消されたドローダウン、指定し直す前の
 * 依頼額への稟議)は、判断を取り消さず、回答を未回答のまま残す。
 */
@Component
public class ContributionApprovalOutcomeListener {

    private final DrawdownRepository drawdowns;
    private final Facilities facilities;
    private final Organizations organizations;
    private final Members members;
    private final Notices notices;

    public ContributionApprovalOutcomeListener(DrawdownRepository drawdowns, Facilities facilities,
            Organizations organizations, Members members, Notices notices) {
        this.drawdowns = drawdowns;
        this.facilities = facilities;
        this.organizations = organizations;
        this.members = members;
        this.notices = notices;
    }

    @EventListener
    public void on(ApprovalCompleted event) {
        ContributionApprovalSubject.parse(event.subjectType(), event.subjectRef()).ifPresent(ref ->
                drawdowns.lockContributionRequest(ref.drawdownId(), ref.organizationId())
                        .ifPresent(request -> apply(event, ref, request)));
    }

    private void apply(ApprovalCompleted event, Ref ref, ContributionRequest request) {
        DrawdownContribution contribution = request.contribution();
        switch (event.outcome()) {
            // UC-017 BR-003: The final approval confirms the answer, unless the drawdown was cancelled
            // (UC-018 BR-010) or the amount was specified again (BR-005).
            case APPROVED -> contribution.confirmedBy(event.requestId(), ref.requestRevision(), request.drawdownStatus(),
                            ContributionApprovalSubject.approvedReply(event.conditions()))
                    .ifPresent(confirmed -> {
                        drawdowns.confirmContribution(confirmed);
                        notifyLeadBank(request, confirmed);
                        notifyAnswersComplete(request);
                    });
            // UC-017 BR-003: A rejected answer stays pending; it is not drafted again (A5).
            case REJECTED -> contribution.releasedFrom(event.requestId()).ifPresent(drawdowns::updateContribution);
            // UC-017 BR-003: A request sent back is not resubmitted; the answer stays in approval.
            case SENT_BACK -> {
            }
        }
    }

    // UC-017 BR-003: Once confirmed, the lead bank's users get a notice.
    private void notifyLeadBank(ContributionRequest request, DrawdownContribution confirmed) {
        long leadOrganizationId = facilities.findForDrawdown(request.facilityId()).orElseThrow().leadOrganizationId();
        String participant = organizations.namesOf(List.of(confirmed.organizationId()))
                .getOrDefault(confirmed.organizationId(), "");
        String message = participant + " のドローダウン(実行日 " + request.terms().drawdownDate()
                + ")への拠出の回答が確定しました。" + answerLabel(confirmed.answer()) + "、拠出額 "
                + String.format("%,d", confirmed.answeredAmount().longValueExact()) + " 円です。";
        members.activeMembers(leadOrganizationId).forEach(member ->
                notices.send(member.userId(), "drawdown:" + request.drawdownId(), message));
    }

    /**
     * UC-017 BR-003: すべての参加金融機関の回答が確定したら、リード銀行の担当者に、回答がそろったことを届ける
     * (UC-018 の Trigger)。お知らせから、ドローダウンの実行の画面に移る。回答の確定は、ドローダウンのロックの下で
     * 一つずつ進むので、最後の確定がほかのすべての確定を見る。
     */
    private void notifyAnswersComplete(ContributionRequest request) {
        DrawdownAnswers drawdown = drawdowns.findAnswers(request.drawdownId()).orElseThrow();
        // UC-017 BR-003: The notice that the answers are complete goes once every answer is confirmed.
        if (!drawdown.answersComplete()) {
            return;
        }
        long leadOrganizationId = facilities.findForDrawdown(request.facilityId()).orElseThrow().leadOrganizationId();
        String message = "ドローダウン(実行日 " + request.terms().drawdownDate() + ")への拠出の回答がそろいました。"
                + "確定した拠出額の合計は " + yen(drawdown.confirmedTotal()) + " 円、引き出す額は "
                + yen(drawdown.terms().amount()) + " 円です。";
        members.activeMembers(leadOrganizationId).forEach(member ->
                notices.send(member.userId(), "drawdown-execution:" + request.drawdownId(), message));
    }

    private static String yen(BigDecimal amount) {
        return String.format("%,d", amount.longValueExact());
    }

    private static String answerLabel(ContributionAnswer answer) {
        return switch (answer) {
            case ACCEPTED -> "応諾";
            case DECLINED -> "辞退";
            case INCREASED -> "増額";
            case PENDING -> throw new IllegalStateException("A confirmed answer is not pending");
        };
    }
}
