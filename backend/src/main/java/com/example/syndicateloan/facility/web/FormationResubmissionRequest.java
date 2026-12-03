package com.example.syndicateloan.facility.web;

import com.example.syndicateloan.facility.web.FormationApprovalRequest.ApprovalStepRequest;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;

/**
 * UC-015 A11(UC-028 step 5、6): 差し戻された組成の稟議の再申請。稟議の中身はサーバーがファシリティから組み立てる。
 *
 * @param facilityVersion  案と一緒に受け取ったファシリティのバージョン
 * @param requestId        差し戻された稟議
 * @param requestVersion   案と一緒に受け取った稟議のバージョン
 * @param routeRuleId      新しい回の経路の案を出した規則
 * @param routeRuleVersion 規則のバージョン
 * @param title            件名
 * @param body             本文
 * @param steps            起案者が直した、新しい回の承認経路
 */
public record FormationResubmissionRequest(
        int facilityVersion,
        long requestId,
        int requestVersion,
        long routeRuleId,
        int routeRuleVersion,
        @Schema(types = {"string", "null"}) String title,
        @Schema(types = {"string", "null"}) String body,
        @NotNull @Valid List<ApprovalStepRequest> steps) {
}
