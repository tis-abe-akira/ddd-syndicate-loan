package com.example.syndicateloan.workflow.domain;

import com.example.syndicateloan.workflow.ApprovalStatus;
import java.util.List;
import java.util.Optional;

/** 稟議の照会のポート(UC-030)。読むだけで、何も変えない。 */
public interface ApprovalQueryRepository {

    /** 利用組織の稟議のうち、利用者が関わったもの。申請の日時の新しい順。status と subjectType は null なら絞らない。 */
    List<RequestRow> findInvolved(long organizationId, long userId, ApprovalStatus status, String subjectType);

    /** 稟議の判断の日時と、再起案のつながり(元の否決と、再起案した稟議)。 */
    Optional<Details> findDetails(long requestId);

    /** 稟議の全部の申請の回の段。回の順、段の順。 */
    List<RoundStep> findAllSteps(long requestId);

    /**
     * 一覧の一行。
     *
     * @param id          稟議
     * @param title       件名
     * @param subjectType 稟議の種類
     * @param status      状態
     * @param drafterId   起案者
     * @param submittedAt 申請の日時
     * @param decidedAt   判断の日時
     */
    record RequestRow(long id, String title, String subjectType, ApprovalStatus status, long drafterId,
            java.time.LocalDateTime submittedAt, java.time.LocalDateTime decidedAt) {
    }

    /**
     * 稟議の判断の日時と、再起案のつながり。
     *
     * @param decidedAt       判断の日時(承認済か否決)。なければ null
     * @param redraftedFromId 再起案の元。なければ null
     * @param redraftedToId   この稟議を再起案した稟議。なければ null
     */
    record Details(java.time.LocalDateTime decidedAt, Long redraftedFromId, Long redraftedToId) {
    }

    /**
     * どれかの申請の回の段。
     *
     * @param round       申請の回
     * @param step        段とその判断
     * @param confirmedAt 報告先が報告を確認した日時(UC-027)。報告先の段でないか、確認していなければ null
     */
    record RoundStep(int round, StepState step, java.time.LocalDateTime confirmedAt) {
    }
}
