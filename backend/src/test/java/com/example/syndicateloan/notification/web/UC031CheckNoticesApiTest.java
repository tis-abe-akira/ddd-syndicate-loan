package com.example.syndicateloan.notification.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.syndicateloan.usecase.UseCase;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * UC-031 お知らせを確認する: API の層のテスト(結合層)。利用者は R__uc031_check_notices.sql、
 * お知らせは各テストの前に入れる(テストのトランザクションごと消える)。今は 2026-12-01 09:00(日本時間)。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@Import(UC031CheckNoticesApiTest.Config.class)
class UC031CheckNoticesApiTest {

    @TestConfiguration(proxyBeanMethods = false)
    static class Config {

        @Bean
        @ServiceConnection
        PostgreSQLContainer postgres() {
            return new PostgreSQLContainer("postgres:17-alpine");
        }

        @Bean
        @Primary
        Clock fixedClock() {
            ZoneId tokyo = ZoneId.of("Asia/Tokyo");
            return Clock.fixed(ZonedDateTime.of(2026, 12, 1, 9, 0, 0, 0, tokyo).toInstant(), tokyo);
        }
    }

    static final long USER = 2101;
    static final long COLLEAGUE = 2102; // 同じ利用組織の別の利用者
    static final long ORG_ADMIN = 2103;

    @Autowired
    MockMvcTester mvc;

    @Autowired
    JdbcTemplate jdbc;

    long older; // 既読(11-28 に届き、11-29 に読んだ)
    long middle; // 未読(11-30)、稟議に関係する
    long newer; // 未読(12-01 08:00)、関係するものなし
    long colleagues; // 同僚宛て(未読)

    @BeforeEach
    void notices() {
        older = insert(USER, "REPORTED", "approval-request:1", "最終決裁で承認されました。", "2026-11-28 10:00:00",
                "2026-11-29 10:00:00");
        middle = insert(USER, "APPROVAL_REQUESTED", "approval-request:2", "承認の依頼が届きました。",
                "2026-11-30 10:00:00", null);
        newer = insert(USER, "OTHER", null, "お知らせです。", "2026-12-01 08:00:00", null);
        colleagues = insert(COLLEAGUE, "SENT_BACK", "approval-request:3", "差し戻されました。", "2026-11-30 11:00:00",
                null);
    }

    // ---------------------------------------------------------------- 一覧(step 1、2)

    @Test
    @UseCase(id = "UC-031", scenario = "Main Success Scenario", businessRules = {"BR-001", "BR-002", "BR-005"})
    void lists_the_users_notices_newest_first_with_read_ones_and_the_unread_count() {
        MvcTestResult result = list(USER, "");

        var json = assertThat(result).bodyJson();
        json.extractingPath("$.notices[*].id").asArray().containsExactly((int) newer, (int) middle, (int) older);
        json.extractingPath("$.unreadCount").asNumber().isEqualTo(2);
        json.extractingPath("$.listedAt").asString().isEqualTo("2026-12-01T09:00:00");
        json.extractingPath("$.notices[1].kind").asString().isEqualTo("APPROVAL_REQUESTED");
        json.extractingPath("$.notices[1].message").asString().isEqualTo("承認の依頼が届きました。");
        json.extractingPath("$.notices[1].subjectRef").asString().isEqualTo("approval-request:2");
        json.extractingPath("$.notices[1].createdAt").asString().isEqualTo("2026-11-30T10:00:00");
        json.extractingPath("$.notices[1].readAt").isNull();
        json.extractingPath("$.notices[2].readAt").asString().isEqualTo("2026-11-29T10:00:00");
        json.extractingPath("$.notices[0].subjectRef").isNull();
    }

    @Test
    @UseCase(id = "UC-031", scenario = "Main Success Scenario", businessRules = {"BR-002", "BR-003"})
    void filters_unread_ones_and_does_not_mark_them_read_by_listing() {
        assertThat(list(USER, "?unreadOnly=true")).bodyJson().extractingPath("$.notices[*].id").asArray()
                .containsExactly((int) newer, (int) middle);
        // BR-003: 一覧を示しただけでは既読にならない
        assertThat(readAt(middle)).isNull();
        assertThat(readAt(newer)).isNull();
    }

