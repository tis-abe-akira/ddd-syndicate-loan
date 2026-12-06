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
       (4006, 'UC016 借り手', 'BORROWER', timestamp '2026-01-05 09:00:00');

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
       (4207, 4006, 4005, '他行がリード銀行', 100000000, 'JPY', 60, 'EQUAL_INSTALLMENT', 'FORMED', 4103, timestamp '2026-02-01 10:00:00');

-- ファシリティ
-- 4301: FIXED、ローンなし。A 5千万 / B 3千万 / リード 2千万(合計1億)。引き出せる期間 2026-11-02〜2027-03-31
-- 4302: FIXED、ローンなし。A・B・C 1千万ずつ(持分が等しい)
-- 4303: FIXED、ローンあり(Share Pie の数値例の②の後)。A 5千万 / B 3千万 / C 2千万、ローン A 4,900万 / B 1,500万 / C 1,600万
-- 4304: FIXED、依頼中のドローダウン 4401 あり。A 6千万 / B 4千万
-- 4305: 組成中(DRAFT)
-- 4306: FIXED、引き出せる期間 2026-12-07(月)〜2026-12-25(金)。A・B 1千万ずつ
-- 4307: FIXED、リード銀行は他行
insert into facility.facility (id, deal_id, commitment_amount, currency, start_date, end_date, status,
                               approval_request_id, version)
values (4301, 4201, 100000000, 'JPY', date '2026-11-02', date '2027-03-31', 'FIXED', null, 4),
       (4302, 4202, 30000000, 'JPY', date '2026-11-02', date '2027-03-31', 'FIXED', null, 4),
       (4303, 4203, 100000000, 'JPY', date '2026-11-02', date '2027-03-31', 'FIXED', null, 4),
       (4304, 4204, 100000000, 'JPY', date '2026-11-02', date '2027-03-31', 'FIXED', null, 4),
       (4305, 4205, 100000000, 'JPY', date '2026-11-02', date '2027-03-31', 'DRAFT', null, 1),
       (4306, 4206, 20000000, 'JPY', date '2026-12-07', date '2026-12-25', 'FIXED', null, 4),
       (4307, 4207, 100000000, 'JPY', date '2026-11-02', date '2027-03-31', 'FIXED', null, 4);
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
       (4307, 4002, 100000000);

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
