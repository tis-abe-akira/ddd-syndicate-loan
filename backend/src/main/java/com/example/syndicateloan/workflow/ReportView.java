package com.example.syndicateloan.workflow;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * UC-027 step 2、5: 報告先が開いた稟議。承認された申請の回(承認済でなければ今の回)の承認経路と、
 * 報告先の確認の状況。
 *
 * @param id          稟議
 * @param title       件名
 * @param body        本文。なければ null
 * @param subjectType 稟議の種類
 * @param subjectRef  稟議の対象
 * @param drafterId   起案者
 * @param drafterName 起案者の氏名
 * @param attributes  経路属性
 * @param conditions  稟議の条件
 * @param status      状態
 * @param decidedAt   判断の日時。なければ null
 * @param round       示す申請の回
 * @param steps       その回の承認経路の各段と判断
 * @param confirmable 報告を確認できるか。確認する報告がないか(A2)、すでに確認していれば(A3)false
 * @param confirmedAt 利用者が報告を確認した日時。まだ確認していないか、確認する報告がなければ null
 */
public record ReportView(
        long id,
        String title,
        String body,
        String subjectType,
        String subjectRef,
        long drafterId,
        String drafterName,
        Map<String, BigDecimal> attributes,
        Map<String, String> conditions,
        ApprovalStatus status,
        LocalDateTime decidedAt,
        int round,
        List<ApprovalHistory.Step> steps,
        boolean confirmable,
        LocalDateTime confirmedAt) {

    public ReportView {
        attributes = Map.copyOf(attributes);
        conditions = Map.copyOf(conditions);
        steps = List.copyOf(steps);
    }
}
