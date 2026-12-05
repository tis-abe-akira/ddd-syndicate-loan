package com.example.syndicateloan.workflow.web;

import com.example.syndicateloan.workflow.ApprovalHistory;
import java.util.List;

/** UC-030 BR-004: 一つの申請の回の承認経路。 */
public record ApprovalRoundResponse(int round, List<ApprovalStepResponse> steps) {

    static ApprovalRoundResponse of(ApprovalHistory.Round round) {
        return new ApprovalRoundResponse(round.round(), round.steps().stream().map(ApprovalStepResponse::of).toList());
    }
}
