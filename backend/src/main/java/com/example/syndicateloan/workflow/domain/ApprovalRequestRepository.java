package com.example.syndicateloan.workflow.domain;

import com.example.syndicateloan.workflow.AssignedApproval;
import java.util.List;
import java.util.Optional;

/** 稟議のポート。 */
public interface ApprovalRequestRepository {

    /**
     * 同じ利用組織・稟議の種類・稟議の対象の、最後の稟議。判断の途中か差し戻された稟議があればそれ
     * (一つまで、UC-024 BR-009)、なければ最後に承認か否決された稟議。id の大きさでは決めない。
     */
    Optional<LatestRequest> findLatest(long organizationId, String subjectType, String subjectRef);

    /**
     * 稟議と、その経路属性・条件・承認経路を登録し、id を返す。
     *
     * @throws com.example.syndicateloan.workflow.ApprovalConcurrentChangeException
     *         同じ対象の稟議が、別の操作で先に申請されたとき(UC-024 A6)
     */
    long insert(NewApprovalRequest request);

    /**
     * 差し戻された稟議を、新しい回として申請し直す(UC-028 step 8)。前の回の段と判断は残す(UC-028 BR-006)。
     *
     * @throws com.example.syndicateloan.workflow.ApprovalConcurrentChangeException 読んだ後に変わっていたとき
     */
    void resubmit(long requestId, int expectedVersion, ResubmittedRound round);

    /** 稟議と、今の回の段。lock なら、呼び出し側のトランザクションが終わるまで行をロックする。 */
    Optional<ApprovalRequestState> find(long requestId, boolean lock);

    /**
     * 判断の結果を記録し、稟議のバージョンを上げる。
     *
     * @throws com.example.syndicateloan.workflow.ApprovalConcurrentChangeException 読んだ後に変わっていたとき
     */
    void apply(long requestId, int expectedVersion, DecisionResult result);

    /** 利用者がその稟議に関わっているか: 起案者か、どれかの申請の回の段にいる(UC-030 BR-001)。 */
    boolean involves(long requestId, long userId);

    /**
     * 報告先の報告を確認し、確認した日時を記録する(UC-027 step 4)。確認できるのは、承認済の稟議の今の
     * 申請の回の、報告済でまだ確認していない、その利用者の報告先の段だけ。
     *
     * @return 確認を記録したら true。確認できる段がなければ(すでに確認していた場合も)false
     */
    boolean confirmReport(long requestId, long userId, java.time.LocalDateTime confirmedAt);

    /** 利用者が今判断する番の稟議。 */
    List<AssignedApproval> findAssigned(long userId);
}
