package com.example.syndicateloan.shared.persistence;

import static com.example.syndicateloan.shared.persistence.jooq.generated.Tables.HOLIDAY;

import com.example.syndicateloan.shared.domain.HolidayRepository;
import java.time.LocalDate;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** {@link HolidayRepository} の jOOQ のアダプタ。 */
@Repository
@Transactional(readOnly = true)
public class JooqHolidayRepository implements HolidayRepository {

    private final DSLContext ctx;

    public JooqHolidayRepository(DSLContext ctx) {
        this.ctx = ctx;
    }

    @Override
    public boolean exists(LocalDate date) {
        return ctx.fetchExists(HOLIDAY, HOLIDAY.HOLIDAY_.eq(date));
    }
}
