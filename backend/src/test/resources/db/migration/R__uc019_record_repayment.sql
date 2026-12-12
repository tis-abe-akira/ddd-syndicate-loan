-- UC-019 返済の入金を記録する: API テストのテストデータ。
-- id は 19000 番台に固定し、本体のシーケンス(1 から)と、ほかのユースケースのテストデータとぶつからないようにする。
-- API テストは 19000〜19499、E2E は 19500〜19999 を使う(E2E のデータは、このファイルの後半)。
-- API テストの業務の「今日」は 2026-12-03(木、日本時間)。
-- ローンのシェアパイの合計(元本の残高)は、実行済みのドローダウンの入金のない行の元本の合計に等しくしてある
-- (UC-019 BR-008: 各ドローダウンの最後の行に元本の残りがある)。

-- 利用組織: リード銀行、参加行 A・B、他行(参加していない)、借り手
insert into organization.organization (id, name, kind, created_at)
values (19001, 'UC019 リード銀行', 'FINANCIAL_INSTITUTION', timestamp '2026-01-05 09:00:00'),
       (19002, 'UC019 参加行A', 'FINANCIAL_INSTITUTION', timestamp '2026-01-05 09:00:00'),
       (19003, 'UC019 参加行B', 'FINANCIAL_INSTITUTION', timestamp '2026-01-05 09:00:00'),
       (19004, 'UC019 他行', 'FINANCIAL_INSTITUTION', timestamp '2026-01-05 09:00:00'),
       (19005, 'UC019 借り手', 'BORROWER', timestamp '2026-01-05 09:00:00');

-- 利用者: リード銀行の担当・担当2・組織管理者(業務ユーザーではない)、参加行 A の担当、他行の担当、借り手の担当
insert into organization.app_user (id, organization_id, name, email, position_id, active)
values (19101, 19001, 'リード担当', 'lead.user@uc019.example.com', null, true),
       (19102, 19001, 'リード担当2', 'lead.user2@uc019.example.com', null, true),
       (19104, 19001, 'リード管理者', 'lead.admin@uc019.example.com', null, true),
       (19111, 19002, '参加行A担当', 'a.user@uc019.example.com', null, true),
       (19131, 19004, '他行担当', 'other.user@uc019.example.com', null, true),
       (19141, 19005, '借り手担当', 'borrower.user@uc019.example.com', null, true);
insert into organization.user_role (user_id, role)
values (19101, 'BUSINESS_USER'),
       (19102, 'BUSINESS_USER'),
       (19104, 'ORG_ADMIN'),
       (19111, 'BUSINESS_USER'),
       (19131, 'BUSINESS_USER'),
       (19141, 'BUSINESS_USER');

-- 融資案件 19201〜19211 とファシリティ 19301〜19311(n はテスト): 1 本シナリオ、2 古い行から順に(BR-008、A6)、
-- 3 返済日(BR-001)、4 完済、5 遅延中、6 欠番、7〜9 トランザクションの外で動かすテスト、10 ローンなし、11 返済日前。
-- すべて FIXED、引き出せる期間 2026-06-01〜2027-03-31。持分は 1 だけ A 5千万 / B 3千万 / リード 2千万、ほかは
-- A・B 1千万ずつ
insert into syndicate.deal (id, borrower_organization_id, lead_organization_id, purpose, requested_amount,
                            currency, requested_term_months, requested_repayment_method, status, applied_by,
                            applied_at)
select 19200 + n, 19005, 19001, 'UC019 融資案件 ' || n, 100000000, 'JPY', 12, 'BULLET_PAYMENT', 'FORMED', 19101,
       timestamp '2026-02-01 10:00:00'
from generate_series(1, 11) as n;
insert into facility.facility (id, deal_id, commitment_amount, currency, start_date, end_date, status,
                               approval_request_id, version)
select 19300 + n, 19200 + n, case when n = 1 then 100000000 else 20000000 end, 'JPY', date '2026-06-01',
       date '2027-03-31', 'FIXED', null, 4
from generate_series(1, 11) as n;
insert into facility.facility_share (facility_id, organization_id, amount)
values (19301, 19002, 50000000),
       (19301, 19003, 30000000),
       (19301, 19001, 20000000);
