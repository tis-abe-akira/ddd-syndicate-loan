package com.example.syndicateloan.notification.application;

import com.example.syndicateloan.notification.NoticeNotFoundException;
import com.example.syndicateloan.notification.domain.Notice;
import com.example.syndicateloan.notification.domain.NoticeRepository;
import com.example.syndicateloan.organization.ActingUser;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * UC-031 お知らせを確認する: step 1〜5 と A1〜A5。
 *
 * <p>UC-031 BR-006: お知らせは消さない。既読にしても残る(消す操作を持たない)。
 */
@Service
@Transactional(readOnly = true)
public class NoticeBoxService {

    private final NoticeRepository notices;
    private final Clock clock;

    public NoticeBoxService(NoticeRepository notices, Clock clock) {
        this.notices = notices;
        this.clock = clock;
    }

    /**
     * UC-031 step 2 で示す一覧。
     *
     * @param notices     利用者宛てのお知らせ(届いた日時の新しい順)
     * @param unreadCount 未読の件数
     * @param listedAt    一覧を示した日時。まとめて既読にするとき(A2)に送り返す
     */
    public record NoticeList(List<Notice> notices, int unreadCount, LocalDateTime listedAt) {
    }

    /** UC-031 step 1、2(A1 は一覧が空になる)。一覧は既読にしない(BR-003)。 */
    public NoticeList list(boolean unreadOnly, ActingUser user) {
        // UC-031 BR-002: newest first, the unread ones countable and filterable.
        return new NoticeList(notices.findByRecipient(user.userId(), unreadOnly), notices.countUnread(user.userId()),
                LocalDateTime.now(clock));
    }

    /** UC-031 step 3〜5、A3、A4(A5 も、開いたときに既読になる)。 */
    @Transactional
    public Notice open(long noticeId, ActingUser user) {
        Notice notice = notices.find(noticeId)
                // UC-031 BR-001: someone else's notice does not even exist for the user (A3).
                .filter(found -> found.recipientId() == user.userId())
                .orElseThrow(() -> new NoticeNotFoundException(noticeId));
        if (!notice.isRead()) {
            // UC-031 BR-003: read when opened, with the time; A4 keeps an earlier read time.
            notices.markRead(noticeId, LocalDateTime.now(clock));
        }
        return notices.find(noticeId).orElseThrow();
    }

    /** UC-031 A2: 未読をまとめて既読にし、一覧に戻る。 */
    @Transactional
    public NoticeList markAllRead(LocalDateTime listedAt, ActingUser user) {
        // UC-031 BR-004: unread ones delivered up to the list, all with the same read time.
        notices.markAllRead(user.userId(), listedAt, LocalDateTime.now(clock));
        return list(false, user);
    }
}
