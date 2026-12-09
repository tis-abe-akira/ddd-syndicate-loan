-- UC-016 ドローダウンを依頼する: API テストのテストデータ。
-- id は 4000 番台に固定し、本体のシーケンス(1 から)とぶつからないようにする。
-- 業務の「今日」は 2026-12-01(火)。お知らせは入れない(テストが、依頼で届いたお知らせだけを数えるため)。

-- 利用組織: リード銀行、参加行 A・B・C、他行、借り手。
-- 登録の古い順(UC-016 BR-005 の端数の最後の決め手)は B(1/4)→ リード(1/5)→ A(1/6)→ C(1/7)で、id の順と違える。
insert into organization.organization (id, name, kind, created_at)
values (4001, 'UC016 リード銀行', 'FINANCIAL_INSTITUTION', timestamp '2026-01-05 09:00:00'),
       (4002, 'UC016 参加行A', 'FINANCIAL_INSTITUTION', timestamp '2026-01-06 09:00:00'),
       (4003, 'UC016 参加行B', 'FINANCIAL_INSTITUTION', timestamp '2026-01-04 09:00:00'),
       (4004, 'UC016 参加行C', 'FINANCIAL_INSTITUTION', timestamp '2026-01-07 09:00:00'),
       (4005, 'UC016 他行', 'FINANCIAL_INSTITUTION', timestamp '2026-01-05 09:00:00'),
       (4006, 'UC016 借り手', 'BORROWER', timestamp '2026-01-05 09:00:00'),
       -- D と E は登録の日時まで同じ(UC-016 BR-005 の端数の、識別子の順の決め手)
       (4007, 'UC016 参加行D', 'FINANCIAL_INSTITUTION', timestamp '2026-01-08 09:00:00'),
       (4008, 'UC016 参加行E', 'FINANCIAL_INSTITUTION', timestamp '2026-01-08 09:00:00');

-- 利用者: リード銀行の業務ユーザーと組織管理者(業務ユーザーではない)、他行の業務ユーザー、
-- 参加行 A の利用者2人と無効な利用者、参加行 B・C の利用者
insert into organization.app_user (id, organization_id, name, email, active)
values (4101, 4001, 'リード担当', 'lead.user@uc016.example.com', true),
       (4102, 4001, 'リード管理者', 'lead.admin@uc016.example.com', true),
       (4103, 4005, '他行担当', 'other.user@uc016.example.com', true),
       (4111, 4002, '参加行A担当1', 'a.user1@uc016.example.com', true),
       (4112, 4002, '参加行A担当2', 'a.user2@uc016.example.com', true),
       (4113, 4002, '参加行A退職者', 'a.retired@uc016.example.com', false),
       (4121, 4003, '参加行B担当', 'b.user@uc016.example.com', true),
       (4131, 4004, '参加行C担当', 'c.user@uc016.example.com', true);
insert into organization.user_role (user_id, role)
values (4101, 'BUSINESS_USER'),
       (4102, 'ORG_ADMIN'),
       (4103, 'BUSINESS_USER'),
       (4111, 'BUSINESS_USER'),
       (4112, 'BUSINESS_USER'),
       (4113, 'BUSINESS_USER'),
       (4121, 'BUSINESS_USER'),
       (4131, 'BUSINESS_USER');

-- 融資案件: 4207 だけリード銀行が他行、ほかはリード銀行 4001。借り手 4006、通貨 JPY
insert into syndicate.deal (id, borrower_organization_id, lead_organization_id, purpose, requested_amount,
                            currency, requested_term_months, requested_repayment_method, status, applied_by,
                            applied_at)
values (4201, 4006, 4001, '初めてのドローダウン', 100000000, 'JPY', 60, 'EQUAL_INSTALLMENT', 'FORMED', 4101, timestamp '2026-02-01 10:00:00'),
       (4202, 4006, 4001, '持分の等しいファシリティ', 30000000, 'JPY', 60, 'EQUAL_INSTALLMENT', 'FORMED', 4101, timestamp '2026-02-01 10:00:00'),
       (4203, 4006, 4001, 'ローンのあるファシリティ', 100000000, 'JPY', 60, 'EQUAL_INSTALLMENT', 'FORMED', 4101, timestamp '2026-02-01 10:00:00'),
       (4204, 4006, 4001, '依頼中のドローダウンあり', 100000000, 'JPY', 60, 'EQUAL_INSTALLMENT', 'FORMED', 4101, timestamp '2026-02-01 10:00:00'),
       (4205, 4006, 4001, '組成中', 100000000, 'JPY', 60, 'EQUAL_INSTALLMENT', 'PREPARING', 4101, timestamp '2026-02-01 10:00:00'),
       (4206, 4006, 4001, '引き出せる期間が短い', 20000000, 'JPY', 60, 'EQUAL_INSTALLMENT', 'FORMED', 4101, timestamp '2026-02-01 10:00:00'),
       (4207, 4006, 4005, '他行がリード銀行', 100000000, 'JPY', 60, 'EQUAL_INSTALLMENT', 'FORMED', 4103, timestamp '2026-02-01 10:00:00'),
       (4208, 4006, 4001, '登録の日時が同じ参加行', 20000000, 'JPY', 60, 'EQUAL_INSTALLMENT', 'FORMED', 4101, timestamp '2026-02-01 10:00:00');

