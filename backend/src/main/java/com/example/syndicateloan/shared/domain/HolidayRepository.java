package com.example.syndicateloan.shared.domain;

import java.time.LocalDate;

/** 祝日のポート。 */
public interface HolidayRepository {

    /** その日付の祝日が登録されていれば true。 */
    boolean exists(LocalDate date);
}
