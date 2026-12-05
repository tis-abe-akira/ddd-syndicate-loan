-- UC-027 稟議の報告を確認する: API テストのテストデータ。id は 2700 番台に固定する。
-- お知らせは入れない(他のテストがお知らせの全件を数えるため)。要るテストが自分で入れる。

insert into organization.organization (id, name, kind, created_at)
values (2701, 'UC027 銀行', 'FINANCIAL_INSTITUTION', timestamp '2026-01-05 09:00:00'),
       (2702, 'UC027 他行', 'FINANCIAL_INSTITUTION', timestamp '2026-01-05 09:00:00'),
       (2709, 'UC027 運営 SPC', 'OPERATOR', timestamp '2026-01-05 09:00:00');
insert into organization.position (id, organization_id, name, rank)
values (2761, 2701, '部長', 3);
insert into organization.app_user (id, organization_id, name, email, position_id, active)
values (2711, 2701, '起案者', 'drafter@uc027.example.com', null, true),
       (2712, 2701, '最終決裁者', 'approver@uc027.example.com', 2761, true),
       (2713, 2701, '報告先', 'report@uc027.example.com', null, true),
       (2714, 2701, 'もう一人の報告先', 'report2@uc027.example.com', null, true),
       (2715, 2701, '前の回の報告先', 'former@uc027.example.com', null, true),
       (2716, 2701, '関わりのない担当', 'outsider@uc027.example.com', null, true),
       (2720, 2702, '他行の報告先', 'other@uc027.example.com', null, true),
       (2790, 2709, '運用管理者', 'ops@uc027.example.com', null, true);
insert into organization.user_role (user_id, role)
values (2711, 'BUSINESS_USER'), (2712, 'BUSINESS_USER'), (2713, 'BUSINESS_USER'), (2714, 'BUSINESS_USER'),
       (2715, 'BUSINESS_USER'), (2716, 'BUSINESS_USER'), (2720, 'BUSINESS_USER'), (2790, 'OPERATIONS_ADMIN');

-- 2721: 承認済(報告先 2713 と 2714)。2722: 回 1 で差し戻し(報告先 2715 は報告されず)、回 2 で承認済(報告先 2713)。
-- 2723: 承認中(報告先 2713 はまだ報告されていない)。2724: 他行の承認済の稟議
insert into workflow.approval_request (id, organization_id, subject_type, subject_ref, title, body, drafter_id,
                                       redrafted_from_id, status, round, submitted_at, decided_at, version)
values (2721, 2701, 'UC027_TYPE', 'deal:1', '承認済の稟議', '本文です', 2711, null, 'APPROVED', 1,
        timestamp '2026-11-20 10:00:00', timestamp '2026-11-21 15:00:00', 2),
       (2722, 2701, 'UC027_TYPE', 'deal:2', '再申請して承認された稟議', null, 2711, null, 'APPROVED', 2,
        timestamp '2026-11-25 10:00:00', timestamp '2026-11-26 15:00:00', 3),
       (2723, 2701, 'UC027_TYPE', 'deal:3', '承認中の稟議', null, 2711, null, 'IN_APPROVAL', 1,
        timestamp '2026-11-28 10:00:00', null, 0),
       (2724, 2702, 'UC027_TYPE', 'deal:4', '他行の稟議', null, 2720, null, 'APPROVED', 1,
        timestamp '2026-11-20 10:00:00', timestamp '2026-11-21 15:00:00', 1);
insert into workflow.approval_attribute (request_id, name, value)
values (2721, 'amount', 300000000);
insert into workflow.approval_condition (request_id, name, value)
values (2721, 'currency', 'JPY');
insert into workflow.approval_step (id, request_id, round, kind, step_order, position_id, actor_id, auto_assigned,
                                    decision, comment, decided_at)
values (2731, 2721, 1, 'MAIN', 1, 2761, 2712, true, 'APPROVED', '承認します', timestamp '2026-11-21 15:00:00'),
       (2732, 2721, 1, 'REPORT', null, null, 2713, true, 'NOTIFIED', null, timestamp '2026-11-21 15:00:00'),
       (2733, 2721, 1, 'REPORT', null, null, 2714, true, 'NOTIFIED', null, timestamp '2026-11-21 15:00:00'),
       (2741, 2722, 1, 'MAIN', 1, 2761, 2712, true, 'SENT_BACK', '直してください', timestamp '2026-11-23 12:00:00'),
       (2742, 2722, 1, 'REPORT', null, null, 2715, true, 'PENDING', null, null),
       (2743, 2722, 2, 'MAIN', 1, 2761, 2712, true, 'APPROVED', null, timestamp '2026-11-26 15:00:00'),
       (2744, 2722, 2, 'REPORT', null, null, 2713, true, 'NOTIFIED', null, timestamp '2026-11-26 15:00:00'),
       (2751, 2723, 1, 'MAIN', 1, 2761, 2712, true, 'PENDING', null, null),
       (2752, 2723, 1, 'REPORT', null, null, 2713, true, 'PENDING', null, null),
       (2755, 2724, 1, 'MAIN', 1, null, 2720, true, 'APPROVED', null, timestamp '2026-11-21 15:00:00'),
       (2756, 2724, 1, 'REPORT', null, null, 2720, true, 'NOTIFIED', null, timestamp '2026-11-21 15:00:00');

-- UC-027 の E2E テスト(frontend/e2e/UC-027-稟議の報告を確認する.spec.ts)のテストデータ。
-- テストごとに稟議と報告先を分け、どの順でも、並行に動いても、互いに影響しないようにする。
-- 報告のお知らせは入れない(上と同じ)。主シナリオでは、E2E が最終決裁を画面で承認してお知らせを届ける。
-- id は、利用者 2762〜2772、稟議 2725〜2730、段 2773〜2784。
insert into organization.organization (id, name, kind, created_at)
values (2703, 'UC027 E2E 銀行', 'FINANCIAL_INSTITUTION', timestamp '2026-01-05 09:00:00'),
       (2704, 'UC027 E2E 他行', 'FINANCIAL_INSTITUTION', timestamp '2026-01-05 09:00:00');
