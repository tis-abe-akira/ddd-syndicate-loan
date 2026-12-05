package com.example.syndicateloan.notification.web;

import com.example.syndicateloan.notification.application.NoticeBoxService;
import com.example.syndicateloan.organization.ActingUserProvider;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** UC-031 お知らせを確認する。 */
@RestController
@RequestMapping("/api/notices")
public class NoticeController {

    private final NoticeBoxService service;
    private final ActingUserProvider actingUser;

    public NoticeController(NoticeBoxService service, ActingUserProvider actingUser) {
        this.service = service;
        this.actingUser = actingUser;
    }

    /** UC-031 step 1、2: 利用者宛てのお知らせの一覧と未読の件数。unreadOnly で未読だけに絞り込む。 */
    @GetMapping
    public NoticeListResponse list(@RequestParam(defaultValue = "false") boolean unreadOnly) {
        return NoticeListResponse.of(service.list(unreadOnly, actingUser.current()));
    }

    /** UC-031 step 3〜5: お知らせを開いて既読にする。 */
    @PostMapping("/{noticeId}/open")
    public NoticeResponse open(@PathVariable long noticeId) {
        return NoticeResponse.of(service.open(noticeId, actingUser.current()));
    }

    /** UC-031 A2: 一覧を示した時点までに届いた未読を、まとめて既読にする。 */
    @PostMapping("/read-all")
    public NoticeListResponse markAllRead(@Valid @RequestBody MarkAllReadRequest request) {
        return NoticeListResponse.of(service.markAllRead(request.listedAt(), actingUser.current()));
    }
}
