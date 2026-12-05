package com.example.syndicateloan.workflow.web;

import com.example.syndicateloan.workflow.ApprovalStatus;
import com.example.syndicateloan.workflow.ReportView;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * UC-027 step 2、5: 報告先が開いた稟議。
 *
 * @param confirmable 報告を確認できるか(A2、A3 では false)
 * @param confirmedAt 報告を確認した日時。まだ確認していなければ null
 */
public record ReportViewResponse(
        long id,
        String title,
        @Schema(types = {"string", "null"}) String body,
        String subjectType,
        String subjectRef,
        long drafterId,
        String drafterName,
        Map<String, BigDecimal> attributes,
        Map<String, String> conditions,
        ApprovalStatus status,
        @Schema(types = {"string", "null"}) LocalDateTime decidedAt,
        int round,
        List<ApprovalStepResponse> steps,
        boolean confirmable,
        @Schema(types = {"string", "null"}) LocalDateTime confirmedAt) {

    static ReportViewResponse of(ReportView r) {
        return new ReportViewResponse(r.id(), r.title(), r.body(), r.subjectType(), r.subjectRef(), r.drafterId(),
                r.drafterName(), r.attributes(), r.conditions(), r.status(), r.decidedAt(), r.round(),
                r.steps().stream().map(ApprovalStepResponse::of).toList(), r.confirmable(), r.confirmedAt());
    }
}