    @Test
    @UseCase(id = "UC-031", scenario = "A1: お知らせがない")
    void shows_an_empty_list_when_there_is_no_notice() {
        var json = assertThat(list(ORG_ADMIN, "")).bodyJson();
        json.extractingPath("$.notices").asArray().isEmpty();
        json.extractingPath("$.unreadCount").asNumber().isEqualTo(0);
        // 絞り込みに合うものがない
        jdbc.update("update notification.notice set read_at = timestamp '2026-11-30 12:00:00' where recipient_id = ?",
                USER);
        assertThat(list(USER, "?unreadOnly=true")).bodyJson().extractingPath("$.notices").asArray().isEmpty();
    }

    // ---------------------------------------------------------------- 開く(step 3〜5)

    @Test
    @UseCase(id = "UC-031", scenario = "Main Success Scenario", businessRules = {"BR-003", "BR-005"})
    void opens_a_notice_and_marks_it_read() {
        MvcTestResult result = open(middle, USER);

        var json = assertThat(result).bodyJson();
        json.extractingPath("$.kind").asString().isEqualTo("APPROVAL_REQUESTED");
        json.extractingPath("$.message").asString().isEqualTo("承認の依頼が届きました。");
        json.extractingPath("$.createdAt").asString().isEqualTo("2026-11-30T10:00:00");
        json.extractingPath("$.subjectRef").asString().isEqualTo("approval-request:2");
        json.extractingPath("$.readAt").asString().isEqualTo("2026-12-01T09:00:00");
        assertThat(readAt(middle)).isEqualTo(Timestamp.valueOf("2026-12-01 09:00:00"));
        // ほかのお知らせは変わらない
        assertThat(readAt(newer)).isNull();
        assertThat(list(USER, "")).bodyJson().extractingPath("$.unreadCount").asNumber().isEqualTo(1);
    }

    @Test
    @UseCase(id = "UC-031", scenario = "A4: すでに既読のお知らせを開いた", businessRules = {"BR-003"})
    void keeps_the_read_time_of_a_notice_already_read() {
        assertThat(open(older, USER)).bodyJson().extractingPath("$.readAt").asString()
                .isEqualTo("2026-11-29T10:00:00");
        assertThat(readAt(older)).isEqualTo(Timestamp.valueOf("2026-11-29 10:00:00"));
    }

    @Test
    @UseCase(id = "UC-031", scenario = "A3: お知らせが見つからない", businessRules = {"BR-001"},
            requirements = {"NFR-007"})
    void hides_a_notice_addressed_to_someone_else() {
        assertProblem(open(colleagues, USER), 404, "/problems/not-found");
        assertProblem(open(999_999, USER), 404, "/problems/not-found");
        // 他の利用者宛てのお知らせの既読と未読は変わらない
        assertThat(readAt(colleagues)).isNull();
        assertThat(list(USER, "")).bodyJson().extractingPath("$.notices[*].id").asArray()
                .doesNotContain((int) colleagues);
    }

    @Test
    @UseCase(id = "UC-031", scenario = "A5: 関係する稟議か融資案件へ移る", businessRules = {"BR-003", "BR-005"})
    void gives_the_related_subject_to_move_to_and_marks_the_notice_read() {
        // 移る操作は画面のもの。システムは移り先を示し、開いた時点で既読にする
        assertThat(open(middle, USER)).bodyJson().extractingPath("$.subjectRef").asString()
                .isEqualTo("approval-request:2");
        assertThat(readAt(middle)).isEqualTo(Timestamp.valueOf("2026-12-01 09:00:00"));
    }

    // ---------------------------------------------------------------- A2: まとめて既読にする

