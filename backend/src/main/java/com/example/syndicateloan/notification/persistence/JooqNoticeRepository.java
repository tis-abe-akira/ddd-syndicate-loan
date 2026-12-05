package com.example.syndicateloan.notification.persistence;

import static com.example.syndicateloan.notification.persistence.jooq.generated.Tables.NOTICE;

import com.example.syndicateloan.notification.domain.NewNotice;
import com.example.syndicateloan.notification.domain.Notice;
import com.example.syndicateloan.notification.domain.NoticeKind;
import com.example.syndicateloan.notification.domain.NoticeRepository;
import com.example.syndicateloan.notification.persistence.jooq.generated.tables.records.NoticeRecord;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** {@link NoticeRepository} の jOOQ のアダプタ。 */
@Repository
@Transactional
public class JooqNoticeRepository implements NoticeRepository {

    private final DSLContext ctx;

    public JooqNoticeRepository(DSLContext ctx) {
        this.ctx = ctx;
    }

    @Override
    public void insert(NewNotice notice) {
        ctx.insertInto(NOTICE)
                .set(NOTICE.RECIPIENT_ID, notice.recipientId())
                .set(NOTICE.KIND, notice.kind().name())
                .set(NOTICE.SUBJECT_REF, notice.subjectRef())
                .set(NOTICE.MESSAGE, notice.message())
                .set(NOTICE.CREATED_AT, notice.createdAt())
                .execute();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Notice> findByRecipient(long recipientId, boolean unreadOnly) {
        // UC-031 BR-001: the user's own notices only.
        Condition condition = NOTICE.RECIPIENT_ID.eq(recipientId);
        if (unreadOnly) {
            condition = condition.and(NOTICE.READ_AT.isNull());
        }
        return ctx.selectFrom(NOTICE)
                .where(condition)
                // UC-031 BR-002: newest first, read ones included unless filtered.
                .orderBy(NOTICE.CREATED_AT.desc(), NOTICE.ID.desc())
                .fetch(JooqNoticeRepository::toNotice);
    }

    @Override
    @Transactional(readOnly = true)
    public int countUnread(long recipientId) {
        return ctx.fetchCount(NOTICE, NOTICE.RECIPIENT_ID.eq(recipientId).and(NOTICE.READ_AT.isNull()));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Notice> find(long noticeId) {
        return ctx.selectFrom(NOTICE).where(NOTICE.ID.eq(noticeId)).fetchOptional(JooqNoticeRepository::toNotice);
    }

    @Override
    public void markRead(long noticeId, LocalDateTime readAt) {
        ctx.update(NOTICE)
                .set(NOTICE.READ_AT, readAt)
                .where(NOTICE.ID.eq(noticeId))
                // UC-031 BR-003: once read, the read time does not change.
                .and(NOTICE.READ_AT.isNull())
                .execute();
    }

    @Override
    public int markAllRead(long recipientId, LocalDateTime upTo, LocalDateTime readAt) {
        return ctx.update(NOTICE)
                .set(NOTICE.READ_AT, readAt)
                .where(NOTICE.RECIPIENT_ID.eq(recipientId))
                .and(NOTICE.READ_AT.isNull())
                // UC-031 BR-004: only the unread ones delivered by the time the list was shown.
                .and(NOTICE.CREATED_AT.le(upTo))
                .execute();
    }

    private static Notice toNotice(NoticeRecord r) {
        return new Notice(r.getId(), r.getRecipientId(), NoticeKind.valueOf(r.getKind()), r.getSubjectRef(),
                r.getMessage(), r.getCreatedAt(), r.getReadAt());
    }
}