insert into facility.facility_share (facility_id, organization_id, amount)
select 19300 + n, 19002, 10000000 from generate_series(2, 11) as n
union all
select 19300 + n, 19003, 10000000 from generate_series(2, 11) as n;

-- ローン(ローン 1935n はファシリティ 1930n)とシェアパイ
-- 19351 本シナリオ: 返済中、版 2。A 4,900万 / B 1,500万 / リード 1,600万(数値例②の後。ファシリティの比率と違う)
-- 19352 古い行から: 返済中、版 1。A 300万 / B 200万
-- 19353 返済日: 返済中、版 1。A 90万 / B 60万
-- 19354 完済: 返済中、版 3。A 300,001円 / B 200,000円
-- 19355 遅延中: 遅延中、版 2。A 180万 / B 120万
-- 19357〜19359: 返済中、版 1。A 60万 / B 40万
-- 19361 返済日前: 返済中、版 1。A 30万 / B 20万
insert into loan.loan (id, facility_id, status, version)
values (19351, 19301, 'ACTIVE', 2),
       (19352, 19302, 'ACTIVE', 1),
       (19353, 19303, 'ACTIVE', 1),
       (19354, 19304, 'ACTIVE', 3),
       (19355, 19305, 'OVERDUE', 2),
       (19357, 19307, 'ACTIVE', 1),
       (19358, 19308, 'ACTIVE', 1),
       (19359, 19309, 'ACTIVE', 1),
       (19361, 19311, 'ACTIVE', 1);
insert into loan.loan_share (loan_id, organization_id, amount)
values (19351, 19002, 49000000),
       (19351, 19003, 15000000),
       (19351, 19001, 16000000),
       (19352, 19002, 3000000),
       (19352, 19003, 2000000),
       (19353, 19002, 900000),
       (19353, 19003, 600000),
       (19354, 19002, 300001),
       (19354, 19003, 200000),
       (19355, 19002, 1800000),
       (19355, 19003, 1200000),
       (19357, 19002, 600000),
       (19357, 19003, 400000),
       (19358, 19002, 600000),
       (19358, 19003, 400000),
       (19359, 19002, 600000),
       (19359, 19003, 400000),
       (19361, 19002, 300000),
       (19361, 19003, 200000);

-- 実行済みのドローダウン(返済予定表の行は、仕様の式ではなく、合計が合うように決めた額)
-- 19401(19301): 2026-10-05 実行、8,000万円
-- 19402(19302): 2026-08-03 実行、300万円。19403(19302): 2026-07-03 実行、200万円
-- 19404(19303): 2026-09-03 実行、100万円。19405(19303): 2026-11-04 実行、50万円
-- 19406(19304): 2026-06-03 実行、2,000,001円
-- 19407(19305): 2026-08-03 実行、400万円
-- 19408(19307)、19409(19308)、19410(19309): 2026-10-05 実行、100万円
-- 19411(19311): 2026-11-04 実行、50万円
insert into loan.drawdown (id, facility_id, amount, purpose, annual_interest_rate, drawdown_date, term_months,
                           repayment_cycle, repayment_method, status, executed_at, version)
