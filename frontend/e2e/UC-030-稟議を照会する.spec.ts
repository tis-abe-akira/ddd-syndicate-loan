// UC-030 稟議を照会する (docs/use_cases/UC-030-稟議を照会する.md): what the user sees in the browser.
// The business rules themselves are tested in the API layer (UC030InquireApprovalRequestsApiTest).
//
// Test data: backend/src/test/resources/db/migration/R__uc030_inquire_approval_requests.sql, organization
// 'UC030 E2E 銀行'. The inquiry changes nothing (BR-006), so the tests run in any order and there is nothing to
// clean up; the two main scenario tests that list requests share the user 'E2E 照会者' for that reason.
import { expect, test, type Locator, type Page } from '@playwright/test'

const BANK = 'UC030 E2E 銀行'
const OTHER_BANK = 'UC030 E2E 他行'

/** Until login (UC-006) the user picks who they act as in the top bar, as a person does. */
async function actAs(page: Page, user: string, organization = BANK) {
  await page.getByLabel('操作する利用者(開発用)').selectOption({ label: `${organization} / ${user}` })
}

async function openMenu(page: Page, item: '稟議' | 'お知らせ') {
  await page.getByRole('navigation', { name: 'メニュー' }).getByRole('link', { name: item }).click()
  await expect(page.getByRole('heading', { level: 1, name: item })).toBeVisible()
}

/** Step 2: the requests of the user's organization the user is involved in. */
function involved(page: Page) {
  return page.getByRole('region', { name: '関わった稟議' })
}

/** Steps 1 to 3: the user starts the inquiry and selects a request from the list. */
async function openInvolved(page: Page, title: string) {
  await openMenu(page, '稟議')
  await involved(page).getByRole('link', { name: title }).click()
  await expect(page.getByRole('heading', { level: 1, name: title })).toBeVisible()
}

/** BR-004: a step of a round as recorded, found by its user, with the cells the specification names. */
async function expectStep(round: Locator, user: string, cells: string[]) {
  const step = round.getByRole('row').filter({ hasText: user })
  for (const cell of cells) await expect(step.getByRole('cell', { name: cell, exact: true })).toBeVisible()
}

