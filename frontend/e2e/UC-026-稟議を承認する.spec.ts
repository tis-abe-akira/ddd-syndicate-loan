// UC-026 稟議を承認する (docs/use_cases/UC-026-稟議を承認する.md): what the approver sees in the browser.
// The business rules themselves are tested in the API layer (UC026ApproveApprovalRequestApiTest).
//
// Test data: backend/src/test/resources/db/migration/R__uc025_uc026_decide_approval_request.sql, organization
// 'UC026 E2E 銀行'. Every test acts on an approval request and users of its own, so the tests run in any order.
// A decision cannot be undone, so there is no afterEach cleanup: every run starts a fresh database
// (playwright.config.ts).
import { expect, test, type Page } from '@playwright/test'

const BANK = 'UC026 E2E 銀行'
const OTHER_BANK = 'UC026 E2E 他行'

/** Until login (UC-006) the user picks who they act as in the top bar, as a person does. */
async function actAs(page: Page, user: string, organization = BANK) {
  await page.getByLabel('操作する利用者(開発用)').selectOption({ label: `${organization} / ${user}` })
}

async function openMenu(page: Page, item: '稟議' | 'お知らせ') {
  await page.getByRole('navigation', { name: 'メニュー' }).getByRole('link', { name: item }).click()
  await expect(page.getByRole('heading', { level: 1, name: item })).toBeVisible()
}

/** Step 1: the approver opens the request from the requests waiting for their decision. */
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

