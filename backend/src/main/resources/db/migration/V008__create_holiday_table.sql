-- shared モジュールの表。銀行の休業日になる祝日(業務に依存しない営業日カレンダー)。
-- 土日と12月31日〜1月3日は、登録しなくても休業日になるので持たない。
CREATE SCHEMA IF NOT EXISTS shared;

CREATE TABLE shared.holiday
(
    -- UC-002 BR-003: A date is registered as a holiday only once.
    holiday DATE        NOT NULL PRIMARY KEY,
    name    VARCHAR(50) NOT NULL,
    -- UC-002 BR-002: Only Monday to Friday outside Dec 31 - Jan 3 can be registered.
    CONSTRAINT holiday_holiday_ck CHECK (
        EXTRACT(ISODOW FROM holiday) BETWEEN 1 AND 5
            AND NOT (EXTRACT(MONTH FROM holiday) = 12 AND EXTRACT(DAY FROM holiday) = 31)
            AND NOT (EXTRACT(MONTH FROM holiday) = 1 AND EXTRACT(DAY FROM holiday) <= 3))
);
