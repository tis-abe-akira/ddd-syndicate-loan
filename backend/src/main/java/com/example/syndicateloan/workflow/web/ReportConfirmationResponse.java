package com.example.syndicateloan.workflow.web;

import com.example.syndicateloan.workflow.ReportConfirmation;

/** UC-027 step 5、A5: 確認した稟議と、別の操作で先に確認されていたか。 */
public record ReportConfirmationResponse(ReportViewResponse report, boolean alreadyConfirmed) {

    static ReportConfirmationResponse of(ReportConfirmation confirmation) {
        return new ReportConfirmationResponse(ReportViewResponse.of(confirmation.report()),
                confirmation.alreadyConfirmed());
    }
}
