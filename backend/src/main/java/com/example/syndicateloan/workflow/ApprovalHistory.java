package com.example.syndicateloan.workflow;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * UC-030 step 4、5: 稟議の中身と、申請の回ごとの判断の経緯、再起案のつながり。
 *
 * @param id               稟議
 * @param title            件名
 * @param body             本文。なければ null
 * @param subjectType      稟議の種類
 * @param subjectRef       稟議の対象
 * @param drafterId        起案者
 * @param drafterName      起案者の氏名
 * @param attributes       経路属性
 * @param conditions       稟議の条件
 * @param status           状態
 * @param round            今の申請の回
 * @param submittedAt      申請の日時
 * @param decidedAt        判断の日時。なければ null
 * @param rounds           申請の回ごとの承認経路(回の順)
 * @param redraftedFromId  再起案の元の否決された稟議。ないか、利用者が照会できなければ null
 * @param redraftedToId    この否決の稟議を再起案した稟議。ないか、利用者が照会できなければ null
 */
public record ApprovalHistory(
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
        int round,
        LocalDateTime submittedAt,
        LocalDateTime decidedAt,
        List<Round> rounds,
        Long redraftedFromId,
        Long redraftedToId) {

    public ApprovalHistory {
        attributes = Map.copyOf(attributes);
        conditions = Map.copyOf(conditions);
        rounds = List.copyOf(rounds);
    }

    /**
     * 一つの申請の回の承認経路。
     *
     * @param round 申請の回
     * @param steps その回の段(合議先、メイントラックの順、報告先)
     */
    public record Round(int round, List<Step> steps) {

        public Round {
            steps = List.copyOf(steps);
        }
    }

    /**
     * 段と、その判断。
     *
     * @param kind         段の種類
     * @param order        メイントラックの中の順番。メイントラック以外は null
     * @param positionName この段に求めた職位。なければ null
     * @param actorId      判断する(報告では受け取る)利用者
     * @param actorName    その氏名
     * @param decision     判断(PENDING、APPROVED、SENT_BACK、REJECTED、NOTIFIED、SKIPPED)。差し戻しか否決で終わった
     *                     回の報告先の段は NOT_REPORTED(報告されなかった)
     * @param comment      コメント。なければ null
     * @param decidedAt    判断した日時。なければ null
     * @param confirmedAt  報告先が報告を確認した日時(UC-027)。報告先の段でないか、まだ確認していなければ null
     */
    public record Step(
            StepKind kind,
            Integer order,
            String positionName,
            long actorId,
            String actorName,
            String decision,
            String comment,
            LocalDateTime decidedAt,
            LocalDateTime confirmedAt) {
    }
}
