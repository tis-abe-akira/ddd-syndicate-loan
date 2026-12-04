package com.example.syndicateloan.facility.web;

import com.example.syndicateloan.facility.application.FormationRedraftProposal;
import com.example.syndicateloan.facility.web.FormationApprovalProposalResponse.ApprovalCandidateResponse;
import com.example.syndicateloan.facility.web.FormationApprovalProposalResponse.ProposedStepResponse;
import com.example.syndicateloan.facility.web.FormationResubmissionProposalResponse.PreviousStepResponse;
import com.example.syndicateloan.workflow.ApprovalView;
import com.example.syndicateloan.workflow.ProposedRoute;
import java.util.List;
import java.util.Map;

/**
 * UC-015 A4(UC-029 step 2〜5): 否決された組成の稟議と、直したファシリティで変えた条件と、新しい稟議の承認経路の案。
 *
 * @param facilityId         直したファシリティ
 * @param facilityVersion    再起案のときに送り返すファシリティのバージョン
 * @param rejectedRequestId  否決された稟議。再起案のときに送り返す
 * @param rejectedTitle      否決された稟議の件名
 * @param rejectedSteps      否決された稟議の承認経路の各段と、その判断とコメント
 * @param rejectedConditions 否決された稟議の条件
 * @param changedConditions  否決された稟議から変えた条件の名前
 * @param routeRuleId        経路の案を出した規則
 * @param routeRuleVersion   再起案のときに送り返す規則のバージョン
 * @param title              件名の案
 * @param steps              承認経路の案
 */
public record FormationRedraftProposalResponse(
        long facilityId,
        int facilityVersion,
        long rejectedRequestId,
        String rejectedTitle,
        List<PreviousStepResponse> rejectedSteps,
        Map<String, String> rejectedConditions,
        List<String> changedConditions,
        long routeRuleId,
        int routeRuleVersion,
        String title,
        List<ProposedStepResponse> steps) {

    static FormationRedraftProposalResponse of(FormationRedraftProposal proposal) {
        ApprovalView rejected = proposal.redraft().rejected();
        ProposedRoute route = proposal.redraft().route();
        return new FormationRedraftProposalResponse(proposal.facilityId(), proposal.facilityVersion(),
                rejected.id(), rejected.title(),
                rejected.steps().stream()
                        .map(s -> new PreviousStepResponse(s.kind().name(), s.order(), s.positionName(), s.actorId(),
                                s.actorName(), s.decision(), s.comment(), s.decidedAt()))
                        .toList(),
                rejected.conditions(), proposal.redraft().changedConditions(),
                route.routeRuleId(), route.routeRuleVersion(), route.title(),
                route.steps().stream().map(s -> new ProposedStepResponse(s.kind().name(), s.order(), s.positionName(),
                        s.userId(), s.candidates().stream()
                                .map(c -> new ApprovalCandidateResponse(c.userId(), c.name(), c.positionName()))
                                .toList()))
                        .toList());
    }
}
