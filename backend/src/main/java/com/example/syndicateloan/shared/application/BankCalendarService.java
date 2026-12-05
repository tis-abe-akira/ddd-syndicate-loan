package com.example.syndicateloan.shared.application;

import com.example.syndicateloan.shared.BankCalendar;
import com.example.syndicateloan.shared.domain.BankBusinessDays;
import com.example.syndicateloan.shared.domain.HolidayRepository;
import java.time.LocalDate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** {@link BankCalendar} の実装。祝日は登録したもの(UC-002)を読む。 */
@Service
@Transactional(readOnly = true)
public class BankCalendarService implements BankCalendar {

    private final HolidayRepository holidays;

    public BankCalendarService(HolidayRepository holidays) {
        this.holidays = holidays;
    }

    @Override
    public boolean isBusinessDay(LocalDate date) {
        return BankBusinessDays.isBusinessDay(date, holidays::exists);
    }
}
