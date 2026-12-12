package com.example.syndicateloan.loan.domain;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * UC-019 step 3: 担当者が選んだ行と、入力した入金日と入金額。検証はまだしていない。空の項目は null。
 *
 * @param scheduleItemId 選んだ返済予定表の行
 * @param receivedOn     入金日
 * @param amount         入金額
 */
public record RepaymentInput(Long scheduleItemId, LocalDate receivedOn, BigDecimal amount) {
}
