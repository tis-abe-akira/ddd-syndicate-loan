-- UC-025 稟議に合議する、UC-026 稟議を承認する: API テストのテストデータ。id は 6000 番台に固定する。

insert into organization.organization (id, name, kind, created_at)
values (6001, 'UC025 銀行', 'FINANCIAL_INSTITUTION', timestamp '2026-01-05 09:00:00'),
       (6002, 'UC025 他行', 'FINANCIAL_INSTITUTION', timestamp '2026-01-05 09:00:00'),
       (6003, 'UC025 借り手', 'BORROWER', timestamp '2026-01-05 09:00:00'),
       (6004, 'UC025 出資者', 'FINANCIAL_INSTITUTION', timestamp '2026-01-05 09:00:00');

insert into organization.app_user (id, organization_id, name, email, active)
values (6101, 6001, '起案者', 'drafter@uc025.example.com', true),
       (6102, 6001, '合議 A', 'consult.a@uc025.example.com', true),
       (6103, 6001, '合議 B', 'consult.b@uc025.example.com', true),
       (6104, 6001, '承認 1段目', 'main1@uc025.example.com', true),
       (6105, 6001, '承認 2段目', 'main2@uc025.example.com', true),
       (6106, 6001, '報告先', 'report@uc025.example.com', true),
       (6107, 6001, '組織管理者', 'admin@uc025.example.com', true),
       (6108, 6001, '関わりのない担当', 'outsider@uc025.example.com', true),
       (6110, 6002, '他行の利用者', 'other@uc025.example.com', true),
       (6111, 6004, '出資者の担当者', 'investor@uc025.example.com', true);
insert into organization.user_role (user_id, role)
values (6101, 'BUSINESS_USER'), (6102, 'BUSINESS_USER'), (6103, 'BUSINESS_USER'), (6104, 'BUSINESS_USER'),
       (6105, 'BUSINESS_USER'), (6106, 'BUSINESS_USER'), (6107, 'ORG_ADMIN'), (6108, 'BUSINESS_USER'), (6110, 'BUSINESS_USER'),
       (6111, 'BUSINESS_USER');

insert into workflow.approval_request (id, organization_id, subject_type, subject_ref, title, body, drafter_id,
                                       status, round, submitted_at, decided_at, version)
values (6201, 6001, 'UC025_TYPE', 'deal:1', '合議中の稟議', '本文', 6101, 'IN_CONSULTATION', 1,
        timestamp '2026-11-30 10:00:00', null, 0),
       (6202, 6001, 'UC025_TYPE', 'deal:2', '承認中の稟議', null, 6101, 'IN_APPROVAL', 1,
        timestamp '2026-11-30 10:00:00', null, 1),
       (6203, 6001, 'UC025_TYPE', 'deal:3', '承認済の稟議', null, 6101, 'APPROVED', 1,
        timestamp '2026-11-30 10:00:00', timestamp '2026-11-30 12:00:00', 2),
       (6204, 6002, 'UC025_TYPE', 'deal:4', '他行の稟議', null, 6110, 'IN_APPROVAL', 1,
        timestamp '2026-11-30 10:00:00', null, 0),
       (6205, 6001, 'FACILITY_FORMATION', 'facility:6601', 'ファシリティ組成', null, 6101, 'IN_APPROVAL', 1,
        timestamp '2026-11-30 10:00:00', null, 0),
       (6206, 6001, 'FACILITY_FORMATION', 'facility:6602', '稟議にかかっていないファシリティ', null, 6101,
        'IN_APPROVAL', 1, timestamp '2026-11-30 10:00:00', null, 0),
       (6207, 6001, 'FACILITY_FORMATION', 'facility:6603', '合議中の組成の稟議', null, 6101, 'IN_CONSULTATION',
        1, timestamp '2026-11-30 10:00:00', null, 0),
       (6208, 6001, 'FACILITY_FORMATION', 'facility:6604', '合議中の組成の稟議(否決)', null, 6101,
        'IN_CONSULTATION', 1, timestamp '2026-11-30 10:00:00', null, 0),
       (6209, 6001, 'UC025_TYPE', 'deal:9', '再申請された合議中の稟議', null, 6101, 'IN_CONSULTATION', 2,
        timestamp '2026-11-30 15:00:00', null, 3),
       (6210, 6001, 'UC025_TYPE', 'deal:10', '再申請された承認中の稟議', null, 6101, 'IN_APPROVAL', 2,
        timestamp '2026-11-30 15:00:00', null, 2),
       (6211, 6001, 'UC025_TYPE', 'deal:11', '再申請で合議からやり直す稟議', null, 6101, 'IN_CONSULTATION', 2,
        timestamp '2026-11-30 15:00:00', null, 2);
