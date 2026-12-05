package com.example.syndicateloan.shared.domain;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.MonthDay;
import java.util.function.Predicate;

/** 銀行営業日の規則(用語集「銀行営業日」)。 */
public final class BankBusinessDays {

    private static final MonthDay YEAR_END = MonthDay.of(12, 31);
    private static final MonthDay NEW_YEAR_LAST = MonthDay.of(1, 3);

    private BankBusinessDays() {
    }

    /**
     * 日付が銀行営業日か。
     *
     * @param isHoliday 登録した祝日か(土日と年末年始は登録しない)
     */
    // UC-002 BR-001: Weekends, Dec 31 - Jan 3 and registered holidays are closed.
    public static boolean isBusinessDay(LocalDate date, Predicate<LocalDate> isHoliday) {
        return !isAlwaysClosed(date) && !isHoliday.test(date);
    }

    /** 祝日として登録しなくても休業日になる日(土日と12月31日〜1月3日)。 */
    public static boolean isAlwaysClosed(LocalDate date) {
        DayOfWeek day = date.getDayOfWeek();
        MonthDay monthDay = MonthDay.from(date);
        return day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY
                || monthDay.equals(YEAR_END) || !monthDay.isAfter(NEW_YEAR_LAST);
    }
}
