package com.example.syndicateloan.loan.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * UC-016 step 3、6(と A6 step 2): 担当者が入力した依頼の内容。検証はまだしていない。空の項目は null。
 *
 * @param amount             引き出す額
 * @param purpose            使途
 * @param drawdownDate       実行日
 * @param termMonths         返済期間(月)
 * @param repaymentMethod    返済方法(EQUAL_INSTALLMENT か BULLET_PAYMENT)
 * @param annualInterestRate 年利(%)
 * @param contributions      A6 で担当者が指定した、参加金融機関ごとの拠出の依頼額。按分に任せるなら null
 */
public record DrawdownInput(
        BigDecimal amount,
        String purpose,
        LocalDate drawdownDate,
        Integer termMonths,
        String repaymentMethod,
        BigDecimal annualInterestRate,
        Map<Long, BigDecimal> contributions) {

    public DrawdownInput {
        // An empty amount is kept as null so that validation can report it (UC-016 A6).
        contributions = contributions == null ? null : Collections.unmodifiableMap(new LinkedHashMap<>(contributions));
    }
}
