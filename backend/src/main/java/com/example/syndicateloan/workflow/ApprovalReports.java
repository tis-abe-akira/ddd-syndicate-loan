package com.example.syndicateloan.workflow;

import com.example.syndicateloan.organization.ActingUser;

/** UC-027 稟議の報告を確認する。報告先が、承認済の稟議の報告を読み、確認した日時を記録する。 */
public interface ApprovalReports {

    /**
     * UC-027 step 1、2: 報告のお知らせから稟議を開く。A2(確認する報告がない)と A3(すでに確認した)も
     * ここで示す。
     *
     * @throws ApprovalNotFoundException A1(存在しない、他社の稟議、関わっていない稟議)
     */
    ReportView open(long requestId, ActingUser user);

    /**
     * UC-027 step 3〜5: 報告を確認したことを確定し、確認した日時を記録する。A5(別の操作ですでに確認された)では
     * 先の日時を変えない。
     *
     * @throws ApprovalNotFoundException     A1
     * @throws ReportNotConfirmableException A2(確認する報告がない)
     */
    ReportConfirmation confirm(long requestId, ActingUser user);
}