-- ファシリティ
-- 4301: FIXED、ローンなし。A 5千万 / B 3千万 / リード 2千万(合計1億)。引き出せる期間 2026-11-02〜2027-03-31
-- 4302: FIXED、ローンなし。A・B・C 1千万ずつ(持分が等しい)
-- 4303: FIXED、ローンあり(Share Pie の数値例の②の後)。A 5千万 / B 3千万 / C 2千万、ローン A 4,900万 / B 1,500万 / C 1,600万
-- 4304: FIXED、依頼中のドローダウン 4401 あり。A 6千万 / B 4千万
-- 4305: 組成中(DRAFT)
-- 4306: FIXED、引き出せる期間 2026-12-07(月)〜2026-12-25(金)。A・B 1千万ずつ
-- 4307: FIXED、リード銀行は他行
-- 4308: FIXED、ローンなし。D・E 1千万ずつ(持分も登録の日時も同じ)
insert into facility.facility (id, deal_id, commitment_amount, currency, start_date, end_date, status,
                               approval_request_id, version)
values (4301, 4201, 100000000, 'JPY', date '2026-11-02', date '2027-03-31', 'FIXED', null, 4),
       (4302, 4202, 30000000, 'JPY', date '2026-11-02', date '2027-03-31', 'FIXED', null, 4),
       (4303, 4203, 100000000, 'JPY', date '2026-11-02', date '2027-03-31', 'FIXED', null, 4),
       (4304, 4204, 100000000, 'JPY', date '2026-11-02', date '2027-03-31', 'FIXED', null, 4),
       (4305, 4205, 100000000, 'JPY', date '2026-11-02', date '2027-03-31', 'DRAFT', null, 1),
       (4306, 4206, 20000000, 'JPY', date '2026-12-07', date '2026-12-25', 'FIXED', null, 4),
       (4307, 4207, 100000000, 'JPY', date '2026-11-02', date '2027-03-31', 'FIXED', null, 4),
       (4308, 4208, 20000000, 'JPY', date '2026-11-02', date '2027-03-31', 'FIXED', null, 4);
insert into facility.facility_share (facility_id, organization_id, amount)
values (4301, 4002, 50000000),
       (4301, 4003, 30000000),
       (4301, 4001, 20000000),
       (4302, 4002, 10000000),
       (4302, 4003, 10000000),
       (4302, 4004, 10000000),
       (4303, 4002, 50000000),
       (4303, 4003, 30000000),
       (4303, 4004, 20000000),
       (4304, 4002, 60000000),
       (4304, 4003, 40000000),
       (4305, 4002, 100000000),
       (4306, 4002, 10000000),
       (4306, 4003, 10000000),
       (4307, 4002, 100000000),
       (4308, 4008, 10000000),
       (4308, 4007, 10000000);

-- ローン: 4303 は実行済みのドローダウンが2回(5千万、3千万)あり、元本の残高は8千万
insert into loan.loan (id, facility_id, status, version)
values (4501, 4303, 'ACTIVE', 2);
insert into loan.loan_share (loan_id, organization_id, amount)
values (4501, 4002, 49000000),
       (4501, 4003, 15000000),
       (4501, 4004, 16000000);

-- ドローダウン: 4401 は 4304 の依頼中、4402・4403 は 4303 の実行済み、4404 は 4303 の取消し
insert into loan.drawdown (id, facility_id, amount, purpose, annual_interest_rate, drawdown_date, term_months,
                           repayment_cycle, repayment_method, status, executed_at, version)
