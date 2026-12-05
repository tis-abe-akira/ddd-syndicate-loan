// UC-025 稟議に合議する (docs/use_cases/UC-025-稟議に合議する.md): what the consultee sees in the browser.
// The business rules themselves are tested in the API layer (UC025ConsultApprovalRequestApiTest).
//
// Test data: backend/src/test/resources/db/migration/R__uc025_uc026_decide_approval_request.sql, organization
// 'UC025 E2E 銀行'. Every test acts on an approval request and users of its own, so the tests run in any order.
// A decision cannot be undone, so there is no afterEach cleanup: every run starts a fresh database
// (playwright.config.ts).
import { expect, test, type Page } from '@playwright/test'

const BANK = 'UC025 E2E 銀行'
const OTHER_BANK = 'UC025 E2E 他行'

/** Until login (UC-006) the user picks who they act as in the top bar, as a person does. */
async function actAs(page: Page, user: string, organization = BANK) {
  await page.getByLabel('操作する利用者(開発用)').selectOption({ label: `${organization} / ${user}` })
}

async function openMenu(page: Page, item: '稟議' | 'お知らせ') {
  await page.getByRole('navigation', { name: 'メニュー' }).getByRole('link', { name: item }).click()
  await expect(page.getByRole('heading', { level: 1, name: item })).toBeVisible()
}

/** Step 1: the consultee opens the request from the requests waiting for their decision. */
async function openAssigned(page: Page, title: string) {
  await openMenu(page, '稟議')
  await page.getByRole('region', { name: 'あなたの判断を待っている稟議' }).getByRole('link', { name: title }).click()
  await expect(page.getByRole('heading', { level: 1, name: title })).toBeVisible()
}

/** Steps 3 and 4: choose the decision, enter the comment, confirm. */
async function decide(page: Page, decision: '承認' | '差し戻し' | '否決', comment: string) {
  await page.getByRole('radio', { name: decision, exact: true }).check()
  await page.getByLabel(/^コメント/).fill(comment)
  await page.getByRole('button', { name: '判断を確定する' }).click()
}

/** Step 8: the decision recorded and the state of the request. */
function recorded(page: Page) {
  return page.getByRole('status').filter({ hasText: '判断を記録しました' })
}

/** A step of the approval route, found by the user on it. */
function stepOf(page: Page, user: string) {
  return page.getByRole('row').filter({ hasText: user })
}

async function expectDecision(page: Page, user: string, decision: string, comment?: string) {
  const step = stepOf(page, user)
  await expect(step.getByRole('cell', { name: decision, exact: true })).toBeVisible()
  if (comment !== undefined) await expect(step.getByRole('cell', { name: comment, exact: true })).toBeVisible()
}

/** UC-031: a user with a single notice opens it; the opened notice names its kind and the request it is about. */
async function openOnlyNotice(page: Page) {
  await openMenu(page, 'お知らせ')
  const open = page.getByRole('button', { name: '開く' })
  await expect(open).toHaveCount(1)
  await open.click()
  return page.getByRole('status')
}

