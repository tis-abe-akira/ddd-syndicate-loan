package com.example.syndicateloan.workflow;

import com.example.syndicateloan.workflow.ApprovalDraft.StepAssignment;
import java.util.List;
import java.util.Objects;

/**
 * UC-029 step 6、7: 起案者が申請する再起案の稟議。
 *
 * @param subject           業務のユースケースが決めた、条件を変えた後の稟議の中身
 * @param rejectedRequestId 再起案の元の否決された稟議(step 2 で示したもの、A6)
 * @param routeRuleId       経路の案を出した規則(step 5 で示したもの)
 * @param routeRuleVersion  規則のバージョン(step 5 で示したもの、A6)
 * @param title             件名
 * @param body              本文。なければ null
 * @param steps             起案者が直した承認経路
 */
public record Redraft(
        ApprovalSubject subject,
        long rejectedRequestId,
        long routeRuleId,
        int routeRuleVersion,
        String title,
        String body,
        List<StepAssignment> steps) {

    public Redraft {
        Objects.requireNonNull(subject, "subject");
        steps = List.copyOf(steps);
    }
}