    @Test
    @UseCase(id = "UC-031", scenario = "A2: 未読をまとめて既読にする", businessRules = {"BR-004"})
    void marks_every_unread_notice_delivered_up_to_the_list_read_at_the_same_time() {
        // 一覧を 08:30 に示した後、08:00 の未読は既読にし、08:45 に届いた未読は残す
        long later = insert(USER, "OTHER", null, "後から届いた", "2026-12-01 08:45:00", null);

        MvcTestResult result = markAllRead(USER, "2026-12-01T08:30:00");

        assertThat(result).hasStatusOk();
        assertThat(readAt(middle)).isEqualTo(Timestamp.valueOf("2026-12-01 09:00:00"));
        assertThat(readAt(newer)).isEqualTo(Timestamp.valueOf("2026-12-01 09:00:00"));
        assertThat(readAt(later)).isNull();
        // 既読だったものの読んだ日時と、同僚宛ては変わらない
        assertThat(readAt(older)).isEqualTo(Timestamp.valueOf("2026-11-29 10:00:00"));
        assertThat(readAt(colleagues)).isNull();
        // 一覧に戻る
        assertThat(result).bodyJson().extractingPath("$.unreadCount").asNumber().isEqualTo(1);
    }

    @Test
    @UseCase(id = "UC-031", scenario = "A2: 未読をまとめて既読にする", businessRules = {"BR-004"})
    void marks_a_notice_delivered_exactly_at_the_list_time_but_not_one_a_second_later() {
        long atTheList = insert(USER, "OTHER", null, "一覧と同時に届いた", "2026-12-01 08:45:00", null);
        long aSecondLater = insert(USER, "OTHER", null, "1秒後に届いた", "2026-12-01 08:45:01", null);

        assertThat(markAllRead(USER, "2026-12-01T08:45:00")).hasStatusOk();

        assertThat(readAt(atTheList)).isEqualTo(Timestamp.valueOf("2026-12-01 09:00:00"));
        assertThat(readAt(aSecondLater)).isNull();
    }

    @Test
    @UseCase(id = "UC-031", scenario = "A2: 未読をまとめて既読にする", businessRules = {"BR-004"})
    void needs_the_time_the_list_was_shown() {
        assertThat(mvc.post().uri("/api/notices/read-all").header("X-Acting-User", String.valueOf(USER))
                .contentType(MediaType.APPLICATION_JSON).content("{}").exchange()).hasStatus(400);
        assertThat(readAt(middle)).isNull();
    }

    @Test
    @UseCase(id = "UC-031", scenario = "Main Success Scenario", businessRules = {"BR-006"})
    void keeps_notices_after_they_are_read() {
        open(middle, USER);
        markAllRead(USER, "2026-12-01T09:00:00");

        assertThat(jdbc.queryForObject("select count(*) from notification.notice where recipient_id = ?",
                Integer.class, USER)).isEqualTo(3);
        assertThat(list(USER, "")).bodyJson().extractingPath("$.notices").asArray().hasSize(3);
    }

    // ---------------------------------------------------------------- helpers

    long insert(long recipient, String kind, String subjectRef, String message, String createdAt, String readAt) {
        return jdbc.queryForObject("""
                insert into notification.notice (recipient_id, kind, subject_ref, message, created_at, read_at)
                values (?, ?, ?, ?, cast(? as timestamp), cast(? as timestamp)) returning id""",
                Long.class, recipient, kind, subjectRef, message, createdAt, readAt);
    }

    Timestamp readAt(long noticeId) {
        return jdbc.queryForObject("select read_at from notification.notice where id = ?", Timestamp.class,
                noticeId);
    }

    MvcTestResult list(long userId, String query) {
        return mvc.get().uri("/api/notices" + query).header("X-Acting-User", String.valueOf(userId)).exchange();
    }

    MvcTestResult open(long noticeId, long userId) {
        return mvc.post().uri("/api/notices/{id}/open", noticeId).header("X-Acting-User", String.valueOf(userId))
                .exchange();
    }

    MvcTestResult markAllRead(long userId, String listedAt) {
        return mvc.post().uri("/api/notices/read-all").header("X-Acting-User", String.valueOf(userId))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"listedAt\": \"%s\"}".formatted(listedAt)).exchange();
    }

    void assertProblem(MvcTestResult result, int status, String type) {
        assertThat(result).hasStatus(status);
        assertThat(result).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(result).bodyJson().extractingPath("$.type").asString().isEqualTo(type);
    }
}
