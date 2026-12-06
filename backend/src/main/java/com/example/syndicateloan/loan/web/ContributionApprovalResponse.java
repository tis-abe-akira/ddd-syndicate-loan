package com.example.syndicateloan.loan.web;

import com.example.syndicateloan.workflow.SubmittedApproval;

/**
 * UC-017 step 6: 申請した回答の稟議。自社の回答は、稟議の承認を待つ未回答のまま。
 *
 * @param requestId 稟議
 * @param status    稟議の状態(IN_CONSULTATION か IN_APPROVAL)
 */
public record ContributionApprovalResponse(long requestId, String status) {

    static ContributionApprovalResponse of(SubmittedApproval submitted) {
        return new ContributionApprovalResponse(submitted.requestId(), submitted.status().name());
    }
}
