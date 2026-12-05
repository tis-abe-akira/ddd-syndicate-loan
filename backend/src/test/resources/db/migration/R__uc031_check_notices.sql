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