insert into workflow.approval_attribute (request_id, name, value)
values (6201, 'amount', 500000000);
insert into workflow.approval_condition (request_id, name, value)
values (6201, 'currency', 'JPY');

-- 6201: 合議 A・B → 承認 1段目 → 承認 2段目、報告先
-- 6202: 合議 A は承認済み、承認 1段目の番
insert into workflow.approval_step (id, request_id, round, kind, step_order, actor_id, auto_assigned, decision,
                                    comment, decided_at)
values (6301, 6201, 1, 'CONSULTATION', null, 6102, true, 'PENDING', null, null),
       (6302, 6201, 1, 'CONSULTATION', null, 6103, true, 'PENDING', null, null),
       (6303, 6201, 1, 'MAIN', 1, 6104, true, 'PENDING', null, null),
       (6304, 6201, 1, 'MAIN', 2, 6105, true, 'PENDING', null, null),
       (6305, 6201, 1, 'REPORT', null, 6106, true, 'PENDING', null, null),
       (6311, 6202, 1, 'CONSULTATION', null, 6102, true, 'APPROVED', '異議なし', timestamp '2026-11-30 11:00:00'),
       (6312, 6202, 1, 'MAIN', 1, 6104, true, 'PENDING', null, null),
       (6313, 6202, 1, 'MAIN', 2, 6105, true, 'PENDING', null, null),
       (6314, 6202, 1, 'REPORT', null, 6106, true, 'PENDING', null, null),
       (6321, 6203, 1, 'MAIN', 1, 6104, true, 'APPROVED', null, timestamp '2026-11-30 12:00:00'),
       (6331, 6204, 1, 'MAIN', 1, 6110, true, 'PENDING', null, null),
       (6341, 6205, 1, 'MAIN', 1, 6104, true, 'PENDING', null, null),
       (6351, 6206, 1, 'MAIN', 1, 6104, true, 'PENDING', null, null),
       (6361, 6207, 1, 'CONSULTATION', null, 6102, true, 'PENDING', null, null),
       (6362, 6207, 1, 'MAIN', 1, 6104, true, 'PENDING', null, null),
       (6371, 6208, 1, 'CONSULTATION', null, 6102, true, 'PENDING', null, null),
       (6372, 6208, 1, 'MAIN', 1, 6104, true, 'PENDING', null, null),
       -- 6209: 回 1 で合議 A が承認し(version 1)、合議 B が差し戻し(version 2)、再申請で回 2 になった(version 3)
       (6381, 6209, 1, 'CONSULTATION', null, 6102, true, 'APPROVED', null, timestamp '2026-11-30 11:00:00'),
       (6382, 6209, 1, 'CONSULTATION', null, 6103, true, 'SENT_BACK', '直してください',
        timestamp '2026-11-30 12:00:00'),
       (6383, 6209, 1, 'MAIN', 1, 6104, true, 'SKIPPED', null, null),
       (6384, 6209, 2, 'CONSULTATION', null, 6103, true, 'PENDING', null, null),
       (6385, 6209, 2, 'MAIN', 1, 6104, true, 'PENDING', null, null),
       -- 6210: 回 1 で承認 2段目が差し戻し(version 1)、再申請で回 2 になった(version 2)
       (6391, 6210, 1, 'MAIN', 1, 6105, true, 'SENT_BACK', '直してください', timestamp '2026-11-30 12:00:00'),
       (6392, 6210, 2, 'MAIN', 1, 6105, true, 'PENDING', null, null),
       -- 6211: 回 1 で承認 2段目が差し戻し(version 1)、再申請で合議のある回 2 になった(version 2)
       (6393, 6211, 1, 'MAIN', 1, 6105, true, 'SENT_BACK', '直してください', timestamp '2026-11-30 12:00:00'),
       (6394, 6211, 2, 'CONSULTATION', null, 6103, true, 'PENDING', null, null),
       (6395, 6211, 2, 'MAIN', 1, 6105, true, 'PENDING', null, null);

