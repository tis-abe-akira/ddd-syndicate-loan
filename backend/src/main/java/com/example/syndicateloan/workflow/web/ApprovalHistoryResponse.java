package com.example.syndicateloan.workflow.web;

import com.example.syndicateloan.workflow.ApprovalHistory;
import com.example.syndicateloan.workflow.ApprovalStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/** UC-030 step 4、5: 稟議の中身と、申請の回ごとの判断の経緯、再起案のつながり。 */
public record ApprovalHistoryResponse(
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
        int round,
        LocalDateTime submittedAt,
        @Schema(types = {"string", "null"}) LocalDateTime decidedAt,
        List<ApprovalRoundResponse> rounds,
        @Schema(types = {"integer", "null"}) Long redraftedFromId,
        @Schema(types = {"integer", "null"}) Long redraftedToId) {

    static ApprovalHistoryResponse of(ApprovalHistory h) {
        return new ApprovalHistoryResponse(h.id(), h.title(), h.body(), h.subjectType(), h.subjectRef(),
                h.drafterId(), h.drafterName(), h.attributes(), h.conditions(), h.status(), h.round(),
                h.submittedAt(), h.decidedAt(), h.rounds().stream().map(ApprovalRoundResponse::of).toList(),
                h.redraftedFromId(), h.redraftedToId());
    }
}