test.describe('UC-026: 稟議を承認する', () => {
  test('main scenario - a non-final approval asks the next approver', { tag: '@UC-026' }, async ({ page }) => {
    const title = 'E2E 次の段へ回す稟議'
    await page.goto('/')
    await actAs(page, 'E2E 次段 承認 1段目')

    await openAssigned(page, title)

    // Step 2: body, drafter, route attribute, condition, and the steps with the consultee's decision and comment.
    await expect(page.getByText('設備資金の融資を承認してください。')).toBeVisible()
    await expect(page.getByText(/起案者 E2E 起案者/)).toBeVisible()
    await expect(page.getByText(/500,000,000/)).toBeVisible()
    await expect(page.getByText('JPY', { exact: true })).toBeVisible()
    await expectDecision(page, 'E2E 次段 合議先', '承認', '異議なし')

    await decide(page, '承認', '問題ありません')

    // Steps 6 to 8: the approval, comment and time are recorded; not the final approval, so still in approval.
    await expect(recorded(page)).toContainText('承認中')
    await expectDecision(page, 'E2E 次段 承認 1段目', '承認', '問題ありません')
    await expect(stepOf(page, 'E2E 次段 承認 1段目').getByRole('cell', { name: '—' })).toHaveCount(0)

    // Step 7: the approver of the next step gets an approval request notice and can decide.
    await actAs(page, 'E2E 次段 承認 2段目')
    const notice = await openOnlyNotice(page)
    await expect(notice).toContainText('承認の依頼')
    await notice.getByRole('link', { name: '稟議 #6221 を開く' }).click()
    await expect(page.getByRole('heading', { level: 1, name: title })).toBeVisible()
    await expect(page.getByRole('button', { name: '判断を確定する' })).toBeVisible()
  })

  test('main scenario - the final approval approves the request and reports it', { tag: '@UC-026' }, async ({ page }) => {
    await page.goto('/')
    await actAs(page, 'E2E 最終 承認 2段目')
    await openAssigned(page, 'E2E 最終決裁で承認する稟議')

    await decide(page, '承認', '承認します')

    // Step 7, BR-002: approved, and the report steps are reported.
    await expect(recorded(page)).toContainText('承認済')
    await expectDecision(page, 'E2E 最終 承認 2段目', '承認', '承認します')
    await expectDecision(page, 'E2E 最終 報告先 A', '報告済')
    await expectDecision(page, 'E2E 最終 報告先 B', '報告済')

    // Step 7, BR-009: every reportee and the drafter get a report notice about the request.
    for (const user of ['E2E 最終 報告先 A', 'E2E 最終 報告先 B', 'E2E 最終 起案者']) {
      await actAs(page, user)
      const notice = await openOnlyNotice(page)
      await expect(notice).toContainText('報告')
      await notice.getByRole('link', { name: '稟議 #6222 を開く' }).click()
      await expect(page.getByRole('heading', { level: 1, name: 'E2E 最終決裁で承認する稟議' })).toBeVisible()
    }
  })

  test('A1: 稟議が見つからない', { tag: '@UC-026' }, async ({ page }) => {
    const title = 'E2E 関わった人だけに見える稟議'
    await page.goto('/')
    // The approver on the request sees it, so the request exists.
    await actAs(page, 'E2E A1 承認者')
    await page.goto('/approvals/6223')
    await expect(page.getByRole('heading', { level: 1, name: title })).toBeVisible()

    // A user of the same organization who is not involved, and a user of another organization.
    for (const [user, organization] of [
      ['E2E A1 関わりのない担当', BANK],
      ['E2E A1 他行の利用者', OTHER_BANK],
    ] as const) {
      await actAs(page, user, organization)
      await page.goto('/approvals/6223')
      await expect(page.getByText(/稟議が見つか/)).toBeVisible()
      await expect(page.getByRole('heading', { name: title })).toHaveCount(0)
    }

    // Failure postconditions: a request that does not exist looks the same, so not even existence is told.
    await page.goto('/approvals/999999')
    await expect(page.getByText(/稟議が見つか/)).toBeVisible()
  })

  test('A2: 今は判断できない', { tag: '@UC-026' }, async ({ page }) => {
    const title = 'E2E 前の段が判断待ちの稟議'
    await page.goto('/')
    // BR-001: the approver of step 2 while step 1 has not approved yet.
    await actAs(page, 'E2E A2 承認 2段目')
    await openMenu(page, '稟議')
    const involved = page.getByRole('region', { name: '関わった稟議' }).getByRole('link', { name: title })
    await expect(involved).toBeVisible()
    await expect(page.getByRole('region', { name: 'あなたの判断を待っている稟議' }).getByRole('link', { name: title }))
      .toHaveCount(0)

    await involved.click()

    // The request, its state, that the approver cannot decide now, and why.
    await expect(page.getByRole('heading', { level: 1, name: title })).toBeVisible()
    await expect(page.getByText('承認中', { exact: true })).toBeVisible()
    await expect(page.getByRole('status')).toContainText(/前の段.*まだ承認して/)
    await expect(page.getByRole('button', { name: '判断を確定する' })).toHaveCount(0)
  })

  test('A3: 承認者が差し戻す', { tag: '@UC-026' }, async ({ page }) => {
    await page.goto('/')
    await actAs(page, 'E2E A3 承認 1段目')
    await openAssigned(page, 'E2E 差し戻す稟議')

    await decide(page, '差し戻し', '根拠の資料を足してください')

    // The request goes back to the drafter (sent back), and the later approver is skipped.
    await expect(recorded(page)).toContainText(/差し戻/)
    await expectDecision(page, 'E2E A3 承認 1段目', '差し戻し', '根拠の資料を足してください')
    await expectDecision(page, 'E2E A3 承認 2段目', '飛ばした')
    // The report step is kept, not skipped; UC-030 BR-004 shows it as not reported once the round ended.
    await expectDecision(page, 'E2E A3 報告先', '報告されなかった')

    // The drafter gets a send-back notice about the request.
    await actAs(page, 'E2E A3 起案者')
    const notice = await openOnlyNotice(page)
    await expect(notice).toContainText('差し戻し')
    await expect(notice.getByRole('link', { name: '稟議 #6225 を開く' })).toBeVisible()
  })

  test('A4: 承認者が否決する', { tag: '@UC-026' }, async ({ page }) => {
    await page.goto('/')
    await actAs(page, 'E2E A4 承認 1段目')
    await openAssigned(page, 'E2E 否決する稟議')

    await decide(page, '否決', '今回は見送ります')

    // The request is rejected, and the later approver is skipped.
    await expect(recorded(page)).toContainText('否決')
    await expectDecision(page, 'E2E A4 承認 1段目', '否決', '今回は見送ります')
    await expectDecision(page, 'E2E A4 承認 2段目', '飛ばした')
    // The report step is kept, not skipped; UC-030 BR-004 shows it as not reported once the round ended.
    await expectDecision(page, 'E2E A4 報告先', '報告されなかった')

    // The drafter gets a rejection notice about the request.
    await actAs(page, 'E2E A4 起案者')
    const notice = await openOnlyNotice(page)
    await expect(notice).toContainText('否決')
    await expect(notice.getByRole('link', { name: '稟議 #6226 を開く' })).toBeVisible()
  })

  test('A5: コメントがない', { tag: '@UC-026' }, async ({ page }) => {
    const user = 'E2E A5 承認者'
    await page.goto('/')
    await actAs(page, user)
    await openAssigned(page, 'E2E コメントを忘れる稟議')
    const before = await stepOf(page, user).textContent()

    await decide(page, '差し戻し', '')

    // Sending back and rejecting need a comment; nothing is recorded.
    await expect(page.getByText(/差し戻しと否決には.*コメント/)).toBeVisible()
    await expect(page.getByLabel(/^コメント/)).toHaveAttribute('aria-invalid', 'true')
    await expect(recorded(page)).toHaveCount(0)
    await expect(stepOf(page, user)).toHaveText(before ?? '')

    // The use case continues at step 3.
    await page.getByLabel(/^コメント/).fill('条件を見直してください')
    await page.getByRole('button', { name: '判断を確定する' }).click()
    await expect(recorded(page)).toContainText(/差し戻/)
    await expectDecision(page, user, '差し戻し', '条件を見直してください')
  })

  test('A6: 判断の間に稟議が変わった', { tag: '@UC-026' }, async ({ page, context }) => {
    const user = 'E2E A6 承認 1段目'
    const title = 'E2E 二つの画面で開く稟議'
    await page.goto('/')
    await actAs(page, user)
    await openAssigned(page, title)

    // The same approver approves the request in a second window of the same browser.
    const second = await context.newPage()
    await second.goto('/')
    await openAssigned(second, title)
    await decide(second, '承認', '先に承認します')
    await expect(recorded(second)).toContainText('承認中')

    // The first window still shows the request as it was opened.
    await decide(page, '否決', '見送ります')

    // Nothing is recorded, and the approver is told another operation changed the request.
    await expect(page.getByRole('alert')).toContainText('別の操作')
    await expect(recorded(page)).toHaveCount(0)

    // The use case continues at step 2: the request as it is now.
    await page.getByRole('button', { name: '開き直す' }).click()
    await expectDecision(page, user, '承認', '先に承認します')
    await expect(stepOf(page, user).getByRole('cell', { name: '見送ります' })).toHaveCount(0)
  })

  test('A7: 承認者が判断をやめる', { tag: '@UC-026' }, async ({ page }) => {
    const user = 'E2E A7 承認者'
    const title = 'E2E 判断をやめる稟議'
    await page.goto('/')
    await actAs(page, user)
    await openAssigned(page, title)
    const before = await stepOf(page, user).textContent()

    await page.getByRole('radio', { name: '承認', exact: true }).check()
    await page.getByLabel(/^コメント/).fill('まだ考え中')
    // Leaves without confirming.
    await openMenu(page, '稟議')

    // The input is discarded; the request still waits for this approver's decision.
    await openAssigned(page, title)
    await expect(page.getByRole('radio', { name: '承認', exact: true })).not.toBeChecked()
    await expect(page.getByLabel(/^コメント/)).toHaveValue('')
    await expect(stepOf(page, user)).toHaveText(before ?? '')
  })

  test('A8: 業務が承認の結果を処理できない', { tag: '@UC-026' }, async ({ page }) => {
    const user = 'E2E A8 承認者'
    const title = 'E2E 業務が処理できない組成の稟議'
    await page.goto('/')
    await actAs(page, user)
    await openAssigned(page, title)
    const before = await stepOf(page, user).textContent()

    // The final approval of a formation request whose facility the business cannot fix.
    await decide(page, '承認', '')

    // The reason the business cannot take it (the specification does not word it), and nothing recorded.
    await expect(page.getByRole('alert')).toHaveText(/\S/)
    await expect(recorded(page)).toHaveCount(0)

    // The request stays in approval, waiting for this approver.
    await openMenu(page, '稟議')
    await expect(
      page.getByRole('region', { name: 'あなたの判断を待っている稟議' }).getByRole('row').filter({ hasText: title }),
    ).toContainText('承認中')
    await openAssigned(page, title)
    await expect(stepOf(page, user)).toHaveText(before ?? '')
  })
})