-- 組成の稟議の対象: 6501(組成中)のファシリティ 6601 は稟議 6205 にかかっている。
-- 6502(組成中)のファシリティ 6602 は、稟議 6206 にかかっていない(UC-026 A8)。
-- 6503・6504(組成中)のファシリティ 6603・6604 は、合議中の稟議 6207・6208 にかかっている(UC-025 BR-008)。
insert into syndicate.deal (id, borrower_organization_id, lead_organization_id, purpose, requested_amount,
                            currency, requested_term_months, requested_repayment_method, status, applied_by,
                            applied_at)
values (6501, 6003, 6001, '設備投資', 300000000, 'JPY', 60, 'EQUAL_INSTALLMENT', 'FORMING', 6101,
        timestamp '2026-09-01 10:00:00'),
       (6502, 6003, 6001, '運転資金', 100000000, 'JPY', 36, 'BULLET_PAYMENT', 'FORMING', 6101,
        timestamp '2026-09-01 10:00:00'),
       (6503, 6003, 6001, '設備投資', 100000000, 'JPY', 36, 'BULLET_PAYMENT', 'FORMING', 6101,
        timestamp '2026-09-01 10:00:00'),
       (6504, 6003, 6001, '設備投資', 100000000, 'JPY', 36, 'BULLET_PAYMENT', 'FORMING', 6101,
        timestamp '2026-09-01 10:00:00');
insert into syndicate.deal_participant (id, deal_id, organization_id, role, status, commitment_amount)
values (6401, 6501, 6004, 'INVESTOR', 'ACCEPTED', 200000000);
insert into facility.facility (id, deal_id, commitment_amount, currency, start_date, end_date, status,
                               approval_request_id, version)
values (6601, 6501, 300000000, 'JPY', date '2027-04-01', date '2028-03-31', 'DRAFT', 6205, 1),
       (6602, 6502, 100000000, 'JPY', date '2027-04-01', date '2028-03-31', 'DRAFT', null, 0),
       (6603, 6503, 100000000, 'JPY', date '2027-04-01', date '2028-03-31', 'DRAFT', 6207, 1),
       (6604, 6504, 100000000, 'JPY', date '2027-04-01', date '2028-03-31', 'DRAFT', 6208, 1);
insert into facility.facility_share (facility_id, organization_id, amount)
values (6601, 6001, 100000000),
       (6601, 6004, 200000000),
       (6602, 6001, 100000000),
       (6603, 6001, 100000000),
       (6604, 6001, 100000000);

-- UC-026 の E2E テスト(frontend/e2e/UC-026-稟議を承認する.spec.ts)のテストデータ。
-- テストごとに稟議と利用者を分け、どの順でも、並行に動いても、互いに影響しないようにする。
-- 判断は取り消せないので、E2E は実行のたびに新しいデータベースで動く(frontend/playwright.config.ts)。
-- お知らせは入れない(API テストがお知らせの全件を数えるため)。
insert into organization.organization (id, name, kind, created_at)
values (6005, 'UC026 E2E 銀行', 'FINANCIAL_INSTITUTION', timestamp '2026-01-05 09:00:00'),
       (6006, 'UC026 E2E 他行', 'FINANCIAL_INSTITUTION', timestamp '2026-01-05 09:00:00');

