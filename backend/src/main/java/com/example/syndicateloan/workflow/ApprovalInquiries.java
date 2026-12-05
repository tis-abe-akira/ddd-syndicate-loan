package com.example.syndicateloan.workflow;

import com.example.syndicateloan.organization.ActingUser;
import java.util.List;

/** UC-030 稟議を照会する。利用者が関わった自社の稟議だけを示し、何も変えない(BR-006)。 */
public interface ApprovalInquiries {

    /**
     * UC-030 step 1、2: 利用者が関わった自社の稟議の一覧。申請の日時の新しい順。
     *
     * @param status      状態で絞り込む。絞り込まなければ null
     * @param subjectType 稟議の種類で絞り込む。絞り込まなければ null
     */
    List<ApprovalSummary> list(ApprovalStatus status, String subjectType, ActingUser user);

    /**
     * UC-030 step 3〜5: 稟議の中身と、申請の回ごとの判断の経緯、再起案のつながり。
     *
     * @throws ApprovalNotFoundException A2(存在しない、他社の稟議、関わっていない稟議)
     */
    ApprovalHistory history(long requestId, ActingUser user);
}
