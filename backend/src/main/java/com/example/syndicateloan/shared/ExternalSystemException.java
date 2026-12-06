package com.example.syndicateloan.shared;

/**
 * 外部サービスが応えないか、時間内に応えない。API では 503 Service Unavailable の Problem Details になる。
 * 外部サービスの返した文言は、利用者に見せない。
 */
public class ExternalSystemException extends RuntimeException {

    public ExternalSystemException(String message, Throwable cause) {
        super(message, cause);
    }
}