insert into organization.app_user (id, organization_id, name, email, active)
values (6121, 6005, 'E2E 起案者', 'drafter@uc026-e2e.example.com', true),
       (6122, 6005, 'E2E 次段 合議先', 'next.consult@uc026-e2e.example.com', true),
       (6123, 6005, 'E2E 次段 承認 1段目', 'next.main1@uc026-e2e.example.com', true),
       (6124, 6005, 'E2E 次段 承認 2段目', 'next.main2@uc026-e2e.example.com', true),
       (6125, 6005, 'E2E 最終 起案者', 'final.drafter@uc026-e2e.example.com', true),
       (6126, 6005, 'E2E 最終 承認 1段目', 'final.main1@uc026-e2e.example.com', true),
       (6127, 6005, 'E2E 最終 承認 2段目', 'final.main2@uc026-e2e.example.com', true),
       (6128, 6005, 'E2E 最終 報告先 A', 'final.report.a@uc026-e2e.example.com', true),
       (6129, 6005, 'E2E 最終 報告先 B', 'final.report.b@uc026-e2e.example.com', true),
       (6130, 6005, 'E2E A1 承認者', 'a1.main1@uc026-e2e.example.com', true),
       (6131, 6005, 'E2E A1 関わりのない担当', 'a1.outsider@uc026-e2e.example.com', true),
       (6132, 6006, 'E2E A1 他行の利用者', 'a1.other@uc026-e2e.example.com', true),
       (6133, 6005, 'E2E A2 承認 1段目', 'a2.main1@uc026-e2e.example.com', true),
       (6134, 6005, 'E2E A2 承認 2段目', 'a2.main2@uc026-e2e.example.com', true),
       (6135, 6005, 'E2E A3 起案者', 'a3.drafter@uc026-e2e.example.com', true),
       (6136, 6005, 'E2E A3 承認 1段目', 'a3.main1@uc026-e2e.example.com', true),
       (6137, 6005, 'E2E A3 承認 2段目', 'a3.main2@uc026-e2e.example.com', true),
       (6138, 6005, 'E2E A3 報告先', 'a3.report@uc026-e2e.example.com', true),
       (6139, 6005, 'E2E A4 起案者', 'a4.drafter@uc026-e2e.example.com', true),
       (6140, 6005, 'E2E A4 承認 1段目', 'a4.main1@uc026-e2e.example.com', true),
       (6141, 6005, 'E2E A4 承認 2段目', 'a4.main2@uc026-e2e.example.com', true),
       (6142, 6005, 'E2E A4 報告先', 'a4.report@uc026-e2e.example.com', true),
       (6143, 6005, 'E2E A5 承認者', 'a5.main1@uc026-e2e.example.com', true),
       (6144, 6005, 'E2E A6 承認 1段目', 'a6.main1@uc026-e2e.example.com', true),
       (6145, 6005, 'E2E A6 承認 2段目', 'a6.main2@uc026-e2e.example.com', true),
       (6146, 6005, 'E2E A7 承認者', 'a7.main1@uc026-e2e.example.com', true),
       (6147, 6005, 'E2E A8 承認者', 'a8.main1@uc026-e2e.example.com', true);
insert into organization.user_role (user_id, role)
select id, 'BUSINESS_USER' from organization.app_user where id between 6121 and 6147;

-- 6221: 主シナリオ(最終決裁でない承認)。合議先が承認済み、承認 1段目の番
-- 6222: 主シナリオ(最終決裁の承認)。承認 1段目が承認済み、承認 2段目(最終決裁)の番、報告先が二人
-- 6223: A1。関わりのない担当と他行の利用者には見えない
-- 6224: A2。承認 1段目が判断待ちで、承認 2段目はまだ判断できない
-- 6225・6226: A3・A4。承認 1段目が差し戻す・否決する
-- 6227: A5。6228: A6。6229: A7
-- 6230: A8。組成の稟議だが、ファシリティ 6605 はこの稟議にかかっていない(6206 と同じ)
insert into workflow.approval_request (id, organization_id, subject_type, subject_ref, title, body, drafter_id,
                                       status, round, submitted_at, decided_at, version)
