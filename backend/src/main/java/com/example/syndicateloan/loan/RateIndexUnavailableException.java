package com.example.syndicateloan.loan;

import com.example.syndicateloan.shared.ExternalSystemException;

/** UC-016 A1: 金利指標サービスが基準金利を返さないか、応答が時間内に来ない。依頼は続けられる(BR-009)。 */
public class RateIndexUnavailableException extends ExternalSystemException {

    public RateIndexUnavailableException(Throwable cause) {
        super("基準金利を今は得られません。", cause);
    }
}