insert into organization.app_user (id, organization_id, name, email, active)
values (2762, 2703, 'E2E 起案者', 'drafter@uc027-e2e.example.com', true),
       (2763, 2703, 'E2E 最終決裁者', 'final.approver@uc027-e2e.example.com', true),
       (2764, 2703, 'E2E 主 報告先', 'main.report@uc027-e2e.example.com', true),
       (2765, 2703, 'E2E A1 報告先', 'a1.report@uc027-e2e.example.com', true),
       (2766, 2703, 'E2E A1 関わりのない担当', 'a1.outsider@uc027-e2e.example.com', true),
       (2767, 2704, 'E2E A1 他行の利用者', 'a1.other@uc027-e2e.example.com', true),
       (2768, 2703, 'E2E A2 報告先', 'a2.report@uc027-e2e.example.com', true),
       (2769, 2703, 'E2E A3 報告先', 'a3.report@uc027-e2e.example.com', true),
       (2770, 2703, 'E2E A4 報告先', 'a4.report@uc027-e2e.example.com', true),
       (2771, 2703, 'E2E A5 報告先', 'a5.report@uc027-e2e.example.com', true),
       (2772, 2703, 'E2E 承認者', 'approver@uc027-e2e.example.com', true);
insert into organization.user_role (user_id, role)
select id, 'BUSINESS_USER' from organization.app_user where id between 2762 and 2772;

-- 2725: 主シナリオ。最終決裁者が判断待ち(E2E が承認する)。2726: A1。2727: A2(まだ承認中)。
-- 2728: A3(確認済み)。2729: A4。2730: A5
insert into workflow.approval_request (id, organization_id, subject_type, subject_ref, title, body, drafter_id,
                                       redrafted_from_id, status, round, submitted_at, decided_at, version)
values (2725, 2703, 'UC027_E2E', 'e2e:2725', 'E2E 最終決裁を待つ稟議', '設備資金の融資を承認してください。', 2762,
        null, 'IN_APPROVAL', 1, timestamp '2026-11-20 10:00:00', null, 0),
       (2726, 2703, 'UC027_E2E', 'e2e:2726', 'E2E 関わった人だけに見える報告', null, 2762, null, 'APPROVED', 1,
        timestamp '2026-11-20 10:00:00', timestamp '2026-11-21 15:00:00', 2),
       (2727, 2703, 'UC027_E2E', 'e2e:2727', 'E2E まだ承認されていない稟議', null, 2762, null, 'IN_APPROVAL', 1,
        timestamp '2026-11-20 10:00:00', null, 0),
       (2728, 2703, 'UC027_E2E', 'e2e:2728', 'E2E 確認済みの報告', null, 2762, null, 'APPROVED', 1,
        timestamp '2026-11-20 10:00:00', timestamp '2026-11-21 15:00:00', 2),
       (2729, 2703, 'UC027_E2E', 'e2e:2729', 'E2E 読むだけの報告', null, 2762, null, 'APPROVED', 1,
        timestamp '2026-11-20 10:00:00', timestamp '2026-11-21 15:00:00', 2),
       (2730, 2703, 'UC027_E2E', 'e2e:2730', 'E2E 二つの画面で確認する報告', null, 2762, null, 'APPROVED', 1,
        timestamp '2026-11-20 10:00:00', timestamp '2026-11-21 15:00:00', 2);
insert into workflow.approval_attribute (request_id, name, value)
values (2725, 'amount', 300000000);
insert into workflow.approval_condition (request_id, name, value)
values (2725, 'currency', 'JPY');
insert into workflow.approval_step (id, request_id, round, kind, step_order, position_id, actor_id, auto_assigned,
                                    decision, comment, decided_at, confirmed_at)
values (2773, 2725, 1, 'MAIN', 1, null, 2763, true, 'PENDING', null, null, null),
       (2774, 2725, 1, 'REPORT', null, null, 2764, true, 'PENDING', null, null, null),
       (2775, 2726, 1, 'MAIN', 1, null, 2772, true, 'APPROVED', null, timestamp '2026-11-21 15:00:00', null),
       (2776, 2726, 1, 'REPORT', null, null, 2765, true, 'NOTIFIED', null, timestamp '2026-11-21 15:00:00', null),
       (2777, 2727, 1, 'MAIN', 1, null, 2772, true, 'PENDING', null, null, null),
       (2778, 2727, 1, 'REPORT', null, null, 2768, true, 'PENDING', null, null, null),
       (2779, 2728, 1, 'MAIN', 1, null, 2772, true, 'APPROVED', null, timestamp '2026-11-21 15:00:00', null),
       (2780, 2728, 1, 'REPORT', null, null, 2769, true, 'NOTIFIED', null, timestamp '2026-11-21 15:00:00',
        timestamp '2026-11-22 09:30:00'),
       (2781, 2729, 1, 'MAIN', 1, null, 2772, true, 'APPROVED', null, timestamp '2026-11-21 15:00:00', null),
       (2782, 2729, 1, 'REPORT', null, null, 2770, true, 'NOTIFIED', null, timestamp '2026-11-21 15:00:00', null),
       (2783, 2730, 1, 'MAIN', 1, null, 2772, true, 'APPROVED', null, timestamp '2026-11-21 15:00:00', null),
       (2784, 2730, 1, 'REPORT', null, null, 2771, true, 'NOTIFIED', null, timestamp '2026-11-21 15:00:00', null);