values (6221, 6005, 'UC026_E2E', 'e2e:6221', 'E2E 次の段へ回す稟議', '設備資金の融資を承認してください。', 6121,
        'IN_APPROVAL', 1, timestamp '2026-11-30 10:00:00', null, 1),
       (6222, 6005, 'UC026_E2E', 'e2e:6222', 'E2E 最終決裁で承認する稟議', null, 6125, 'IN_APPROVAL', 1,
        timestamp '2026-11-30 10:00:00', null, 1),
       (6223, 6005, 'UC026_E2E', 'e2e:6223', 'E2E 関わった人だけに見える稟議', null, 6121, 'IN_APPROVAL', 1,
        timestamp '2026-11-30 10:00:00', null, 0),
       (6224, 6005, 'UC026_E2E', 'e2e:6224', 'E2E 前の段が判断待ちの稟議', null, 6121, 'IN_APPROVAL', 1,
        timestamp '2026-11-30 10:00:00', null, 0),
       (6225, 6005, 'UC026_E2E', 'e2e:6225', 'E2E 差し戻す稟議', null, 6135, 'IN_APPROVAL', 1,
        timestamp '2026-11-30 10:00:00', null, 0),
       (6226, 6005, 'UC026_E2E', 'e2e:6226', 'E2E 否決する稟議', null, 6139, 'IN_APPROVAL', 1,
        timestamp '2026-11-30 10:00:00', null, 0),
       (6227, 6005, 'UC026_E2E', 'e2e:6227', 'E2E コメントを忘れる稟議', null, 6121, 'IN_APPROVAL', 1,
        timestamp '2026-11-30 10:00:00', null, 0),
       (6228, 6005, 'UC026_E2E', 'e2e:6228', 'E2E 二つの画面で開く稟議', null, 6121, 'IN_APPROVAL', 1,
        timestamp '2026-11-30 10:00:00', null, 0),
       (6229, 6005, 'UC026_E2E', 'e2e:6229', 'E2E 判断をやめる稟議', null, 6121, 'IN_APPROVAL', 1,
        timestamp '2026-11-30 10:00:00', null, 0),
       (6230, 6005, 'FACILITY_FORMATION', 'facility:6605', 'E2E 業務が処理できない組成の稟議', null, 6121,
        'IN_APPROVAL', 1, timestamp '2026-11-30 10:00:00', null, 0);
insert into workflow.approval_attribute (request_id, name, value)
values (6221, 'amount', 500000000);
insert into workflow.approval_condition (request_id, name, value)
values (6221, 'currency', 'JPY');

insert into workflow.approval_step (id, request_id, round, kind, step_order, actor_id, auto_assigned, decision,
                                    comment, decided_at)
values (6701, 6221, 1, 'CONSULTATION', null, 6122, true, 'APPROVED', '異議なし', timestamp '2026-11-30 11:00:00'),
       (6702, 6221, 1, 'MAIN', 1, 6123, true, 'PENDING', null, null),
       (6703, 6221, 1, 'MAIN', 2, 6124, true, 'PENDING', null, null),
       (6711, 6222, 1, 'MAIN', 1, 6126, true, 'APPROVED', null, timestamp '2026-11-30 11:00:00'),
       (6712, 6222, 1, 'MAIN', 2, 6127, true, 'PENDING', null, null),
       (6713, 6222, 1, 'REPORT', null, 6128, true, 'PENDING', null, null),
       (6714, 6222, 1, 'REPORT', null, 6129, true, 'PENDING', null, null),
       (6721, 6223, 1, 'MAIN', 1, 6130, true, 'PENDING', null, null),
       (6731, 6224, 1, 'MAIN', 1, 6133, true, 'PENDING', null, null),
       (6732, 6224, 1, 'MAIN', 2, 6134, true, 'PENDING', null, null),
       (6741, 6225, 1, 'MAIN', 1, 6136, true, 'PENDING', null, null),
       (6742, 6225, 1, 'MAIN', 2, 6137, true, 'PENDING', null, null),
       (6743, 6225, 1, 'REPORT', null, 6138, true, 'PENDING', null, null),
       (6751, 6226, 1, 'MAIN', 1, 6140, true, 'PENDING', null, null),
       (6752, 6226, 1, 'MAIN', 2, 6141, true, 'PENDING', null, null),
       (6753, 6226, 1, 'REPORT', null, 6142, true, 'PENDING', null, null),
       (6761, 6227, 1, 'MAIN', 1, 6143, true, 'PENDING', null, null),
       (6771, 6228, 1, 'MAIN', 1, 6144, true, 'PENDING', null, null),
       (6772, 6228, 1, 'MAIN', 2, 6145, true, 'PENDING', null, null),
       (6781, 6229, 1, 'MAIN', 1, 6146, true, 'PENDING', null, null),
       (6791, 6230, 1, 'MAIN', 1, 6147, true, 'PENDING', null, null);

