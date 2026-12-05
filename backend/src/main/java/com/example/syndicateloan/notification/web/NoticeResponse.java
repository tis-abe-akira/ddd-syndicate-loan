package com.example.syndicateloan.notification.web;

import com.example.syndicateloan.notification.domain.Notice;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

/**
 * UC-031: お知らせ。
 *
 * @param id         お知らせ
 * @param kind       CONSULTATION_REQUESTED、APPROVAL_REQUESTED、SENT_BACK、REJECTED、REPORTED、INVITED、OTHER
 * @param message    本文
 * @param subjectRef 関係する稟議(approval-request:{id})か融資案件などへの参照。なければ null(BR-005)
 * @param createdAt  届いた日時
 * @param readAt     読んだ日時。未読なら null
 */
public record NoticeResponse(
        long id,
        String kind,
        String message,
        @Schema(types = {"string", "null"}) String subjectRef,
        LocalDateTime createdAt,
        @Schema(types = {"string", "null"}) LocalDateTime readAt) {

    // UC-031 BR-005: the kind, and the related request or deal to move to (when there is one).
    static NoticeResponse of(Notice notice) {
        return new NoticeResponse(notice.id(), notice.kind().name(), notice.message(), notice.subjectRef(),
                notice.createdAt(), notice.readAt());
    }
}
