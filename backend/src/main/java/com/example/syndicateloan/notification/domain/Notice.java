package com.example.syndicateloan.notification.domain;

import java.time.LocalDateTime;

/**
 * 利用者に届いたお知らせ(UC-031)。
 *
 * @param id          お知らせ
 * @param recipientId 受け取る利用者
 * @param kind        お知らせの種類
 * @param subjectRef  関係する稟議か融資案件への参照。なければ null
 * @param message     本文
 * @param createdAt   届いた日時
 * @param readAt      読んだ日時。未読なら null
 */
public record Notice(long id, long recipientId, NoticeKind kind, String subjectRef, String message,
        LocalDateTime createdAt, LocalDateTime readAt) {

    public boolean isRead() {
        return readAt != null;
    }
}