-- 6230 の対象: 6505(組成中)のファシリティ 6605 は、稟議 6230 にかかっていない(UC-026 A8)。
insert into syndicate.deal (id, borrower_organization_id, lead_organization_id, purpose, requested_amount,
                            currency, requested_term_months, requested_repayment_method, status, applied_by,
                            applied_at)
values (6505, 6003, 6005, '運転資金', 100000000, 'JPY', 36, 'BULLET_PAYMENT', 'FORMING', 6121,
        timestamp '2026-09-01 10:00:00');
insert into facility.facility (id, deal_id, commitment_amount, currency, start_date, end_date, status,
                               approval_request_id, version)
values (6605, 6505, 100000000, 'JPY', date '2027-04-01', date '2028-03-31', 'DRAFT', null, 0);
insert into facility.facility_share (facility_id, organization_id, amount)
values (6605, 6005, 100000000);

-- UC-025 の E2E テスト(frontend/e2e/UC-025-稟議に合議する.spec.ts)のテストデータ。
-- UC-026 の E2E と同じく、テストごとに稟議と利用者を分け、お知らせは入れない。
-- 起案者 6151 と承認者 6152 は、合議のまま終わる稟議で共有する(どのテストもこの二人としては操作しない)。
insert into organization.organization (id, name, kind, created_at)
values (6007, 'UC025 E2E 銀行', 'FINANCIAL_INSTITUTION', timestamp '2026-01-05 09:00:00'),
       (6008, 'UC025 E2E 他行', 'FINANCIAL_INSTITUTION', timestamp '2026-01-05 09:00:00');