values (19401, 19301, 80000000, '設備資金', 1.500000, date '2026-10-05', 2, 'MONTHLY', 'EQUAL_INSTALLMENT', 'EXECUTED', timestamp '2026-10-05 10:00:00', 4),
       (19402, 19302, 3000000, '運転資金', 1.000000, date '2026-08-03', 3, 'MONTHLY', 'EQUAL_INSTALLMENT', 'EXECUTED', timestamp '2026-08-03 10:00:00', 4),
       (19403, 19302, 2000000, '運転資金', 1.000000, date '2026-07-03', 2, 'MONTHLY', 'BULLET_PAYMENT', 'EXECUTED', timestamp '2026-07-03 10:00:00', 4),
       (19404, 19303, 1000000, '運転資金', 1.000000, date '2026-09-03', 3, 'MONTHLY', 'BULLET_PAYMENT', 'EXECUTED', timestamp '2026-09-03 10:00:00', 4),
       (19405, 19303, 500000, '運転資金', 1.000000, date '2026-11-04', 2, 'MONTHLY', 'BULLET_PAYMENT', 'EXECUTED', timestamp '2026-11-04 10:00:00', 4),
       (19406, 19304, 2000001, '運転資金', 1.000000, date '2026-06-03', 3, 'MONTHLY', 'EQUAL_INSTALLMENT', 'EXECUTED', timestamp '2026-06-03 10:00:00', 4),
       (19407, 19305, 4000000, '運転資金', 1.000000, date '2026-08-03', 4, 'MONTHLY', 'EQUAL_INSTALLMENT', 'EXECUTED', timestamp '2026-08-03 10:00:00', 4),
       (19408, 19307, 1000000, '運転資金', 1.000000, date '2026-10-05', 1, 'MONTHLY', 'BULLET_PAYMENT', 'EXECUTED', timestamp '2026-10-05 10:00:00', 4),
       (19409, 19308, 1000000, '運転資金', 1.000000, date '2026-10-05', 1, 'MONTHLY', 'BULLET_PAYMENT', 'EXECUTED', timestamp '2026-10-05 10:00:00', 4),
       (19410, 19309, 1000000, '運転資金', 1.000000, date '2026-10-05', 1, 'MONTHLY', 'BULLET_PAYMENT', 'EXECUTED', timestamp '2026-10-05 10:00:00', 4),
       (19411, 19311, 500000, '運転資金', 1.000000, date '2026-11-04', 2, 'MONTHLY', 'BULLET_PAYMENT', 'EXECUTED', timestamp '2026-11-04 10:00:00', 4);

-- 返済予定表の行(* は入金を記録済み)
insert into loan.repayment_schedule_item (id, drawdown_id, installment_no, due_date, principal, interest)
values (19441, 19401, 1, date '2026-11-05', 20000000, 1000001),
       (19442, 19401, 2, date '2026-12-07', 60000000, 50000),
       (19443, 19402, 1, date '2026-09-03', 1000000, 3000),
       (19444, 19402, 2, date '2026-10-05', 1000000, 2000),
       (19445, 19402, 3, date '2026-11-04', 1000000, 1000),
       (19446, 19403, 1, date '2026-08-03', 0, 2000), -- *
       (19447, 19403, 2, date '2026-09-04', 2000000, 2000),
       (19448, 19404, 1, date '2026-10-05', 0, 1000), -- *
       (19449, 19404, 2, date '2026-11-05', 0, 1000), -- *
       (19450, 19404, 3, date '2026-12-03', 1000000, 1000),
       (19451, 19405, 1, date '2026-12-04', 0, 500),
       (19452, 19405, 2, date '2027-01-05', 500000, 500),
       (19453, 19406, 1, date '2026-07-03', 1000000, 500), -- *
       (19454, 19406, 2, date '2026-08-03', 500000, 300), -- *
       (19455, 19406, 3, date '2026-09-03', 500001, 100),
       (19456, 19407, 1, date '2026-09-03', 1000000, 3000), -- *
       (19457, 19407, 2, date '2026-10-05', 1000000, 2000),
       (19458, 19407, 3, date '2026-11-04', 1000000, 1500),
       (19459, 19407, 4, date '2026-12-03', 1000000, 1000),
       (19460, 19408, 1, date '2026-11-05', 1000000, 1000),
       (19461, 19409, 1, date '2026-11-05', 1000000, 1000),
       (19462, 19410, 1, date '2026-11-05', 1000000, 1000),
       (19463, 19411, 1, date '2026-12-04', 0, 400),
       (19464, 19411, 2, date '2027-01-05', 500000, 400);

-- 記録済みの入金と配分
insert into loan.repayment (id, loan_id, schedule_item_id, received_on, principal, interest, recorded_by, recorded_at)
values (19481, 19352, 19446, date '2026-08-03', 0, 2000, 19101, timestamp '2026-08-03 15:00:00'),
       (19482, 19353, 19448, date '2026-10-05', 0, 1000, 19101, timestamp '2026-10-05 15:00:00'),
       (19483, 19353, 19449, date '2026-11-05', 0, 1000, 19101, timestamp '2026-11-05 15:00:00'),
       (19484, 19354, 19453, date '2026-07-03', 1000000, 500, 19101, timestamp '2026-07-03 15:00:00'),
       (19485, 19354, 19454, date '2026-08-03', 500000, 300, 19101, timestamp '2026-08-03 15:00:00'),
       (19486, 19355, 19456, date '2026-09-03', 1000000, 3000, 19101, timestamp '2026-09-03 15:00:00');
