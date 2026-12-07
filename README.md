# ddd-syndicate-loan

(ダミー) シンジケートローンをドメイン駆動設計(DDD)で実装するプロジェクトです。

この README は仮のものです。後ほど更新します。

---

## 【暫定】バックエンドのユースケースと進捗(2026-12-06 時点、あとで消す)

たまにしか作業しないので、どこまで進んだかを思い出すためのメモです。正は各ユースケース仕様の `**Status:**` 行(`docs/use_cases/`)と GitHub Issue で、このメモは手で更新します。

**仕様**の列は、仕様ファイルの Status(aiup の Draft → Reviewed → Approved → Implemented → Tested → Done)。「—」は仕様ファイルがまだないもの。

| UC | ユースケース | 仕様 | 実装 | テスト | メモ |
|---|---|---|---|---|---|
| UC-001 | 利用組織を登録する | Reviewed | テーブルだけ | — | |
| UC-002 | 祝日を保守する | Reviewed | — | — | |
| UC-003 | 利用者とロールを管理する | — | — | — | |
| UC-004 | 職位を設定する | — | — | — | |
| UC-005 | 承認経路の規則を設定する | — | — | — | 規則はテストデータと開発用の初期データで入れている |
| UC-006 | ログインする | — | 仮(開発用の `X-Acting-User` ヘッダー) | — | #7、#28 |
| UC-007 | 融資を申し込む | — | — | — | |
| UC-008 | 残高と返済予定表を照会する | — | — | — | |
| UC-009 | 借り手を審査する | — | — | — | |
| UC-010 | 出資者を審査する | — | — | — | |
| UC-011 | 開示情報を作る | — | — | — | |
| UC-012 | シンジケートへの参加を呼びかける | — | — | — | |
| UC-013 | 開示情報を閲覧する | — | — | — | |
| UC-014 | 参加を回答する | — | — | — | |
| UC-015 | ファシリティを組成する | Approved | ほぼ済(組成、組成の稟議の起案・再申請・再起案、稟議の結果の反映) | API | credit_score(UC-009)と、取下げ・謝絶(UC-036・037)が未。#31 |
| UC-016 | ドローダウンを依頼する | **Tested** | 済(API・画面) | API・画面・E2E | 基準金利は開発用のモック(ADR-005) |
| UC-017 | ドローダウンへの拠出を回答する | **Tested** | 済(API・画面、回答の稟議の起案と結果の反映) | API・画面・E2E | credit_score は渡さない(#91、#14) |
| UC-018 | ドローダウンを実行する | Approved | 済(API・画面、実行・取り消し・依頼額の指定し直し) | API・画面・E2E | 依頼中のドローダウン(UC-016 A2)と、回答がそろったお知らせ(UC-017 BR-003)から入る。`/use-case-coverage UC-018` 待ち |
| UC-019 | 返済の入金を記録する | Approved | — | — | |
| UC-020 | 手数料の入金を記録する | — | — | — | |
| UC-021 | 遅延を一覧する | — | — | — | |
| UC-022 | 取引履歴を照会する | — | — | — | |
| UC-023 | 持分と配分を照会する | — | — | — | |
| UC-024 | 稟議を起案する | **Tested** | 済(公開 API) | サービス | |
| UC-025 | 稟議に合議する | **Tested** | 済(REST) | API |  |
| UC-026 | 稟議を承認する | **Tested** | 済(REST) | API |  |
| UC-027 | 稟議の報告を確認する | **Tested** | 済(REST。画面はまだ) | API | |
| UC-028 | 差し戻された稟議を再申請する | **Tested** | 済(公開 API) | サービス |  |
| UC-029 | 否決された稟議を再起案する | **Tested** | 済(公開 API) | サービス |  |
| UC-030 | 稟議を照会する | **Tested** | 済(REST。画面はまだ) | API | |
| UC-031 | お知らせを確認する | **Tested** | 済(REST。画面はまだ) | API | |
| UC-032 | 会計向け CSV をダウンロードする | — | — | — | |
| UC-033 | 引落依頼データを作る | — | — | — | |
| UC-034 | 分配振込依頼データを作る | — | — | — | |
| UC-035 | 振替依頼データをダウンロードする | — | — | — | |
| UC-036 | 融資案件を謝絶する | — | — | — | |
| UC-037 | 申し込みを取り下げる | — | — | — | |

### 次にやること(候補)

1. 稟議の画面(`/approvals`、`/notices`)はできた。再申請・再起案(UC-028/029)は `**Layers:** Service` で、業務が呼ぶので画面を持たない。
2. CI(`.github/workflows/ci.yml`)はバックエンド・フロントエンド・E2E を走らせる。E2E は `cd frontend && npm run e2e`(Docker と JDK 25 が要る)。
3. UC-016 ドローダウンを依頼する は Tested。UC-017 ドローダウンへの拠出を回答する も Tested(拠出の依頼の一覧 `/contributions` から入る)。UC-018 ドローダウンを実行する は実装とテストまで済んだ(`/drawdowns/{id}/execution`、Status は Approved のまま)。次は `/use-case-coverage UC-018` と UC-019。

### 進め方の覚え書き

- aiup の順番: `/use-case-spec` → `/spec-review` → Approved → `/use-case-implement` → `/use-case-test` → `/use-case-coverage` → Tested。詳しくは [docs/guides/aiup-workflow.md](docs/guides/aiup-workflow.md)。
- 仕様の未決事項は、GitHub Issue のタイトルに `[要確認]` を付けて管理する(AGENTS.md)。
- テスト: `cd backend && ./mvnw test`(Docker が要る)。開発用の起動: `docker compose up -d` のあと `cd backend && ./mvnw spring-boot:run`(ポート 18080、PostgreSQL は 55432)。