insert into organization.app_user (id, organization_id, name, email, active)
values (6151, 6007, 'E2E 起案者', 'drafter@uc025-e2e.example.com', true),
       (6152, 6007, 'E2E 承認者', 'main1@uc025-e2e.example.com', true),
       (6153, 6007, 'E2E 続行 合議 A', 'continue.consult.a@uc025-e2e.example.com', true),
       (6154, 6007, 'E2E 続行 合議 B', 'continue.consult.b@uc025-e2e.example.com', true),
       (6155, 6007, 'E2E 全員 合議 A', 'all.consult.a@uc025-e2e.example.com', true),
       (6156, 6007, 'E2E 全員 合議 B', 'all.consult.b@uc025-e2e.example.com', true),
       (6157, 6007, 'E2E 全員 承認 1段目', 'all.main1@uc025-e2e.example.com', true),
       (6158, 6007, 'E2E 全員 承認 2段目', 'all.main2@uc025-e2e.example.com', true),
       (6159, 6007, 'E2E A1 合議先', 'a1.consult@uc025-e2e.example.com', true),
       (6160, 6007, 'E2E A1 関わりのない担当', 'a1.outsider@uc025-e2e.example.com', true),
       (6161, 6008, 'E2E A1 他行の利用者', 'a1.other@uc025-e2e.example.com', true),
       (6162, 6007, 'E2E A2 合議 A', 'a2.consult.a@uc025-e2e.example.com', true),
       (6163, 6007, 'E2E A2 合議 B', 'a2.consult.b@uc025-e2e.example.com', true),
       (6164, 6007, 'E2E A3 起案者', 'a3.drafter@uc025-e2e.example.com', true),
       (6165, 6007, 'E2E A3 合議 A', 'a3.consult.a@uc025-e2e.example.com', true),
       (6166, 6007, 'E2E A3 合議 B', 'a3.consult.b@uc025-e2e.example.com', true),
       (6167, 6007, 'E2E A3 承認者', 'a3.main1@uc025-e2e.example.com', true),
       (6168, 6007, 'E2E A3 報告先', 'a3.report@uc025-e2e.example.com', true),
       (6169, 6007, 'E2E A4 起案者', 'a4.drafter@uc025-e2e.example.com', true),
       (6170, 6007, 'E2E A4 合議 A', 'a4.consult.a@uc025-e2e.example.com', true),
       (6171, 6007, 'E2E A4 合議 B', 'a4.consult.b@uc025-e2e.example.com', true),
       (6172, 6007, 'E2E A4 承認者', 'a4.main1@uc025-e2e.example.com', true),
       (6173, 6007, 'E2E A4 報告先', 'a4.report@uc025-e2e.example.com', true),
       (6174, 6007, 'E2E A5 合議先', 'a5.consult@uc025-e2e.example.com', true),
       (6175, 6007, 'E2E A6 合議 A', 'a6.consult.a@uc025-e2e.example.com', true),
       (6176, 6007, 'E2E A6 合議 B', 'a6.consult.b@uc025-e2e.example.com', true),
       (6177, 6007, 'E2E A7 合議先', 'a7.consult@uc025-e2e.example.com', true);
insert into organization.user_role (user_id, role)
select id, 'BUSINESS_USER' from organization.app_user where id between 6151 and 6177;

-- 6241: 主シナリオ(全員はまだ承認していない)。合議 A・B が判断待ち
-- 6242: 主シナリオ(全員が承認する)。合議 A が承認済み、合議 B の番。メイントラックは 2段
-- 6243: A1。関わりのない担当と他行の利用者には見えない
-- 6244: A2。合議 A がすでに承認した
-- 6245・6246: A3・A4。合議 A が差し戻す・否決する。合議 B と承認者は判断待ち、報告先がいる
-- 6247: A5。6248: A6(合議 A が開いた後、合議 B が差し戻す)。6249: A7
insert into workflow.approval_request (id, organization_id, subject_type, subject_ref, title, body, drafter_id,
                                       status, round, submitted_at, decided_at, version)
values (6241, 6007, 'UC025_E2E', 'e2e:6241', 'E2E 合議を続ける稟議', '運転資金の融資に合議してください。', 6151,
        'IN_CONSULTATION', 1, timestamp '2026-11-30 10:00:00', null, 0),
       (6242, 6007, 'UC025_E2E', 'e2e:6242', 'E2E 承認中へ進める稟議', null, 6151, 'IN_CONSULTATION', 1,
        timestamp '2026-11-30 10:00:00', null, 1),
       (6243, 6007, 'UC025_E2E', 'e2e:6243', 'E2E 合議先だけに見える稟議', null, 6151, 'IN_CONSULTATION', 1,
        timestamp '2026-11-30 10:00:00', null, 0),
       (6244, 6007, 'UC025_E2E', 'e2e:6244', 'E2E 合議を済ませた稟議', null, 6151, 'IN_CONSULTATION', 1,
        timestamp '2026-11-30 10:00:00', null, 1),
       (6245, 6007, 'UC025_E2E', 'e2e:6245', 'E2E 合議先が差し戻す稟議', null, 6164, 'IN_CONSULTATION', 1,
        timestamp '2026-11-30 10:00:00', null, 0),
       (6246, 6007, 'UC025_E2E', 'e2e:6246', 'E2E 合議先が否決する稟議', null, 6169, 'IN_CONSULTATION', 1,
        timestamp '2026-11-30 10:00:00', null, 0),
       (6247, 6007, 'UC025_E2E', 'e2e:6247', 'E2E 合議でコメントを忘れる稟議', null, 6151, 'IN_CONSULTATION', 1,
        timestamp '2026-11-30 10:00:00', null, 0),
       (6248, 6007, 'UC025_E2E', 'e2e:6248', 'E2E 合議の間に差し戻される稟議', null, 6151, 'IN_CONSULTATION', 1,
        timestamp '2026-11-30 10:00:00', null, 0),
       (6249, 6007, 'UC025_E2E', 'e2e:6249', 'E2E 合議をやめる稟議', null, 6151, 'IN_CONSULTATION', 1,
        timestamp '2026-11-30 10:00:00', null, 0);
