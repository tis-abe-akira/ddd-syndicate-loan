package com.example.syndicateloan.workflow.web;

import com.example.syndicateloan.workflow.ApprovalHistory;
import com.example.syndicateloan.workflow.ApprovalView;
import com.example.syndicateloan.workflow.StepKind;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

/**
 * 承認経路の一つの段と、その判断(UC-025・UC-026 step 2、UC-027 step 2、UC-030 step 4)。
 *
 * @param kind         段の種類
 * @param order        メイントラックの中の順番。メイントラック以外は null
 * @param positionName この段に求めた職位。なければ null
 * @param actorId      判断する(報告では受け取る)利用者
 * @param actorName    その氏名
 * @param decision     PENDING、APPROVED、SENT_BACK、REJECTED、NOTIFIED、SKIPPED。照会では NOT_REPORTED もある
 * @param comment      コメント。なければ null
 * @param decidedAt    判断した日時。なければ null
 * @param confirmedAt  報告先が報告を確認した日時(UC-027)。報告先の段でないか、確認していなければ null
 */
public record ApprovalStepResponse(
        StepKind kind,
        @Schema(types = {"integer", "null"}) Integer order,
        @Schema(types = {"string", "null"}) String positionName,
        long actorId,
        String actorName,
        String decision,
        @Schema(types = {"string", "null"}) String comment,
        @Schema(types = {"string", "null"}) LocalDateTime decidedAt,
        @Schema(types = {"string", "null"}) LocalDateTime confirmedAt) {

    static ApprovalStepResponse of(ApprovalHistory.Step step) {
        return new ApprovalStepResponse(step.kind(), step.order(), step.positionName(), step.actorId(),
                step.actorName(), step.decision(), step.comment(), step.decidedAt(), step.confirmedAt());
    }

    static ApprovalStepResponse of(ApprovalView.Step step) {
        return new ApprovalStepResponse(step.kind(), step.order(), step.positionName(), step.actorId(),
                step.actorName(), step.decision(), step.comment(), step.decidedAt(), null);
    }
}