insert into loan.repayment_distribution (repayment_id, organization_id, principal, interest)
values (19481, 19002, 0, 1200),
       (19481, 19003, 0, 800),
       (19482, 19002, 0, 600),
       (19482, 19003, 0, 400),
       (19483, 19002, 0, 600),
       (19483, 19003, 0, 400),
       (19484, 19002, 600000, 300),
       (19484, 19003, 400000, 200),
       (19485, 19002, 300000, 180),
       (19485, 19003, 200000, 120),
       (19486, 19002, 600000, 1800),
       (19486, 19003, 400000, 1200);

-- ---------------------------------------------------------------------------------------------------------------
-- E2E(frontend/e2e/UC-019-返済の入金を記録する.spec.ts)のテストデータ。API テストは使わない。
-- E2E の業務の「今日」は 2026-12-03(木、日本時間)に固定する(TestSyndicateLoanApplication)。返済日と入金日は、その日を
-- 基準に決めてある。テストごとに、融資案件・ファシリティ・ローンを一つずつ持つ。UC-019 はお知らせを届けない。
-- ローンのシェアパイの合計(元本の残高)は、実行済みのドローダウンの入金のない行の元本の合計に等しくしてある。

insert into organization.organization (id, name, kind, created_at)
values (19501, 'UC019 E2E リード銀行', 'FINANCIAL_INSTITUTION', timestamp '2026-01-05 09:00:00'),
       (19502, 'UC019 E2E 参加行A', 'FINANCIAL_INSTITUTION', timestamp '2026-01-05 09:00:00'),
       (19503, 'UC019 E2E 参加行B', 'FINANCIAL_INSTITUTION', timestamp '2026-01-05 09:00:00'),
       (19504, 'UC019 E2E 借り手', 'BORROWER', timestamp '2026-01-05 09:00:00');

-- リード銀行の担当者は二人(A4 で、もう一人が先に記録する)。組織管理者は業務ユーザーではない
insert into organization.app_user (id, organization_id, name, email, position_id, active)
values (19601, 19501, 'E2E リード担当', 'lead.user@uc019-e2e.example.com', null, true),
       (19602, 19501, 'E2E リード担当2', 'lead.user2@uc019-e2e.example.com', null, true),
       (19603, 19501, 'E2E リード管理者', 'lead.admin@uc019-e2e.example.com', null, true),
       (19611, 19502, 'E2E 参加行A担当', 'a.user@uc019-e2e.example.com', null, true);
insert into organization.user_role (user_id, role)
values (19601, 'BUSINESS_USER'),
       (19602, 'BUSINESS_USER'),
       (19603, 'ORG_ADMIN'),
       (19611, 'BUSINESS_USER');

-- 融資案件 19701〜19710 とファシリティ 19801〜19810(n はテスト): 1 本シナリオ、2 A5、3 A1、4 A2、5 A3、6 A4、
-- 7 古い行から順に(BR-008)、8 完済、9 遅延中、10 ローンなし(A1)。すべて FIXED、引き出せる期間 2026-06-01〜2027-03-31。
-- 持分は 1 だけ A 5千万 / B 3千万 / リード 2千万、ほかは A・B 1千万ずつ
insert into syndicate.deal (id, borrower_organization_id, lead_organization_id, purpose, requested_amount,
                            currency, requested_term_months, requested_repayment_method, status, applied_by,
                            applied_at)
select 19700 + n, 19504, 19501, 'UC019 E2E 融資案件 ' || n, 100000000, 'JPY', 12, 'BULLET_PAYMENT', 'FORMED',
       19601, timestamp '2026-02-01 10:00:00'
from generate_series(1, 10) as n;
insert into facility.facility (id, deal_id, commitment_amount, currency, start_date, end_date, status,
                               approval_request_id, version)