values (4401, 4304, 10000000, '設備資金', 1.500000, date '2026-12-10', 60, 'MONTHLY', 'EQUAL_INSTALLMENT', 'REQUESTED', null, 0),
       (4402, 4303, 50000000, '運転資金', 1.250000, date '2026-11-04', 60, 'MONTHLY', 'EQUAL_INSTALLMENT', 'EXECUTED', timestamp '2026-11-04 10:00:00', 3),
       (4403, 4303, 30000000, '運転資金', 1.250000, date '2026-11-16', 60, 'MONTHLY', 'BULLET_PAYMENT', 'EXECUTED', timestamp '2026-11-16 10:00:00', 3),
       (4404, 4303, 5000000, '運転資金', 1.250000, date '2026-11-20', 12, 'MONTHLY', 'BULLET_PAYMENT', 'CANCELLED', null, 1);
insert into loan.drawdown_contribution (drawdown_id, organization_id, requested_amount, answer, answered_amount,
                                        request_revision, approval_request_id)
values (4401, 4002, 6000000, 'PENDING', null, 1, null),
       (4401, 4003, 4000000, 'PENDING', null, 1, null);

-- 銀行の休業日になる祝日(UC-002 は未実装のため、テストデータで入れる)
insert into shared.holiday (holiday, name)
values (date '2027-01-11', '成人の日');

-- ---------------------------------------------------------------------------------------------------------------
-- E2E(frontend/e2e/UC-016-ドローダウンを依頼する.spec.ts)のテストデータ。API テストは使わない。
-- E2E の業務の「今日」は 2026-12-03(TestSyndicateLoanApplication)で、実行日には遠い先の 2040 年の銀行営業日を使い、引き出せる期間を
-- 2026-11-02〜2040-12-28 にする。依頼は取り消せない(UC-018 は未実装)ので、テストごとにファシリティを分ける。
-- 参加行 A・B は本シナリオのファシリティ 4321 だけに参加させ、届いたお知らせが本シナリオのものだけになるようにする。

insert into organization.organization (id, name, kind, created_at)
values (4021, 'UC016 E2E リード銀行', 'FINANCIAL_INSTITUTION', timestamp '2026-01-05 09:00:00'),
       (4022, 'UC016 E2E 参加行A', 'FINANCIAL_INSTITUTION', timestamp '2026-01-06 09:00:00'),
       (4023, 'UC016 E2E 参加行B', 'FINANCIAL_INSTITUTION', timestamp '2026-01-04 09:00:00'),
       (4024, 'UC016 E2E 参加行C', 'FINANCIAL_INSTITUTION', timestamp '2026-01-07 09:00:00'),
       (4025, 'UC016 E2E 参加行D', 'FINANCIAL_INSTITUTION', timestamp '2026-01-08 09:00:00'),
       (4026, 'UC016 E2E 他行', 'FINANCIAL_INSTITUTION', timestamp '2026-01-05 09:00:00'),
       (4027, 'UC016 E2E 借り手', 'BORROWER', timestamp '2026-01-05 09:00:00');

insert into organization.app_user (id, organization_id, name, email, active)
values (4141, 4021, 'E2E リード担当', 'lead.user@uc016-e2e.example.com', true),
       (4142, 4022, 'E2E 参加行A担当', 'a.user@uc016-e2e.example.com', true),
       (4143, 4026, 'E2E 他行担当', 'other.user@uc016-e2e.example.com', true);
insert into organization.user_role (user_id, role)
values (4141, 'BUSINESS_USER'),
       (4142, 'BUSINESS_USER'),
       (4143, 'BUSINESS_USER');

-- 融資案件: リード銀行 4021、借り手 4027。4228 だけ組成準備中
insert into syndicate.deal (id, borrower_organization_id, lead_organization_id, purpose, requested_amount,
                            currency, requested_term_months, requested_repayment_method, status, applied_by,
                            applied_at)
values (4221, 4027, 4021, 'E2E 本シナリオ', 100000000, 'JPY', 60, 'EQUAL_INSTALLMENT', 'FORMED', 4141, timestamp '2026-02-01 10:00:00'),
       (4222, 4027, 4021, 'E2E A2', 100000000, 'JPY', 60, 'EQUAL_INSTALLMENT', 'FORMED', 4141, timestamp '2026-02-01 10:00:00'),
       (4223, 4027, 4021, 'E2E A3', 100000000, 'JPY', 60, 'EQUAL_INSTALLMENT', 'FORMED', 4141, timestamp '2026-02-01 10:00:00'),
       (4224, 4027, 4021, 'E2E A4', 20000000, 'JPY', 60, 'EQUAL_INSTALLMENT', 'FORMED', 4141, timestamp '2026-02-01 10:00:00'),
       (4225, 4027, 4021, 'E2E A5', 20000000, 'JPY', 60, 'EQUAL_INSTALLMENT', 'FORMED', 4141, timestamp '2026-02-01 10:00:00'),
       (4226, 4027, 4021, 'E2E A6', 100000000, 'JPY', 60, 'EQUAL_INSTALLMENT', 'FORMED', 4141, timestamp '2026-02-01 10:00:00'),
       (4227, 4027, 4021, 'E2E A7', 20000000, 'JPY', 60, 'EQUAL_INSTALLMENT', 'FORMED', 4141, timestamp '2026-02-01 10:00:00'),
       (4228, 4027, 4021, 'E2E 組成中', 20000000, 'JPY', 60, 'EQUAL_INSTALLMENT', 'PREPARING', 4141, timestamp '2026-02-01 10:00:00');

