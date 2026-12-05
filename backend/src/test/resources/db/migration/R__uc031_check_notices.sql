-- UC-031 お知らせを確認する: API テストのテストデータ。id は 2000 番台に固定する。
-- お知らせは入れない(他のテストがお知らせの全件を数えるため)。各テストが自分で入れる。

insert into organization.organization (id, name, kind, created_at)
values (2001, 'UC031 銀行', 'FINANCIAL_INSTITUTION', timestamp '2026-01-05 09:00:00');
insert into organization.app_user (id, organization_id, name, email, active)
values (2101, 2001, '利用者', 'user@uc031.example.com', true),
       (2102, 2001, '同じ銀行の別の利用者', 'colleague@uc031.example.com', true),
       (2103, 2001, '組織管理者', 'admin@uc031.example.com', true);
insert into organization.user_role (user_id, role)
values (2101, 'BUSINESS_USER'), (2102, 'BUSINESS_USER'), (2103, 'ORG_ADMIN');

-- UC-031 の E2E テスト(frontend/e2e/UC-031-お知らせを確認する.spec.ts)のテストデータ。
-- お知らせは入れない(上と同じ)。E2E では、承認者が稟議を画面で差し戻すか否決して、起案者にお知らせを届ける
-- (UC-026 A3・A4)。テストごとに起案者(お知らせを受ける利用者)と承認者と稟議を分ける。
insert into organization.organization (id, name, kind, created_at)
values (2002, 'UC031 E2E 銀行', 'FINANCIAL_INSTITUTION', timestamp '2026-01-05 09:00:00');
insert into organization.app_user (id, organization_id, name, email, active)
values (2111, 2002, 'E2E 主 利用者', 'main.user@uc031-e2e.example.com', true),
       (2112, 2002, 'E2E 主 承認者', 'main.approver@uc031-e2e.example.com', true),
       (2113, 2002, 'E2E A1 利用者', 'a1.user@uc031-e2e.example.com', true),
       (2114, 2002, 'E2E A2 利用者', 'a2.user@uc031-e2e.example.com', true),
       (2115, 2002, 'E2E A2 承認者', 'a2.approver@uc031-e2e.example.com', true),
       (2116, 2002, 'E2E A4 利用者', 'a4.user@uc031-e2e.example.com', true),
       (2117, 2002, 'E2E A4 承認者', 'a4.approver@uc031-e2e.example.com', true),
       (2118, 2002, 'E2E A5 利用者', 'a5.user@uc031-e2e.example.com', true),
       (2119, 2002, 'E2E A5 承認者', 'a5.approver@uc031-e2e.example.com', true);
insert into organization.user_role (user_id, role)
select id, 'BUSINESS_USER' from organization.app_user where id between 2111 and 2119;

insert into workflow.approval_request (id, organization_id, subject_type, subject_ref, title, body, drafter_id,
                                       status, round, submitted_at, decided_at, version)
values (2201, 2002, 'UC031_E2E', 'e2e:2201', 'E2E 先に差し戻される稟議', null, 2111, 'IN_APPROVAL', 1,
        timestamp '2026-11-30 10:00:00', null, 0),
       (2202, 2002, 'UC031_E2E', 'e2e:2202', 'E2E 後で否決される稟議', null, 2111, 'IN_APPROVAL', 1,
        timestamp '2026-11-30 10:00:00', null, 0),
       (2203, 2002, 'UC031_E2E', 'e2e:2203', 'E2E まとめて既読にする稟議 1', null, 2114, 'IN_APPROVAL', 1,
        timestamp '2026-11-30 10:00:00', null, 0),
       (2204, 2002, 'UC031_E2E', 'e2e:2204', 'E2E まとめて既読にする稟議 2', null, 2114, 'IN_APPROVAL', 1,
        timestamp '2026-11-30 10:00:00', null, 0),
       (2205, 2002, 'UC031_E2E', 'e2e:2205', 'E2E 二度開くお知らせの稟議', null, 2116, 'IN_APPROVAL', 1,
        timestamp '2026-11-30 10:00:00', null, 0),
       (2206, 2002, 'UC031_E2E', 'e2e:2206', 'E2E お知らせから移る稟議', null, 2118, 'IN_APPROVAL', 1,
        timestamp '2026-11-30 10:00:00', null, 0);
insert into workflow.approval_step (id, request_id, round, kind, step_order, actor_id, auto_assigned, decision,
                                    comment, decided_at)
values (2301, 2201, 1, 'MAIN', 1, 2112, true, 'PENDING', null, null),
       (2302, 2202, 1, 'MAIN', 1, 2112, true, 'PENDING', null, null),
       (2303, 2203, 1, 'MAIN', 1, 2115, true, 'PENDING', null, null),
       (2304, 2204, 1, 'MAIN', 1, 2115, true, 'PENDING', null, null),
       (2305, 2205, 1, 'MAIN', 1, 2117, true, 'PENDING', null, null),
       (2306, 2206, 1, 'MAIN', 1, 2119, true, 'PENDING', null, null);