insert into workflow.approval_attribute (request_id, name, value)
values (6241, 'amount', 300000000);
insert into workflow.approval_condition (request_id, name, value)
values (6241, 'currency', 'JPY');

insert into workflow.approval_step (id, request_id, round, kind, step_order, actor_id, auto_assigned, decision,
                                    comment, decided_at)
values (6801, 6241, 1, 'CONSULTATION', null, 6153, true, 'PENDING', null, null),
       (6802, 6241, 1, 'CONSULTATION', null, 6154, true, 'PENDING', null, null),
       (6803, 6241, 1, 'MAIN', 1, 6152, true, 'PENDING', null, null),
       (6811, 6242, 1, 'CONSULTATION', null, 6155, true, 'APPROVED', '異議なし', timestamp '2026-11-30 11:00:00'),
       (6812, 6242, 1, 'CONSULTATION', null, 6156, true, 'PENDING', null, null),
       (6813, 6242, 1, 'MAIN', 1, 6157, true, 'PENDING', null, null),
       (6814, 6242, 1, 'MAIN', 2, 6158, true, 'PENDING', null, null),
       (6821, 6243, 1, 'CONSULTATION', null, 6159, true, 'PENDING', null, null),
       (6822, 6243, 1, 'MAIN', 1, 6152, true, 'PENDING', null, null),
       (6831, 6244, 1, 'CONSULTATION', null, 6162, true, 'APPROVED', null, timestamp '2026-11-30 11:00:00'),
       (6832, 6244, 1, 'CONSULTATION', null, 6163, true, 'PENDING', null, null),
       (6833, 6244, 1, 'MAIN', 1, 6152, true, 'PENDING', null, null),
       (6841, 6245, 1, 'CONSULTATION', null, 6165, true, 'PENDING', null, null),
       (6842, 6245, 1, 'CONSULTATION', null, 6166, true, 'PENDING', null, null),
       (6843, 6245, 1, 'MAIN', 1, 6167, true, 'PENDING', null, null),
       (6844, 6245, 1, 'REPORT', null, 6168, true, 'PENDING', null, null),
       (6851, 6246, 1, 'CONSULTATION', null, 6170, true, 'PENDING', null, null),
       (6852, 6246, 1, 'CONSULTATION', null, 6171, true, 'PENDING', null, null),
       (6853, 6246, 1, 'MAIN', 1, 6172, true, 'PENDING', null, null),
       (6854, 6246, 1, 'REPORT', null, 6173, true, 'PENDING', null, null),
       (6861, 6247, 1, 'CONSULTATION', null, 6174, true, 'PENDING', null, null),
       (6862, 6247, 1, 'MAIN', 1, 6152, true, 'PENDING', null, null),
       (6871, 6248, 1, 'CONSULTATION', null, 6175, true, 'PENDING', null, null),
       (6872, 6248, 1, 'CONSULTATION', null, 6176, true, 'PENDING', null, null),
       (6873, 6248, 1, 'MAIN', 1, 6152, true, 'PENDING', null, null),
       (6881, 6249, 1, 'CONSULTATION', null, 6177, true, 'PENDING', null, null),
       (6882, 6249, 1, 'MAIN', 1, 6152, true, 'PENDING', null, null);
