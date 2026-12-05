package com.example.syndicateloan.workflow;

/** UC-025・UC-026 A1、UC-030 A2: 稟議が存在しないか、利用者の利用組織の稟議でないか、利用者が関わっていない(NFR-007、UC-030 BR-001)。 */
public class ApprovalNotFoundException extends RuntimeException {

    public ApprovalNotFoundException(long requestId) {
        super("稟議が見つかりません: " + requestId);
    }
}