select 19800 + n, 19700 + n, case when n = 1 then 100000000 else 20000000 end, 'JPY', date '2026-06-01',
       date '2027-03-31', 'FIXED', null, 4
from generate_series(1, 10) as n;
insert into facility.facility_share (facility_id, organization_id, amount)
values (19801, 19502, 50000000),
       (19801, 19503, 30000000),
       (19801, 19501, 20000000);
insert into facility.facility_share (facility_id, organization_id, amount)
select 19800 + n, 19502, 10000000 from generate_series(2, 10) as n
union all
select 19800 + n, 19503, 10000000 from generate_series(2, 10) as n;

-- ローン(ローン 1985n はファシリティ 1980n)とシェアパイ
-- 19851 本シナリオ: 返済中、版 2。A 4,900万 / B 1,500万 / リード 1,600万(数値例②の後。ファシリティの比率と違う)
-- 19852 A5、19854 A2、19855 A3、19856 A4: 返済中、版 1。A 60万 / B 40万
-- 19853 A1: 返済中、版 1。A 30万 / B 20万
-- 19857 古い行から: 返済中、版 1。A 180万 / B 120万
-- 19858 完済: 返済中、版 3。A 300,001円 / B 200,000円
-- 19859 遅延中: 遅延中、版 2。A 180万 / B 120万
insert into loan.loan (id, facility_id, status, version)
values (19851, 19801, 'ACTIVE', 2),
       (19852, 19802, 'ACTIVE', 1),
       (19853, 19803, 'ACTIVE', 1),
       (19854, 19804, 'ACTIVE', 1),
       (19855, 19805, 'ACTIVE', 1),
       (19856, 19806, 'ACTIVE', 1),
       (19857, 19807, 'ACTIVE', 1),
       (19858, 19808, 'ACTIVE', 3),
       (19859, 19809, 'OVERDUE', 2);
insert into loan.loan_share (loan_id, organization_id, amount)
values (19851, 19502, 49000000),
       (19851, 19503, 15000000),
       (19851, 19501, 16000000),
       (19852, 19502, 600000),
       (19852, 19503, 400000),
       (19853, 19502, 300000),
       (19853, 19503, 200000),
       (19854, 19502, 600000),
       (19854, 19503, 400000),
       (19855, 19502, 600000),
       (19855, 19503, 400000),
       (19856, 19502, 600000),
       (19856, 19503, 400000),
       (19857, 19502, 1800000),
       (19857, 19503, 1200000),
       (19858, 19502, 300001),
       (19858, 19503, 200000),
       (19859, 19502, 1800000),
       (19859, 19503, 1200000);

-- 実行済みのドローダウン(返済予定表の行は、仕様の式ではなく、合計が合うように決めた額)
-- 19901(19801): 2026-10-05、8,000万円。19902、19904〜19906(19802、19804〜19806): 2026-10-05、100万円
-- 19903(19803): 2026-11-04、50万円。19907(19807): 2026-08-03、200万円。19908(19807): 2026-08-04、100万円
-- 19909(19808): 2026-06-03、2,000,001円。19910(19809): 2026-08-03、400万円
insert into loan.drawdown (id, facility_id, amount, purpose, annual_interest_rate, drawdown_date, term_months,
                           repayment_cycle, repayment_method, status, executed_at, version)