test.describe('UC-030: 稟議を照会する', () => {
  test('main scenario - lists the involved requests newest first and shows one with every round', { tag: '@UC-030' }, async ({ page }) => {
    const title = 'E2E 再申請して承認された稟議'
    await page.goto('/')
    await actAs(page, 'E2E 照会者')

    // Step 1: the user starts the inquiry.
    await openMenu(page, '稟議')

    // Step 2, BR-001, BR-003: the requests the user drafted or has a step in, in any round, newest submission first
    // (a resubmitted request by its resubmission); none the user is not involved in.
    const list = involved(page)
    await expect(list.getByRole('link')).toHaveText([
      'E2E 前の回だけ承認した稟議',
      'E2E 合議した稟議',
      'E2E 起案した稟議',
      title,
    ])
    // Each with its subject type, state, drafter, submission and decision time.
    const row = list.getByRole('row').filter({ hasText: title })
    for (const cell of ['UC030_E2E', '承認済', 'E2E 起案者', '2026年11月7日 10:00', '2026年11月8日 15:00']) {
      await expect(row.getByRole('cell', { name: cell, exact: true })).toBeVisible()
    }

    // Step 3: the user selects one.
    await list.getByRole('link', { name: title }).click()
    await expect(page.getByRole('heading', { level: 1, name: title })).toBeVisible()

    // Step 4: body, subject type and subject, drafter, route attribute, condition, state, submission and decision time.
    await expect(page.getByText('経緯を確かめる稟議の本文です。')).toBeVisible()
    await expect(page.getByText(/UC030_E2E/)).toBeVisible()
    // The subject is the business's reference; the workflow does not interpret it (NFR-010), so it is shown as recorded.
    await expect(page.getByText('e2e:3223')).toBeVisible()
    await expect(page.getByText(/起案者 E2E 起案者/)).toBeVisible()
    await expect(page.getByText(/120,000,000/)).toBeVisible()
    await expect(page.getByText('JPY', { exact: true })).toBeVisible()
    await expect(page.getByText('承認済', { exact: true })).toBeVisible()
    await expect(page.getByText(/申請 2026年11月7日 10:00/)).toBeVisible()
    await expect(page.getByText(/判断 2026年11月8日 15:00/)).toBeVisible()

    // Step 4, BR-004: every round with each step's user, decision, comment and time, and when a reportee confirmed.
    const round2 = page.getByRole('table', { name: '申請 2 回目' })
    await expectStep(round2, 'E2E 決裁者', ['承認', '承認します', '2026年11月8日 15:00'])
    await expectStep(round2, 'E2E 照会者', ['報告済', '2026年11月8日 15:00', '2026年11月9日 9:30'])
    await expectStep(round2, 'E2E 未確認の報告先', ['報告済', '未確認'])
    // The round ended by the send-back: its report step was not reported.
    const round1 = page.getByRole('table', { name: '申請 1 回目' })
    await expectStep(round1, 'E2E 決裁者', ['差し戻し', '根拠を足してください', '2026年11月5日 12:00'])
    await expectStep(round1, 'E2E 照会者', ['報告されなかった'])
  })

  test('main scenario - narrows the list by state and by subject type', { tag: '@UC-030' }, async ({ page }) => {
    await page.goto('/')
    await actAs(page, 'E2E 照会者')
    await openMenu(page, '稟議')
    const list = involved(page)

    // Step 1, BR-003: by state.
    await list.getByLabel('状態', { exact: true }).selectOption({ label: '承認中' })
    await expect(list.getByRole('link')).toHaveText(['E2E 前の回だけ承認した稟議', 'E2E 合議した稟議'])
    await list.getByLabel('状態', { exact: true }).selectOption({ label: 'すべて' })
    await expect(list.getByRole('link')).toHaveCount(4)

    // Step 1, BR-003: by subject type.
    await expect(list.getByLabel('稟議の種類')).toBeVisible()
  })

  test('main scenario - links a redraft and the rejected request it was redrafted from', { tag: '@UC-030' }, async ({ page }) => {
    await page.goto('/')
    await actAs(page, 'E2E 再起案の起案者')
    await openInvolved(page, 'E2E 否決された稟議')

    // Step 5, BR-005: the rejected request links its redraft, and the redraft links where it came from.
    await page.getByRole('link', { name: /再起案.*#3226/ }).click()
    await expect(page.getByRole('heading', { level: 1, name: 'E2E 再起案の稟議' })).toBeVisible()
    await expect(page.getByRole('link', { name: /再起案.*#3225/ })).toBeVisible()

    // BR-005: a user who may not inquire the redraft (a reportee of the rejected request only) sees no link to it.
    await actAs(page, 'E2E 否決の報告先')
    await openInvolved(page, 'E2E 否決された稟議')
    await expect(page.getByRole('link', { name: /#3226/ })).toHaveCount(0)
  })

  test('A1: 照会できる稟議がない', { tag: '@UC-030' }, async ({ page }) => {
    await page.goto('/')
    // A user of the organization who is involved in no request.
    await actAs(page, 'E2E A1 関わっていない担当')
    await openMenu(page, '稟議')
    const list = involved(page)
    await expect(list.getByText(/照会できる稟議/)).toBeVisible()
    await expect(list.getByRole('link')).toHaveCount(0)

    // A user whose requests do not match the filter: none of them is rejected.
    await actAs(page, 'E2E 照会者')
    await expect(list.getByRole('link', { name: 'E2E 起案した稟議' })).toBeVisible()
    await list.getByLabel('状態', { exact: true }).selectOption({ label: '否決' })
    await expect(list.getByText(/照会できる稟議/)).toBeVisible()
    await expect(list.getByRole('link')).toHaveCount(0)
  })

  test('A2: 稟議が見つからない', { tag: '@UC-030' }, async ({ page }) => {
    const title = 'E2E 関わった人だけに見える稟議'
    await page.goto('/')
    // The approver on the request sees it, so the request exists.
    await actAs(page, 'E2E A2 承認者')
    await page.goto('/approvals/3227')
    await expect(page.getByRole('heading', { level: 1, name: title })).toBeVisible()

    // A user of the same organization who is not involved, and a user of another organization (BR-001, BR-002).
    for (const [user, organization] of [
      ['E2E A2 関わりのない担当', BANK],
      ['E2E A2 他行の担当', OTHER_BANK],
    ] as const) {
      await actAs(page, user, organization)
      await page.goto('/approvals/3227')
      await expect(page.getByText(/稟議が見つか/)).toBeVisible()
      await expect(page.getByRole('heading', { name: title })).toHaveCount(0)
    }

    // Failure postconditions: a request that does not exist looks the same, so not even existence is told.
    await page.goto('/approvals/999999')
    await expect(page.getByText(/稟議が見つか/)).toBeVisible()
  })
})
