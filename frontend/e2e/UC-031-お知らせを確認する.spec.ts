// UC-031 お知らせを確認する (docs/use_cases/UC-031-お知らせを確認する.md): what the user sees in the browser.
// The business rules themselves are tested in the API layer (UC031CheckNoticesApiTest).
//
// Test data: backend/src/test/resources/db/migration/R__uc031_check_notices.sql, organization 'UC031 E2E 銀行'.
// Notices cannot be test data (the API tests count every notice), so a test that needs notices first has an
// approver send back or reject requests in the browser, which notifies the drafter (UC-026 A3, A4). Every test
// uses a drafter, an approver and requests of its own, so the tests run in any order.
// Decisions cannot be undone, a read notice stays read (BR-003) and notices are never deleted (BR-006), so there is
// no afterEach cleanup: every run starts a fresh database (playwright.config.ts).
//
// A3 お知らせが見つからない is left out: the browser lists only the user's own notices and a notice has no URL (API only).
import { expect, test, type Page } from '@playwright/test'

const BANK = 'UC031 E2E 銀行'

/** Until login (UC-006) the user picks who they act as in the top bar, as a person does. */
async function actAs(page: Page, user: string, organization = BANK) {
  await page.getByLabel('操作する利用者(開発用)').selectOption({ label: `${organization} / ${user}` })
}

async function openMenu(page: Page, item: '稟議' | 'お知らせ') {
  await page.getByRole('navigation', { name: 'メニュー' }).getByRole('link', { name: item }).click()
  await expect(page.getByRole('heading', { level: 1, name: item })).toBeVisible()
}

/** Precondition: the approver sends a request back or rejects it, which sends its drafter a notice. */
async function sendNotice(page: Page, approver: string, title: string, decision: '差し戻し' | '否決') {
  await actAs(page, approver)
  await openMenu(page, '稟議')
  await page.getByRole('region', { name: 'あなたの判断を待っている稟議' }).getByRole('link', { name: title }).click()
  await page.getByRole('radio', { name: decision, exact: true }).check()
  await page.getByLabel(/^コメント/).fill('お知らせを届けるための判断です')
  await page.getByRole('button', { name: '判断を確定する' }).click()
  await expect(page.getByRole('status').filter({ hasText: '判断を記録しました' })).toBeVisible()
}

/** Step 2: the notices of the list, top to bottom. */
function notices(page: Page) {
  return page.getByRole('row').filter({ has: page.getByRole('button', { name: '開く' }) })
}

const DATE_TIME = /\d{4}年\d{1,2}月\d{1,2}日 \d{1,2}:\d{2}/
const NO_NOTICE = /お知らせ(が|は)(ない|ありません)/

