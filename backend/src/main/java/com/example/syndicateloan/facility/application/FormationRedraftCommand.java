package com.example.syndicateloan.facility.application;

import com.example.syndicateloan.workflow.ApprovalDraft.StepAssignment;
import java.util.List;

/**
 * UC-015 A4(UC-029 step 6、7): 担当者が申請する、否決された組成の稟議の再起案。稟議の中身は含まない。
 * それはサーバーが、直したファシリティから組み立てる(UC-015 BR-005)。
 *
 * @param dealId            融資案件
 * @param facilityVersion   案を受け取ったときのファシリティのバージョン(NFR-003)
 * @param rejectedRequestId 否決された組成の稟議
 * @param routeRuleId       経路の案を出した規則
 * @param routeRuleVersion  規則のバージョン
 * @param title             件名
 * @param body              本文。なければ null
 * @param steps             起案者が直した承認経路
 */
public record FormationRedraftCommand(
        long dealId,
        int facilityVersion,
        long rejectedRequestId,
        long routeRuleId,
        int routeRuleVersion,
        String title,
        String body,
        List<StepAssignment> steps) {

    public FormationRedraftCommand {
        steps = List.copyOf(steps);
    }
}
