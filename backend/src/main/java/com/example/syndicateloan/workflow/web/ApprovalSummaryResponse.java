package com.example.syndicateloan.workflow.web;

import com.example.syndicateloan.workflow.ApprovalStatus;
import com.example.syndicateloan.workflow.ApprovalSummary;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

/** UC-030 step 2: 一覧の一行。decidedAt は承認済か否決のときだけ。 */
public record ApprovalSummaryResponse(
        long id,
        String title,
        String subjectType,
        ApprovalStatus status,
        long drafterId,
        String drafterName,
        LocalDateTime submittedAt,
        @Schema(types = {"string", "null"}) LocalDateTime decidedAt) {

    static ApprovalSummaryResponse of(ApprovalSummary summary) {
        return new ApprovalSummaryResponse(summary.id(), summary.title(), summary.subjectType(), summary.status(),
                summary.drafterId(), summary.drafterName(), summary.submittedAt(), summary.decidedAt());
    }
}
