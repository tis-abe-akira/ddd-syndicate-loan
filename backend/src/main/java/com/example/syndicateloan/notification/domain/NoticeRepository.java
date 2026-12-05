package com.example.syndicateloan.notification.domain;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/** お知らせのポート。 */
public interface NoticeRepository {

    void insert(NewNotice notice);

    /** 利用者宛てのお知らせ。届いた日時の新しい順。unreadOnly なら未読だけ。 */
    List<Notice> findByRecipient(long recipientId, boolean unreadOnly);

    /** 利用者宛ての未読のお知らせの数。 */
    int countUnread(long recipientId);

    Optional<Notice> find(long noticeId);

    /** 未読なら既読にし、読んだ日時を記録する。既読なら何もしない。 */
    void markRead(long noticeId, LocalDateTime readAt);

    /** 利用者宛てで、upTo までに届いた未読のお知らせをすべて既読にし、同じ読んだ日時を記録する。 */
    int markAllRead(long recipientId, LocalDateTime upTo, LocalDateTime readAt);
}
