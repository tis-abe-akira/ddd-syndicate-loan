package com.example.syndicateloan.workflow.web;

import com.example.syndicateloan.workflow.ApprovalStatus;
import com.example.syndicateloan.workflow.AssignedApproval;
import com.example.syndicateloan.workflow.StepKind;
import java.time.LocalDateTime;

/** UC-025・UC-026 step 1: 利用者が今判断する番の稟議。kind は利用者の段の種類。 */
public record AssignedApprovalResponse(long requestId, String title, ApprovalStatus status, StepKind kind,
        LocalDateTime submittedAt) {

    static AssignedApprovalResponse of(AssignedApproval assigned) {
        return new AssignedApprovalResponse(assigned.requestId(), assigned.title(), assigned.status(),
                assigned.kind(), assigned.submittedAt());
    }
}