test.describe('UC-025: 稟議に合議する', () => {
  test('main scenario - an approval before every consultee approved keeps the request in consultation', { tag: '@UC-025' }, async ({ page }) => {
    const user = 'E2E 続行 合議 A'
    await page.goto('/')
    await actAs(page, user)

    await openAssigned(page, 'E2E 合議を続ける稟議')

    // Step 2: body, drafter, route attribute, condition, and every step of the route.
    await expect(page.getByText('運転資金の融資に合議してください。')).toBeVisible()
    await expect(page.getByText(/起案者 E2E 起案者/)).toBeVisible()
    await expect(page.getByText(/300,000,000/)).toBeVisible()
    await expect(page.getByText('JPY', { exact: true })).toBeVisible()
    for (const step of [user, 'E2E 続行 合議 B', 'E2E 承認者']) await expect(stepOf(page, step)).toBeVisible()

    // BR-001: the other consultee has not decided yet; this one need not wait.
    await decide(page, '承認', '異議ありません')

    // Steps 6 to 8: the approval, comment and time are recorded; not every consultee approved, so still in consultation.
    await expect(recorded(page)).toContainText('合議中')
    await expectDecision(page, user, '承認', '異議ありません')
    await expect(stepOf(page, user).getByRole('cell', { name: '—' })).toHaveCount(0)
  })

  test('main scenario - the last consultee approval moves the request to the main track', { tag: '@UC-025' }, async ({ page }) => {
    const title = 'E2E 承認中へ進める稟議'
    await page.goto('/')
    await actAs(page, 'E2E 全員 合議 B')
    await openAssigned(page, title)
    await expectDecision(page, 'E2E 全員 合議 A', '承認', '異議なし')

    // BR-005: the comment of an approval is optional.
    await decide(page, '承認', '')

    // Step 7, BR-002: every consultee approved, so the request is in approval.
    await expect(recorded(page)).toContainText('承認中')
    await expectDecision(page, 'E2E 全員 合議 B', '承認')

    // Step 7, BR-009: the first approver of the main track gets an approval request notice and can decide.
    await actAs(page, 'E2E 全員 承認 1段目')
    const notice = await openOnlyNotice(page)
    await expect(notice).toContainText('承認の依頼')
    await notice.getByRole('link', { name: '稟議 #6242 を開く' }).click()
    await expect(page.getByRole('heading', { level: 1, name: title })).toBeVisible()
    await expect(page.getByRole('button', { name: '判断を確定する' })).toBeVisible()
  })

  test('A1: 稟議が見つからない', { tag: '@UC-025' }, async ({ page }) => {
    const title = 'E2E 合議先だけに見える稟議'
    await page.goto('/')
    // The consultee on the request sees it, so the request exists.
    await actAs(page, 'E2E A1 合議先')
    await page.goto('/approvals/6243')
    await expect(page.getByRole('heading', { level: 1, name: title })).toBeVisible()

    // A user of the same organization who is not involved, and a user of another organization.
    for (const [user, organization] of [
      ['E2E A1 関わりのない担当', BANK],
      ['E2E A1 他行の利用者', OTHER_BANK],
    ] as const) {
      await actAs(page, user, organization)
      await page.goto('/approvals/6243')
      await expect(page.getByText(/稟議が見つか/)).toBeVisible()
      await expect(page.getByRole('heading', { name: title })).toHaveCount(0)
    }

    // Failure postconditions: a request that does not exist looks the same, so not even existence is told.
    await page.goto('/approvals/999999')
    await expect(page.getByText(/稟議が見つか/)).toBeVisible()
  })

  test('A2: 今は判断できない', { tag: '@UC-025' }, async ({ page }) => {
    const title = 'E2E 合議を済ませた稟議'
    await page.goto('/')
    // BR-006: a consultee who already approved, while the other consultee has not decided yet.
    await actAs(page, 'E2E A2 合議 A')
    await openMenu(page, '稟議')
    const involved = page.getByRole('region', { name: '関わった稟議' }).getByRole('link', { name: title })
    await expect(involved).toBeVisible()
    await expect(page.getByRole('region', { name: 'あなたの判断を待っている稟議' }).getByRole('link', { name: title }))
      .toHaveCount(0)

    await involved.click()

    // The request, its state, that the consultee cannot decide now, and why.
    await expect(page.getByRole('heading', { level: 1, name: title })).toBeVisible()
    await expect(page.getByText('合議中', { exact: true })).toBeVisible()
    await expect(page.getByRole('status')).toContainText(/すでに判断/)
    await expect(page.getByRole('button', { name: '判断を確定する' })).toHaveCount(0)
  })

  test('A3: 合議先が差し戻す', { tag: '@UC-025' }, async ({ page }) => {
    await page.goto('/')
    await actAs(page, 'E2E A3 合議 A')
    await openAssigned(page, 'E2E 合議先が差し戻す稟議')

    await decide(page, '差し戻し', '前提を見直してください')

    // The request goes back to the drafter (sent back); the undecided consultee and approver are skipped.
    await expect(recorded(page)).toContainText(/差し戻/)
    await expectDecision(page, 'E2E A3 合議 A', '差し戻し', '前提を見直してください')
    await expectDecision(page, 'E2E A3 合議 B', '飛ばした')
    await expectDecision(page, 'E2E A3 承認者', '飛ばした')
    // The report step is kept, not skipped; UC-030 BR-004 shows it as not reported once the round ended.
    await expectDecision(page, 'E2E A3 報告先', '報告されなかった')

    // BR-009: the drafter gets a send-back notice about the request.
    await actAs(page, 'E2E A3 起案者')
    const notice = await openOnlyNotice(page)
    await expect(notice).toContainText('差し戻し')
    await expect(notice.getByRole('link', { name: '稟議 #6245 を開く' })).toBeVisible()
  })

  test('A4: 合議先が否決する', { tag: '@UC-025' }, async ({ page }) => {
    await page.goto('/')
    await actAs(page, 'E2E A4 合議 A')
    await openAssigned(page, 'E2E 合議先が否決する稟議')

    await decide(page, '否決', '今回は見送ります')

    // The request is rejected; the undecided consultee and approver are skipped.
    await expect(recorded(page)).toContainText('否決')
    await expectDecision(page, 'E2E A4 合議 A', '否決', '今回は見送ります')
    await expectDecision(page, 'E2E A4 合議 B', '飛ばした')
    await expectDecision(page, 'E2E A4 承認者', '飛ばした')
    // The report step is kept, not skipped; UC-030 BR-004 shows it as not reported once the round ended.
    await expectDecision(page, 'E2E A4 報告先', '報告されなかった')

    // BR-009: the drafter gets a rejection notice about the request.
    await actAs(page, 'E2E A4 起案者')
    const notice = await openOnlyNotice(page)
    await expect(notice).toContainText('否決')
    await expect(notice.getByRole('link', { name: '稟議 #6246 を開く' })).toBeVisible()
  })

  test('A5: コメントがない', { tag: '@UC-025' }, async ({ page }) => {
    const user = 'E2E A5 合議先'
    await page.goto('/')
    await actAs(page, user)
    await openAssigned(page, 'E2E 合議でコメントを忘れる稟議')
    const before = await stepOf(page, user).textContent()

    await decide(page, '否決', '')

    // Sending back and rejecting need a comment; nothing is recorded.
    await expect(page.getByText(/差し戻しと否決には.*コメント/)).toBeVisible()
    await expect(page.getByLabel(/^コメント/)).toHaveAttribute('aria-invalid', 'true')
    await expect(recorded(page)).toHaveCount(0)
    await expect(stepOf(page, user)).toHaveText(before ?? '')

    // The use case continues at step 3.
    await page.getByLabel(/^コメント/).fill('採算の根拠が足りません')
    await page.getByRole('button', { name: '判断を確定する' }).click()
    await expect(recorded(page)).toContainText('否決')
    await expectDecision(page, user, '否決', '採算の根拠が足りません')
  })

  test('A6: 判断の間に稟議が変わった', { tag: '@UC-025' }, async ({ page, browser, baseURL }) => {
    const user = 'E2E A6 合議 A'
    const title = 'E2E 合議の間に差し戻される稟議'
    await page.goto('/')
    await actAs(page, user)
    await openAssigned(page, title)

    // Meanwhile the other consultee sends the request back, in a browser of their own.
    const otherBrowser = await browser.newContext({ baseURL })
    const other = await otherBrowser.newPage()
    await other.goto('/')
    await actAs(other, 'E2E A6 合議 B')
    await openAssigned(other, title)
    await decide(other, '差し戻し', '先に差し戻します')
    await expect(recorded(other)).toContainText(/差し戻/)
    await otherBrowser.close()

    // The first consultee still sees the request as it was opened.
    await decide(page, '承認', '')

    // Nothing is recorded, and the consultee is told another operation changed the request.
    await expect(page.getByRole('alert')).toContainText('別の操作')
    await expect(recorded(page)).toHaveCount(0)

    // The use case continues at step 2: the request as it is now.
    await page.getByRole('button', { name: '開き直す' }).click()
    await expectDecision(page, 'E2E A6 合議 B', '差し戻し', '先に差し戻します')
    await expectDecision(page, user, '飛ばした')
  })

  test('A7: 合議先が判断をやめる', { tag: '@UC-025' }, async ({ page }) => {
    const user = 'E2E A7 合議先'
    const title = 'E2E 合議をやめる稟議'
    await page.goto('/')
    await actAs(page, user)
    await openAssigned(page, title)
    const before = await stepOf(page, user).textContent()

    await page.getByRole('radio', { name: '差し戻し', exact: true }).check()
    await page.getByLabel(/^コメント/).fill('まだ考え中')
    // Leaves without confirming.
    await openMenu(page, '稟議')

    // The input is discarded; the request still waits for this consultee's decision.
    await openAssigned(page, title)
    await expect(page.getByRole('radio', { name: '差し戻し', exact: true })).not.toBeChecked()
    await expect(page.getByLabel(/^コメント/)).toHaveValue('')
    await expect(stepOf(page, user)).toHaveText(before ?? '')
  })
})
