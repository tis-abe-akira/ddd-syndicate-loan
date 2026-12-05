package com.example.syndicateloan.workflow;

import java.time.LocalDateTime;

/**
 * UC-030 step 2: 一覧の一行。
 *
 * @param id          稟議
 * @param title       件名
 * @param subjectType 稟議の種類
 * @param status      状態
 * @param drafterId   起案者
 * @param drafterName 起案者の氏名
 * @param submittedAt 申請の日時(再申請した稟議は再申請の日時)
 * @param decidedAt   判断の日時(承認済か否決)。なければ null
 */
public record ApprovalSummary(
        long id,
        String title,
        String subjectType,
        ApprovalStatus status,
        long drafterId,
        String drafterName,
        LocalDateTime submittedAt,
        LocalDateTime decidedAt) {
}
