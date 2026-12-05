package com.example.syndicateloan.notification.web;

import com.example.syndicateloan.notification.application.NoticeBoxService.NoticeList;
import java.time.LocalDateTime;
import java.util.List;

/**
 * UC-031 step 2: 利用者宛てのお知らせの一覧。
 *
 * @param notices     お知らせ(届いた日時の新しい順)
 * @param unreadCount 未読の件数
 * @param listedAt    一覧を示した日時。まとめて既読にするときに送り返す(A2)
 */
public record NoticeListResponse(List<NoticeResponse> notices, int unreadCount, LocalDateTime listedAt) {

    static NoticeListResponse of(NoticeList list) {
        return new NoticeListResponse(list.notices().stream().map(NoticeResponse::of).toList(), list.unreadCount(),
                list.listedAt());
    }
}
