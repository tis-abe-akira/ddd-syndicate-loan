// UC-027 稟議の報告を確認する (docs/use_cases/UC-027-稟議の報告を確認する.md): what the reportee sees in the browser.
// The business rules themselves are tested in the API layer (UC027ConfirmReportApiTest).
//
// Test data: backend/src/test/resources/db/migration/R__uc027_confirm_report.sql, organization 'UC027 E2E 銀行'.
// Every test acts on an approval request and users of its own, so the tests run in any order.
// A confirmation cannot be undone (BR-003), so there is no afterEach cleanup: every run starts a fresh database
// (playwright.config.ts).
import { expect, test, type Page } from '@playwright/test'

const BANK = 'UC027 E2E 銀行'
const OTHER_BANK = 'UC027 E2E 他行'

/** Until login (UC-006) the user picks who they act as in the top bar, as a person does. */
async function actAs(page: Page, user: string, organization = BANK) {
  await page.getByLabel('操作する利用者(開発用)').selectOption({ label: `${organization} / ${user}` })
}

async function openMenu(page: Page, item: '稟議' | 'お知らせ') {
  await page.getByRole('navigation', { name: 'メニュー' }).getByRole('link', { name: item }).click()
  await expect(page.getByRole('heading', { level: 1, name: item })).toBeVisible()
}

/** A request the user is involved in, opened from the inquiry (UC-030) when there is no report notice to open. */
async function openInvolved(page: Page, title: string) {
  await openMenu(page, '稟議')
  await page.getByRole('region', { name: '関わった稟議' }).getByRole('link', { name: title }).click()
  await expect(page.getByRole('heading', { level: 1, name: title })).toBeVisible()
}

/** A step of the approval route, found by the user on it. */
function stepOf(page: Page, user: string) {
  return page.getByRole('row').filter({ hasText: user })
}

/** Steps 4 and 5, A3, A5: the confirmation recorded, with the time the report was confirmed. */
function confirmation(page: Page) {
  return page.getByRole('status').filter({ hasText: '報告を確認しました' })
}

