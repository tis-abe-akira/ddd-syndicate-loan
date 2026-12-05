package com.example.syndicateloan.workflow;

/**
 * UC-027 step 5、A5: 報告を確認した結果。
 *
 * @param report           確認した日時とともに示す稟議
 * @param alreadyConfirmed 別の操作で先に確認されていて、先の日時を残したか(A5)
 */
public record ReportConfirmation(ReportView report, boolean alreadyConfirmed) {
}
