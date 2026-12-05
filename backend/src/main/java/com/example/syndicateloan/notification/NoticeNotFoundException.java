package com.example.syndicateloan.notification;

/** UC-031 A3: お知らせが存在しないか、利用者宛てでない。他の利用者宛てのお知らせは、存在するかどうかも分からない。 */
public class NoticeNotFoundException extends RuntimeException {

    public NoticeNotFoundException(long noticeId) {
        super("お知らせが見つかりません: " + noticeId);
    }
}