test.describe('UC-027: 稟議の報告を確認する', () => {
  test('main scenario - the reportee reads the report and confirms it', { tag: '@UC-027' }, async ({ page }) => {
    const title = 'E2E 最終決裁を待つ稟議'
    const reportee = 'E2E 主 報告先'
    await page.goto('/')
    // Precondition: a report notice. Notices cannot be test data (the API tests count every notice), so the final
    // approver approves the request here, which sends the report notice (UC-026 step 7).
    await actAs(page, 'E2E 最終決裁者')
    await openMenu(page, '稟議')
    await page.getByRole('region', { name: 'あなたの判断を待っている稟議' }).getByRole('link', { name: title }).click()
    await page.getByRole('radio', { name: '承認', exact: true }).check()
    await page.getByLabel(/^コメント/).fill('承認します')
    await page.getByRole('button', { name: '判断を確定する' }).click()
    await expect(page.getByRole('status').filter({ hasText: '判断を記録しました' })).toContainText('承認済')

    // Step 1: the reportee opens the request from the report notice.
    await actAs(page, reportee)
    await openMenu(page, 'お知らせ')
    const open = page.getByRole('button', { name: '開く' })
    await expect(open).toHaveCount(1)
    await open.click()
    const notice = page.getByRole('status')
    await expect(notice).toContainText('報告')
    await notice.getByRole('link', { name: '稟議 #2725 を開く' }).click()
    await expect(page.getByRole('heading', { level: 1, name: title })).toBeVisible()

    // Step 2: body, kind and subject of the request, drafter, route attribute, condition, state, decision time,
    // the steps of the approved round, and that the report is not confirmed yet.
    await expect(page.getByText('設備資金の融資を承認してください。')).toBeVisible()
    await expect(page.getByText(/UC027_E2E/)).toBeVisible()
    // The subject is the business's reference; the workflow does not interpret it (NFR-010), so it is shown as recorded.
    await expect(page.getByText('e2e:2725')).toBeVisible()
    await expect(page.getByText(/起案者 E2E 起案者/)).toBeVisible()
    await expect(page.getByText(/300,000,000/)).toBeVisible()
    await expect(page.getByText('JPY', { exact: true })).toBeVisible()
    await expect(page.getByText('承認済', { exact: true })).toBeVisible()
    await expect(page.getByText(/判断 \d{4}年/)).toBeVisible()
    await expect(stepOf(page, 'E2E 最終決裁者').getByRole('cell', { name: '承認', exact: true })).toBeVisible()
    await expect(stepOf(page, 'E2E 最終決裁者').getByRole('cell', { name: '承認します', exact: true })).toBeVisible()
    await expect(stepOf(page, reportee).getByRole('cell', { name: '報告済', exact: true })).toBeVisible()
    await expect(stepOf(page, reportee).getByRole('cell', { name: '未確認', exact: true })).toBeVisible()

    // Step 3: the reportee confirms the report.
    await page.getByRole('button', { name: '報告を確認した' }).click()

    // Steps 4 and 5: the time of the confirmation is recorded and shown with the request.
    await expect(confirmation(page)).toContainText(/確認した日時 \d{4}年/)
    await expect(stepOf(page, reportee).getByRole('cell', { name: '未確認', exact: true })).toHaveCount(0)
    await expect(stepOf(page, reportee).getByRole('cell', { name: '報告済', exact: true })).toBeVisible()
    await expect(page.getByRole('button', { name: '報告を確認した' })).toHaveCount(0)
  })

  test('A1: 稟議が見つからない', { tag: '@UC-027' }, async ({ page }) => {
    const title = 'E2E 関わった人だけに見える報告'
    await page.goto('/')
    // The reportee on the request sees it, so the request exists.
    await actAs(page, 'E2E A1 報告先')
    await page.goto('/approvals/2726')
    await expect(page.getByRole('heading', { level: 1, name: title })).toBeVisible()

    // A user of the same organization who is not involved, and a user of another organization.
    for (const [user, organization] of [
      ['E2E A1 関わりのない担当', BANK],
      ['E2E A1 他行の利用者', OTHER_BANK],
    ] as const) {
      await actAs(page, user, organization)
      await page.goto('/approvals/2726')
      await expect(page.getByText(/稟議が見つか/)).toBeVisible()
      await expect(page.getByRole('heading', { name: title })).toHaveCount(0)
      await expect(page.getByRole('button', { name: '報告を確認した' })).toHaveCount(0)
    }

    // Failure postconditions: a request that does not exist looks the same, so not even existence is told.
    await page.goto('/approvals/999999')
    await expect(page.getByText(/稟議が見つか/)).toBeVisible()
  })

  test('A2: 確認する報告がない', { tag: '@UC-027' }, async ({ page }) => {
    await page.goto('/')
    // A reportee of a request that is not approved yet.
    await actAs(page, 'E2E A2 報告先')

    await openInvolved(page, 'E2E まだ承認されていない稟議')

    // The request, its state, and that there is no report to confirm.
    await expect(page.getByText('承認中', { exact: true })).toBeVisible()
    await expect(page.getByRole('button', { name: '報告を確認した' })).toHaveCount(0)
    await expect(page.getByText(/確認する報告/)).toBeVisible()
  })

  test('A3: すでに確認した', { tag: '@UC-027' }, async ({ page }) => {
    const reportee = 'E2E A3 報告先'
    await page.goto('/')
    await actAs(page, reportee)

    await openInvolved(page, 'E2E 確認済みの報告')

    // The request and the time the reportee confirmed it (test data: 2026-11-22 09:30); nothing left to confirm.
    await expect(confirmation(page)).toContainText('確認した日時 2026年11月22日 9:30')
    await expect(stepOf(page, reportee).getByRole('cell', { name: '2026年11月22日 9:30', exact: true })).toBeVisible()
    await expect(page.getByRole('button', { name: '報告を確認した' })).toHaveCount(0)
  })

  test('A4: 報告先が確認をやめる', { tag: '@UC-027' }, async ({ page }) => {
    const reportee = 'E2E A4 報告先'
    const title = 'E2E 読むだけの報告'
    await page.goto('/')
    await actAs(page, reportee)
    await openInvolved(page, title)
    await expect(page.getByRole('button', { name: '報告を確認した' })).toBeVisible()

    // Leaves without confirming.
    await openMenu(page, '稟議')

    // Nothing is recorded: the report is still not confirmed.
    await openInvolved(page, title)
    await expect(stepOf(page, reportee).getByRole('cell', { name: '未確認', exact: true })).toBeVisible()
    await expect(confirmation(page)).toHaveCount(0)
    await expect(page.getByRole('button', { name: '報告を確認した' })).toBeVisible()
  })

  test('A5: 確認の間に、別の操作で確認された', { tag: '@UC-027' }, async ({ page, context }) => {
    const title = 'E2E 二つの画面で確認する報告'
    await page.goto('/')
    await actAs(page, 'E2E A5 報告先')
    await openInvolved(page, title)

    // The same reportee confirms the report in a second window of the same browser.
    const second = await context.newPage()
    await second.goto('/')
    await openInvolved(second, title)
    await second.getByRole('button', { name: '報告を確認した' }).click()
    const first = await confirmation(second).getByText(/確認した日時/).textContent()

    // The first window still shows the report as not confirmed.
    await page.getByRole('button', { name: '報告を確認した' }).click()

    // The time recorded first stays, and the reportee is told the report was already confirmed (step 5).
    await expect(confirmation(page)).toContainText(/すでに確認/)
    await expect(confirmation(page).getByText(/確認した日時/)).toHaveText(first ?? '')
  })
})