values (19901, 19801, 80000000, 'E2E 設備資金', 1.500000, date '2026-10-05', 2, 'MONTHLY', 'EQUAL_INSTALLMENT', 'EXECUTED', timestamp '2026-10-05 10:00:00', 4),
       (19902, 19802, 1000000, 'E2E 運転資金', 1.000000, date '2026-10-05', 1, 'MONTHLY', 'BULLET_PAYMENT', 'EXECUTED', timestamp '2026-10-05 10:00:00', 4),
       (19903, 19803, 500000, 'E2E 運転資金', 1.000000, date '2026-11-04', 2, 'MONTHLY', 'BULLET_PAYMENT', 'EXECUTED', timestamp '2026-11-04 10:00:00', 4),
       (19904, 19804, 1000000, 'E2E 運転資金', 1.000000, date '2026-10-05', 1, 'MONTHLY', 'BULLET_PAYMENT', 'EXECUTED', timestamp '2026-10-05 10:00:00', 4),
       (19905, 19805, 1000000, 'E2E 運転資金', 1.000000, date '2026-10-05', 2, 'MONTHLY', 'EQUAL_INSTALLMENT', 'EXECUTED', timestamp '2026-10-05 10:00:00', 4),
       (19906, 19806, 1000000, 'E2E 運転資金', 1.000000, date '2026-10-05', 2, 'MONTHLY', 'EQUAL_INSTALLMENT', 'EXECUTED', timestamp '2026-10-05 10:00:00', 4),
       (19907, 19807, 2000000, 'E2E 運転資金', 1.000000, date '2026-08-03', 2, 'MONTHLY', 'EQUAL_INSTALLMENT', 'EXECUTED', timestamp '2026-08-03 10:00:00', 4),
       (19908, 19807, 1000000, 'E2E 運転資金', 1.000000, date '2026-08-04', 1, 'MONTHLY', 'BULLET_PAYMENT', 'EXECUTED', timestamp '2026-08-04 10:00:00', 4),
       (19909, 19808, 2000001, 'E2E 運転資金', 1.000000, date '2026-06-03', 3, 'MONTHLY', 'EQUAL_INSTALLMENT', 'EXECUTED', timestamp '2026-06-03 10:00:00', 4),
       (19910, 19809, 4000000, 'E2E 運転資金', 1.000000, date '2026-08-03', 4, 'MONTHLY', 'EQUAL_INSTALLMENT', 'EXECUTED', timestamp '2026-08-03 10:00:00', 4);

-- 返済予定表の行(* は入金を記録済み)
insert into loan.repayment_schedule_item (id, drawdown_id, installment_no, due_date, principal, interest)
values (19941, 19901, 1, date '2026-11-05', 20000000, 1000001),
       (19942, 19901, 2, date '2026-12-07', 60000000, 50000),
       (19943, 19902, 1, date '2026-11-05', 1000000, 1000),
       (19944, 19903, 1, date '2026-12-04', 0, 400),
       (19945, 19903, 2, date '2027-01-05', 500000, 400),
       (19946, 19904, 1, date '2026-11-05', 1000000, 1000),
       (19947, 19905, 1, date '2026-11-05', 500000, 1000),
       (19948, 19905, 2, date '2026-12-07', 500000, 500),
       (19949, 19906, 1, date '2026-11-05', 500000, 1000),
       (19950, 19906, 2, date '2026-12-07', 500000, 500),
       (19951, 19907, 1, date '2026-09-03', 1000000, 2000),
       (19952, 19907, 2, date '2026-10-05', 1000000, 1000),
       (19953, 19908, 1, date '2026-09-04', 1000000, 1500),
       (19954, 19909, 1, date '2026-07-03', 1000000, 500), -- *
       (19955, 19909, 2, date '2026-08-03', 500000, 300), -- *
       (19956, 19909, 3, date '2026-09-03', 500001, 100),
       (19957, 19910, 1, date '2026-09-03', 1000000, 3000), -- *
       (19958, 19910, 2, date '2026-10-05', 1000000, 2000),
       (19959, 19910, 3, date '2026-11-04', 1000000, 1500),
       (19960, 19910, 4, date '2026-12-03', 1000000, 1000);

-- 記録済みの入金と配分
insert into loan.repayment (id, loan_id, schedule_item_id, received_on, principal, interest, recorded_by, recorded_at)
values (19981, 19858, 19954, date '2026-07-03', 1000000, 500, 19601, timestamp '2026-07-03 15:00:00'),
       (19982, 19858, 19955, date '2026-08-03', 500000, 300, 19601, timestamp '2026-08-03 15:00:00'),
       (19983, 19859, 19957, date '2026-09-03', 1000000, 3000, 19601, timestamp '2026-09-03 15:00:00');
insert into loan.repayment_distribution (repayment_id, organization_id, principal, interest)
values (19981, 19502, 600000, 300),
       (19981, 19503, 400000, 200),
       (19982, 19502, 300000, 180),
       (19982, 19503, 200000, 120),
       (19983, 19502, 600000, 1800),
       (19983, 19503, 400000, 1200);
