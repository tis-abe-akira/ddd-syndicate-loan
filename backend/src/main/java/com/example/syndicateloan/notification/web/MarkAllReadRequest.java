package com.example.syndicateloan.notification.web;

import jakarta.validation.constraints.NotNull;
import java.time.LocalDateTime;

/**
 * UC-031 A2: 未読をまとめて既読にする。
 *
 * @param listedAt 一覧を示した日時(一覧の応答の listedAt)。これより後に届いたお知らせは既読にしない
 */
public record MarkAllReadRequest(@NotNull LocalDateTime listedAt) {
}
