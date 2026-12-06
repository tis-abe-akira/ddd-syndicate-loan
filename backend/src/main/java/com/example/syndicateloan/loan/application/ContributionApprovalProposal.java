package com.example.syndicateloan.loan.application;

import com.example.syndicateloan.loan.domain.ContributionReply;
import com.example.syndicateloan.workflow.ProposedRoute;

/**
 * UC-017 step 4、5(UC-024 step 4): 業務ルールを満たした回答と、その回答の稟議の承認経路の案と件名の案。
 *
 * @param drawdownId      ドローダウン
 * @param requestRevision 回答した依頼額の版。申請のときに送り返す
 * @param reply           回答と拠出額
 * @param route           承認経路の案
 */
public record ContributionApprovalProposal(
        long drawdownId, int requestRevision, ContributionReply reply, ProposedRoute route) {
}
