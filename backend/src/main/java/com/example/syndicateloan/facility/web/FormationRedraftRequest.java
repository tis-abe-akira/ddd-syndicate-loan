package com.example.syndicateloan.facility.web;

import com.example.syndicateloan.facility.web.FormationApprovalRequest.ApprovalStepRequest;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;

/**
 * UC-015 A4(UC-029 step 6、7): 否決された組成の稟議の再起案。稟議の中身はサーバーがファシリティから組み立てる。
 *
 * @param facilityVersion   案と一緒に受け取ったファシリティのバージョン
 * @param rejectedRequestId 否決された組成の稟議
 * @param routeRuleId       経路の案を出した規則
 * @param routeRuleVersion  規則のバージョン
 * @param title             件名
 * @param body              本文
 * @param steps             起案者が直した承認経路
 */
public record FormationRedraftRequest(
        int facilityVersion,
        long rejectedRequestId,
        long routeRuleId,
        int routeRuleVersion,
        @Schema(types = {"string", "null"}) String title,
        @Schema(types = {"string", "null"}) String body,
        @NotNull @Valid List<ApprovalStepRequest> steps) {
}
