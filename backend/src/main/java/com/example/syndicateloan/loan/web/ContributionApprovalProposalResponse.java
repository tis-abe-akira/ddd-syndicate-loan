package com.example.syndicateloan.loan.web;

import com.example.syndicateloan.loan.application.ContributionApprovalProposal;
import com.example.syndicateloan.loan.domain.ContributionAnswer;
import com.example.syndicateloan.workflow.ProposedRoute;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.List;

/**
 * UC-017 step 4、5: 業務ルールを満たした回答と、回答の稟議の承認経路の案。
 *
 * @param drawdownId       ドローダウン
 * @param requestRevision  申請のときに送り返す依頼額の版
 * @param answer           回答
 * @param amount           拠出額
 * @param routeRuleId      経路の案を出した規則
 * @param routeRuleVersion 申請のときに送り返す規則のバージョン
 * @param title            件名の案
 * @param steps            承認経路の段(合議先、メイントラックの順、報告先)
 */
public record ContributionApprovalProposalResponse(
        long drawdownId,
        int requestRevision,
        ContributionAnswer answer,
        BigDecimal amount,
        long routeRuleId,
        int routeRuleVersion,
        String title,
        List<ContributionRouteStepResponse> steps) {

    static ContributionApprovalProposalResponse of(ContributionApprovalProposal proposal) {
        ProposedRoute route = proposal.route();
        return new ContributionApprovalProposalResponse(proposal.drawdownId(), proposal.requestRevision(),
                proposal.reply().answer(), proposal.reply().amount(), route.routeRuleId(), route.routeRuleVersion(),
                route.title(), route.steps().stream()
                        .map(s -> new ContributionRouteStepResponse(s.kind().name(), s.order(), s.positionName(),
                                s.userId(), s.candidates().stream()
                                        .map(c -> new ContributionRouteCandidateResponse(c.userId(), c.name(),
                                                c.positionName()))
                                        .toList()))
                        .toList());
    }

    /**
     * 承認経路の一つの段。
     *
     * @param kind         CONSULTATION(合議先)、MAIN(メイントラック)、REPORT(報告先)
     * @param order        メイントラックの中の順番。メイントラック以外は null
     * @param positionName この段に求める職位。なければ null
     * @param userId       規則が自動で入れた利用者。決まらなければ null
     * @param candidates   この段に入れられる利用者
     */
    public record ContributionRouteStepResponse(
            String kind,
            @Schema(types = {"integer", "null"}) Integer order,
            @Schema(types = {"string", "null"}) String positionName,
            @Schema(types = {"integer", "null"}) Long userId,
            List<ContributionRouteCandidateResponse> candidates) {
    }

    /**
     * 段に入れられる利用者。
     *
     * @param userId       利用者
     * @param name         氏名
     * @param positionName 職位。なければ null
     */
    public record ContributionRouteCandidateResponse(
            long userId, String name, @Schema(types = {"string", "null"}) String positionName) {
    }
}
