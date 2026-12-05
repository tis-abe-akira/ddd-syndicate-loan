package com.example.syndicateloan.workflow.web;

import com.example.syndicateloan.workflow.ApprovalStatus;
import com.example.syndicateloan.workflow.ApprovalView;
import com.example.syndicateloan.workflow.DecisionNotAllowedException;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * UC-025・UC-026 step 2、8: 判断する稟議と、今の回の承認経路。
 *
 * @param version       判断のときに送り返すバージョン
 * @param blockedReason 今は判断できない理由(A2)。判断できるなら null
 */
public record ApprovalViewResponse(
        long id,
        String title,
        @Schema(types = {"string", "null"}) String body,
        ApprovalStatus status,
        int round,
        int version,
        long drafterId,
        String drafterName,
        String subjectType,
        String subjectRef,
        Map<String, BigDecimal> attributes,
        Map<String, String> conditions,
        List<ApprovalStepResponse> steps,
        @Schema(types = {"string", "null"}) DecisionNotAllowedException.Reason blockedReason) {

    static ApprovalViewResponse of(ApprovalView view) {
        return new ApprovalViewResponse(view.id(), view.title(), view.body(), view.status(), view.round(),
                view.version(), view.drafterId(), view.drafterName(), view.subjectType(), view.subjectRef(),
                view.attributes(), view.conditions(), view.steps().stream().map(ApprovalStepResponse::of).toList(),
                view.blockedReason());
    }
}
