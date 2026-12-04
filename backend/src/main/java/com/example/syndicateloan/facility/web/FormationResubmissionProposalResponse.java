package com.example.syndicateloan.facility.web;

import com.example.syndicateloan.facility.application.FormationResubmissionProposal;
import com.example.syndicateloan.facility.web.FormationApprovalProposalResponse.ApprovalCandidateResponse;
import com.example.syndicateloan.facility.web.FormationApprovalProposalResponse.ProposedStepResponse;
import com.example.syndicateloan.workflow.ApprovalView;
import com.example.syndicateloan.workflow.ProposedRoute;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;
import java.util.List;

/**
 * UC-015 A11(UC-028 step 2〜4): 差し戻された組成の稟議と、直したファシリティで作った新しい回の承認経路の案。
 *
 * @param facilityId       直したファシリティ
 * @param facilityVersion  再申請のときに送り返すファシリティのバージョン
 * @param requestId        差し戻された稟議
 * @param requestVersion   再申請のときに送り返す稟議のバージョン
 * @param round            差し戻された回
 * @param title            件名の案(前の回の件名)
 * @param body             本文の案(前の回の本文)
 * @param previousSteps    前の回の承認経路の各段と、その判断とコメント
 * @param routeRuleId      新しい回の経路の案を出した規則
 * @param routeRuleVersion 再申請のときに送り返す規則のバージョン
 * @param steps            新しい回の承認経路の案
 */
public record FormationResubmissionProposalResponse(
        long facilityId,
        int facilityVersion,
        long requestId,
        int requestVersion,
        int round,
        String title,
        @Schema(types = {"string", "null"}) String body,
        List<PreviousStepResponse> previousSteps,
        long routeRuleId,
        int routeRuleVersion,
        List<ProposedStepResponse> steps) {

    static FormationResubmissionProposalResponse of(FormationResubmissionProposal proposal) {
        ApprovalView previous = proposal.resubmission().previous();
        ProposedRoute route = proposal.resubmission().route();
        return new FormationResubmissionProposalResponse(proposal.facilityId(), proposal.facilityVersion(),
                previous.id(), previous.version(), previous.round(), route.title(), previous.body(),
                previous.steps().stream()
                        .map(s -> new PreviousStepResponse(s.kind().name(), s.order(), s.positionName(), s.actorId(),
                                s.actorName(), s.decision(), s.comment(), s.decidedAt()))
                        .toList(),
                route.routeRuleId(), route.routeRuleVersion(),
                route.steps().stream().map(s -> new ProposedStepResponse(s.kind().name(), s.order(), s.positionName(),
                        s.userId(), s.candidates().stream()
                                .map(c -> new ApprovalCandidateResponse(c.userId(), c.name(), c.positionName()))
                                .toList()))
                        .toList());
    }

    /**
     * 前の回の承認経路の一つの段。
     *
     * @param kind         CONSULTATION、MAIN、REPORT
     * @param order        メイントラックの中の順番。メイントラック以外は null
     * @param positionName この段に求めた職位。なければ null
     * @param actorId      判断した(報告では受け取る)利用者
     * @param actorName    その氏名
     * @param decision     判断(PENDING、APPROVED、SENT_BACK、REJECTED、NOTIFIED、SKIPPED)
     * @param comment      コメント。なければ null
     * @param decidedAt    判断した日時。なければ null
     */
    public record PreviousStepResponse(
            String kind,
            @Schema(types = {"integer", "null"}) Integer order,
            @Schema(types = {"string", "null"}) String positionName,
            long actorId,
            String actorName,
            String decision,
            @Schema(types = {"string", "null"}) String comment,
            @Schema(types = {"string", "null"}) LocalDateTime decidedAt) {
    }
}
