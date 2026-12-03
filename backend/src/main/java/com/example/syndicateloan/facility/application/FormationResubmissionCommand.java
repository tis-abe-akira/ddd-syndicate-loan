package com.example.syndicateloan.facility.application;

import com.example.syndicateloan.workflow.ApprovalDraft.StepAssignment;
import java.util.List;

/**
 * UC-015 A11(UC-028 step 5、6): 担当者が再申請する組成の稟議。稟議の中身(経路属性・条件)は含まない。
 * それはサーバーが、直したファシリティから組み立てる(UC-028 BR-005)。
 *
 * @param dealId           融資案件
 * @param facilityVersion  案を受け取ったときのファシリティのバージョン(NFR-003)
 * @param requestId        差し戻された稟議
 * @param requestVersion   案を受け取ったときの稟議のバージョン(UC-028 A6)
 * @param routeRuleId      経路の案を出した規則
 * @param routeRuleVersion 規則のバージョン
 * @param title            件名
 * @param body             本文。なければ null
 * @param steps            起案者が直した、新しい回の承認経路
 */
public record FormationResubmissionCommand(
        long dealId,
        int facilityVersion,
        long requestId,
        int requestVersion,
        long routeRuleId,
        int routeRuleVersion,
        String title,
        String body,
        List<StepAssignment> steps) {

    public FormationResubmissionCommand {
        steps = List.copyOf(steps);
    }
}