-- ファシリティ(4328 だけ組成中、ほかは FIXED)
-- 4321 本シナリオ: A 5千万 / B 3千万 / リード 2千万、ローンなし
-- 4322 A2: C 6千万 / D 4千万、依頼中のドローダウン 4421
-- 4323 A3: C 6千万 / D 4千万、ローン C 4,800万 / D 3,200万(利用可能額 2千万、余地 C 1,200万 / D 800万)
-- 4324 A4、4325 A5、4327 A7、4328: C・D 1千万ずつ、ローンなし
-- 4326 A6: C 5千万 / D 5千万、ローン C 4,900万 / D 1,000万(余地 C 100万 / D 4,000万)
insert into facility.facility (id, deal_id, commitment_amount, currency, start_date, end_date, status,
                               approval_request_id, version)
values (4321, 4221, 100000000, 'JPY', date '2026-11-02', date '2040-12-28', 'FIXED', null, 4),
       (4322, 4222, 100000000, 'JPY', date '2026-11-02', date '2040-12-28', 'FIXED', null, 4),
       (4323, 4223, 100000000, 'JPY', date '2026-11-02', date '2040-12-28', 'FIXED', null, 4),
       (4324, 4224, 20000000, 'JPY', date '2026-11-02', date '2040-12-28', 'FIXED', null, 4),
       (4325, 4225, 20000000, 'JPY', date '2026-11-02', date '2040-12-28', 'FIXED', null, 4),
       (4326, 4226, 100000000, 'JPY', date '2026-11-02', date '2040-12-28', 'FIXED', null, 4),
       (4327, 4227, 20000000, 'JPY', date '2026-11-02', date '2040-12-28', 'FIXED', null, 4),
       (4328, 4228, 20000000, 'JPY', date '2026-11-02', date '2040-12-28', 'DRAFT', null, 1);
insert into facility.facility_share (facility_id, organization_id, amount)
values (4321, 4022, 50000000),
       (4321, 4023, 30000000),
       (4321, 4021, 20000000),
       (4322, 4024, 60000000),
       (4322, 4025, 40000000),
       (4323, 4024, 60000000),
       (4323, 4025, 40000000),
       (4324, 4024, 10000000),
       (4324, 4025, 10000000),
       (4325, 4024, 10000000),
       (4325, 4025, 10000000),
       (4326, 4024, 50000000),
       (4326, 4025, 50000000),
       (4327, 4024, 10000000),
       (4327, 4025, 10000000),
       (4328, 4024, 10000000),
       (4328, 4025, 10000000);

insert into loan.loan (id, facility_id, status, version)
values (4521, 4323, 'ACTIVE', 1),
       (4522, 4326, 'ACTIVE', 1);
insert into loan.loan_share (loan_id, organization_id, amount)
values (4521, 4024, 48000000),
       (4521, 4025, 32000000),
       (4522, 4024, 49000000),
       (4522, 4025, 10000000);

insert into loan.drawdown (id, facility_id, amount, purpose, annual_interest_rate, drawdown_date, term_months,
                           repayment_cycle, repayment_method, status, executed_at, version)
values (4421, 4322, 10000000, 'E2E 設備資金', 1.500000, date '2040-06-11', 36, 'MONTHLY', 'BULLET_PAYMENT', 'REQUESTED', null, 0);
insert into loan.drawdown_contribution (drawdown_id, organization_id, requested_amount, answer, answered_amount,
                                        request_revision, approval_request_id)
values (4421, 4024, 6000000, 'PENDING', null, 1, null),
       (4421, 4025, 4000000, 'PENDING', null, 1, null);

-- A4 で使う、平日の祝日
insert into shared.holiday (holiday, name)
values (date '2040-07-16', '海の日');
