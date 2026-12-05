package com.example.syndicateloan.shared;

import java.time.LocalDate;

/** 日本の銀行営業日のカレンダー。業務のモジュールが、日付が銀行営業日かを確かめるのに使う。 */
public interface BankCalendar {

    /** 土日・12月31日〜1月3日・登録した祝日でなければ true。 */
    boolean isBusinessDay(LocalDate date);
}