test.describe('UC-031: お知らせを確認する', () => {
  test('main scenario - lists the notices newest first and opens one', { tag: '@UC-031' }, async ({ page }) => {
    await page.goto('/')
    await sendNotice(page, 'E2E 主 承認者', 'E2E 先に差し戻される稟議', '差し戻し')
    await sendNotice(page, 'E2E 主 承認者', 'E2E 後で否決される稟議', '否決')
    await actAs(page, 'E2E 主 利用者')

    // Step 1: the user starts checking the notices.
    await openMenu(page, 'お知らせ')

    // Step 2, BR-002: newest first, each with its kind, message, delivery time and unread; and the unread count.
    const list = notices(page)
    await expect(list).toHaveCount(2)
    await expect(list.nth(0)).toContainText('否決')
    await expect(list.nth(1)).toContainText('差し戻し')
    for (const notice of [list.nth(0), list.nth(1)]) {
      await expect(notice.getByRole('cell').nth(1)).toHaveText(/\S/)
      await expect(notice).toContainText(DATE_TIME)
      await expect(notice).toContainText('未読')
    }
    await expect(page.getByText('未読 2 件')).toBeVisible()

    // Step 1: only the unread notices, which both are.
    await page.getByRole('checkbox', { name: '未読だけ' }).check()
    await expect(list).toHaveCount(2)

    // Step 3: the user opens the newest.
    await list.nth(0).getByRole('button', { name: '開く' }).click()

    // Step 4: its kind, message, delivery time, and the request it is about.
    const opened = page.getByRole('status')
    await expect(opened).toContainText('否決')
    await expect(opened).toContainText(/届いた日時 \d{4}年/)
    await expect(opened.getByRole('link', { name: '稟議 #2202 を開く' })).toBeVisible()

    // Step 5, BR-003: it is read, with the time read; the other notice stays unread.
    await expect(opened).toContainText(/読んだ日時 \d{4}年/)
    await expect(page.getByText('未読 1 件')).toBeVisible()
    await expect(list).toHaveCount(1)
    await expect(list.nth(0)).toContainText('差し戻し')
    await page.getByRole('checkbox', { name: '未読だけ' }).uncheck()
    await expect(list).toHaveCount(2)
    await expect(list.nth(0)).not.toContainText('未読')
    await expect(list.nth(1)).toContainText('未読')
  })

  test('A1: お知らせがない', { tag: '@UC-031' }, async ({ page }) => {
    await page.goto('/')
    await actAs(page, 'E2E A1 利用者')

    await openMenu(page, 'お知らせ')

    await expect(page.getByText(NO_NOTICE)).toBeVisible()
    await expect(notices(page)).toHaveCount(0)
    // Only the unread notices: none either.
    await page.getByRole('checkbox', { name: '未読だけ' }).check()
    await expect(page.getByText(NO_NOTICE)).toBeVisible()
    await expect(notices(page)).toHaveCount(0)
  })

  test('A2: 未読をまとめて既読にする', { tag: '@UC-031' }, async ({ page }) => {
    await page.goto('/')
    await sendNotice(page, 'E2E A2 承認者', 'E2E まとめて既読にする稟議 1', '差し戻し')
    await sendNotice(page, 'E2E A2 承認者', 'E2E まとめて既読にする稟議 2', '否決')
    await actAs(page, 'E2E A2 利用者')
    await openMenu(page, 'お知らせ')
    const list = notices(page)
    await expect(list).toHaveCount(2)
    await expect(page.getByText('未読 2 件')).toBeVisible()

    await page.getByRole('button', { name: 'すべて既読にする' }).click()

    // Every unread notice is read; the use case continues at step 2 with the same notices, none unread.
    await expect(page.getByText('未読 0 件')).toBeVisible()
    await expect(list).toHaveCount(2)
    for (const notice of [list.nth(0), list.nth(1)]) await expect(notice).not.toContainText('未読')
    await page.getByRole('checkbox', { name: '未読だけ' }).check()
    await expect(page.getByText(NO_NOTICE)).toBeVisible()
    await expect(list).toHaveCount(0)
  })

  test('A4: すでに既読のお知らせを開いた', { tag: '@UC-031' }, async ({ page }) => {
    await page.goto('/')
    await sendNotice(page, 'E2E A4 承認者', 'E2E 二度開くお知らせの稟議', '差し戻し')
    await actAs(page, 'E2E A4 利用者')
    await openMenu(page, 'お知らせ')
    await page.getByRole('button', { name: '開く' }).click()
    const read = page.getByRole('status').getByText(/読んだ日時/)
    await expect(read).toContainText(DATE_TIME)
    const readAt = await read.textContent()

    // The user leaves, comes back, and opens the notice again, now read.
    await openMenu(page, '稟議')
    await openMenu(page, 'お知らせ')
    await expect(notices(page)).toHaveCount(1)
    await expect(notices(page)).not.toContainText('未読')
    await page.getByRole('button', { name: '開く' }).click()

    // It stays read, and the time read does not change.
    await expect(read).toHaveText(readAt ?? '')
    await expect(page.getByText('未読 0 件')).toBeVisible()
  })

  test('A5: 関係する稟議か融資案件へ移る', { tag: '@UC-031' }, async ({ page }) => {
    const title = 'E2E お知らせから移る稟議'
    await page.goto('/')
    await sendNotice(page, 'E2E A5 承認者', title, '否決')
    await actAs(page, 'E2E A5 利用者')
    await openMenu(page, 'お知らせ')
    await page.getByRole('button', { name: '開く' }).click()

    // The user moves to the request the notice is about (UC-030).
    await page.getByRole('status').getByRole('link', { name: '稟議 #2206 を開く' }).click()
    await expect(page.getByRole('heading', { level: 1, name: title })).toBeVisible()

    // The notice is read.
    await openMenu(page, 'お知らせ')
    await expect(page.getByText('未読 0 件')).toBeVisible()
    await expect(notices(page)).toHaveCount(1)
    await expect(notices(page)).not.toContainText('未読')
  })
})
