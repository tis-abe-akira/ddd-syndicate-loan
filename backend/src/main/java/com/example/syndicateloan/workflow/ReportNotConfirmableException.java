package com.example.syndicateloan.workflow;

/** UC-027 A2: 確認する報告がない。何も記録していない。 */
public class ReportNotConfirmableException extends RuntimeException {

    public ReportNotConfirmableException(long requestId) {
        super("稟議 " + requestId + " に、確認する報告がありません。");
    }
}
