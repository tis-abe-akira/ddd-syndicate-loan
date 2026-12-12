// UC-018 ドローダウンを実行する (docs/use_cases/UC-018-ドローダウンを実行する.md): what the lead bank's user sees in the
// browser, from the drawdown requested on the facility (or the notice that the answers are complete) to the loan's
// share pie and repayment schedule. The business rules themselves are tested in the API layer
// (UC018ExecuteDrawdownApiTest), the schedule's figures also in the domain (RepaymentScheduleTest).
//
// Test data: backend/src/test/resources/db/migration/R__uc018_execute_drawdown.sql, the 'UC018 E2E' organizations.
// Every test has a deal, a facility and a drawdown of its own. The E2E backend's business "today" is pinned to
// 2026-12-03, a Thursday (TestSyndicateLoanApplication), so the drawdowns that can be executed (main scenario, A6, A7,
// A8) are dated that day whatever day the suite runs on (BR-002: on a weekend or a holiday they could not be), and
// the others are dated in 2040 or on a day already past. The drawdowns that can be executed differ in their amount,
// and the others in their date, so a test finds its own notices by them. An execution or a cancellation cannot be
// undone, so there is no afterEach cleanup: every run starts a fresh database (playwright.config.ts).
import { expect, test, type Locator, type Page } from '@playwright/test'

const LEAD_BANK = 'UC018 E2E リード銀行'
const A_BANK = 'UC018 E2E 参加行A'
const B_BANK = 'UC018 E2E 参加行B'
const BORROWER = 'UC018 E2E 借り手'
const LEAD = 'E2E リード担当'
const OTHER_LEAD = 'E2E リード担当2'
const A = 'E2E 参加行A担当'
const B = 'E2E 参加行B担当'
const B_MANAGER = 'E2E 参加行B課長'
const BORROWER_USER = 'E2E 借り手担当'

/** Until login (UC-006) the user picks who they act as in the top bar, as a person does. */
async function actAs(page: Page, user: string, organization: string) {
  await page.getByLabel('操作する利用者(開発用)').selectOption({ label: `${organization} / ${user}` })
}

async function openMenu(page: Page, item: '稟議' | 'お知らせ') {
  await page.getByRole('navigation', { name: 'メニュー' }).getByRole('link', { name: item }).click()
  await expect(page.getByRole('heading', { level: 1, name: item })).toBeVisible()
}

/** UC-016: the lead opens the deal's fixed facility and its drawdown request. */
async function openFacility(page: Page, dealId: number) {
  await page.getByRole('link', { name: 'シンジケートローン' }).click()
  await page.getByLabel('融資案件の番号').fill(String(dealId))
  await page.getByRole('button', { name: '組成を始める' }).click()
  await page.getByRole('link', { name: 'ドローダウンを依頼する' }).click()
  await expect(page.getByRole('heading', { level: 1, name: 'ドローダウンの依頼' })).toBeVisible()
}

/** UC-016 A2: the drawdown requested on the facility. */
function requestedOnFacility(page: Page) {
  return page.getByRole('status').filter({ hasText: '依頼中のドローダウンがあります' })
}

/** Step 1: the lead starts the execution of the drawdown requested on the facility (UC-016 A2). */
async function openExecution(page: Page, dealId: number) {
  await openFacility(page, dealId)
  await requestedOnFacility(page).getByRole('link', { name: 'ドローダウンの実行を開く' }).click()
  await expect(page.getByRole('heading', { level: 1, name: 'ドローダウンの実行' })).toBeVisible()
}

/** Step 2: a participant's row of the confirmed contributions (participant, requested, answer, confirmed). */
function contribution(page: Page, bank: string) {
  return page.getByRole('region', { name: '確定した拠出額', exact: true }).getByRole('row').filter({ hasText: bank })
}

/** Step 2: the total of the confirmed contributions. */
function confirmedTotal(page: Page) {
  return page.getByRole('region', { name: '確定した拠出額', exact: true }).getByRole('row').filter({ hasText: '合計' })
}

function status(page: Page, text: string) {
  return page.getByRole('status').filter({ hasText: text })
}

function executeButton(page: Page) {
  return page.getByRole('button', { name: '実行を確定する' })
}

/** A3, A5, A6: the lead cancels the drawdown and confirms it. */
async function cancel(page: Page) {
  await page.getByRole('button', { name: 'ドローダウンを取り消す' }).click()
  await page.getByRole('group', { name: '取り消しの確定' }).getByRole('button', { name: '取り消しを確定する' }).click()
  await expect(status(page, 'ドローダウンを取り消しました。')).toBeVisible()
  await expect(status(page, 'ドローダウンは取り消し済みです。')).toBeVisible()
  await expect(executeButton(page)).toHaveCount(0)
  await expect(page.getByRole('button', { name: 'ドローダウンを取り消す' })).toHaveCount(0)
}

/** A row of a table, by a cell's text. */
function row(table: Locator, text: string) {
  return table.getByRole('row').filter({ hasText: text })
}

/** Step 8: the loan's share pie, a participant's share or the principal balance in its second column. */
function loanShare(page: Page, name: string) {
  return row(page.getByRole('region', { name: 'ローンのシェアパイ' }), name).getByRole('cell').nth(1)
}

function schedule(page: Page) {
  return page.getByRole('region', { name: '返済予定表' })
}

/** The notices of the acting user whose text has every one of the given parts. */
async function notices(page: Page, ...parts: string[]) {
  await openMenu(page, 'お知らせ')
  return parts.reduce((rows, part) => rows.filter({ hasText: part }), page.getByRole('row'))
}

/** The business "today" of the E2E backend (TestSyndicateLoanApplication), as the API and the screen show it. */
const today = { iso: '2026-12-03', label: '2026年12月3日' }

const DATE = /^\d{4}年\d{1,2}月\d{1,2}日$/

test.describe('UC-018: ドローダウンを実行する', () => {
  test('main scenario - the lead bank executes the drawdown into the loan and gets its repayment schedule', { tag: '@UC-018' }, async ({ page }) => {
    await page.goto('/')
    await actAs(page, LEAD, LEAD_BANK)

    // Step 1: from the drawdown requested on the facility (UC-016 A2).
    await openExecution(page, 18701)

    // Step 2: each participant's confirmed contribution and their total, which is the amount drawn.
    const terms = page.getByRole('region', { name: 'ドローダウンの条件' })
    await expect(terms).toContainText('10,000,000 円')
    await expect(terms).toContainText(`実行日 ${today.label}`)
    await expect(terms).toContainText('返済期間 12 か月')
    await expect(terms).toContainText('元利均等返済')
    await expect(contribution(page, A_BANK).getByRole('cell')).toHaveText([A_BANK, '5,000,000 円', '応諾', '5,000,000 円'])
    await expect(contribution(page, B_BANK).getByRole('cell')).toHaveText([B_BANK, '3,000,000 円', '応諾', '3,000,000 円'])
    await expect(contribution(page, LEAD_BANK).getByRole('cell')).toHaveText([LEAD_BANK, '2,000,000 円', '応諾', '2,000,000 円'])
    await expect(confirmedTotal(page)).toContainText('10,000,000 円')

    // Steps 3 to 7.
    await executeButton(page).click()
    await expect(status(page, 'ドローダウンを実行しました。')).toBeVisible()

    // Step 8, BR-003, BR-004: the facility's loan (A 40,000,000 / B 20,000,000 / lead 10,000,000 before) gains each
    // confirmed contribution, and its principal balance the amount drawn.
    await expect(loanShare(page, A_BANK)).toHaveText('45,000,000 円')
    await expect(loanShare(page, B_BANK)).toHaveText('23,000,000 円')
    await expect(loanShare(page, LEAD_BANK)).toHaveText('12,000,000 円')
    await expect(loanShare(page, '元本の残高')).toHaveText('80,000,000 円')

    // Step 8, BR-005: 12 equal payments of 10,000,000 at 1.2% a year (a month's rate 0.1%), the payment
    // 10,000,000 × 0.001 × 1.001^12 ÷ (1.001^12 − 1) rounded up; BR-008: the principal adds up to the amount drawn.
    const rows = schedule(page).getByRole('row')
    await expect(rows).toHaveCount(1 + 12 + 1)
    await expect(rows.nth(1).getByRole('cell')).toHaveText(['1', DATE, '828,760 円', '10,000 円', '838,760 円'])
    await expect(rows.nth(12).getByRole('cell').first()).toHaveText('12')
    await expect(row(schedule(page), '合計').getByRole('cell').nth(1)).toHaveText('10,000,000 円')

    // Success postconditions: the drawdown stays executed, and the facility has no requested drawdown any more.
    await page.reload()
    await expect(loanShare(page, '元本の残高')).toHaveText('80,000,000 円')
    await expect(executeButton(page)).toHaveCount(0)
    await openFacility(page, 18701)
    await expect(requestedOnFacility(page)).toHaveCount(0)
    await expect(page.getByRole('button', { name: '依頼を確定する' })).toBeVisible()

    // Step 7: the borrower and every participant get a notice.
    const executed = `ドローダウン(実行日 ${today.iso})が実行されました。`
    await actAs(page, BORROWER_USER, BORROWER)
    const borrowerNotice = await notices(page, executed, '引き出した額は 10,000,000 円です。')
    await expect(borrowerNotice).toHaveCount(1)
    // #104: the borrower's repayment schedule (UC-008) is not built, so the notice opens nothing; it never offers
    // the participants' contribution request.
    await borrowerNotice.getByRole('button', { name: '開く' }).click()
    await expect(page.getByRole('status').filter({ hasText: executed })).toBeVisible()
    await expect(page.getByRole('status').getByRole('link')).toHaveCount(0)
    await actAs(page, A, A_BANK)
    await expect(await notices(page, executed, '引き出した額 10,000,000 円のうち、貴社の拠出額は 5,000,000 円です。')).toHaveCount(1)
    await actAs(page, B, B_BANK)
    await expect(await notices(page, executed, '引き出した額 10,000,000 円のうち、貴社の拠出額は 3,000,000 円です。')).toHaveCount(1)
  })

  test('trigger - the lead bank opens the execution from the notice that the answers are complete', { tag: '@UC-018' }, async ({ page }) => {
    const title = 'ドローダウン #18902(実行日 2040-06-04)への拠出の回答'
    await page.goto('/')

    // UC-017 BR-003: the approval of the last answer confirms it (UC-026), and the answers are complete.
    await actAs(page, B_MANAGER, B_BANK)
    await openMenu(page, '稟議')
    await page.getByRole('region', { name: 'あなたの判断を待っている稟議' }).getByRole('link', { name: title }).click()
    await page.getByRole('radio', { name: '承認', exact: true }).check()
    await page.getByLabel(/^コメント/).fill('承認します')
    await page.getByRole('button', { name: '判断を確定する' }).click()
    await expect(page.getByRole('status').filter({ hasText: '判断を記録しました' })).toContainText('承認済')

    // Trigger: the lead bank's user gets the notice and opens the execution from it.
    await actAs(page, LEAD, LEAD_BANK)
    const notice = await notices(page, '2040-06-04', '拠出の回答がそろいました。')
    await expect(notice).toHaveCount(1)
    await expect(notice).toContainText('確定した拠出額の合計は 10,000,000 円、引き出す額は 10,000,000 円です。')
    await notice.getByRole('button', { name: '開く' }).click()
    await page.getByRole('status').getByRole('link', { name: 'ドローダウン #18902 の実行を開く' }).click()
    await expect(page.getByRole('heading', { level: 1, name: 'ドローダウンの実行' })).toBeVisible()

    // Step 2: the answer just confirmed is among the confirmed contributions.
    await expect(contribution(page, B_BANK).getByRole('cell')).toHaveText([B_BANK, '3,000,000 円', '応諾', '3,000,000 円'])
    await expect(confirmedTotal(page)).toContainText('10,000,000 円')
    // Its drawdown date is in 2040 (A4).
    await expect(status(page, '実行日の当日に実行できます。')).toBeVisible()
  })

  test('A1: 未確定の回答がある', { tag: '@UC-018' }, async ({ page }) => {
    await page.goto('/')
    await actAs(page, LEAD, LEAD_BANK)
    await openExecution(page, 18703)

    // The participant whose answer is not confirmed; the drawdown cannot be executed.
    await expect(status(page, '拠出の回答が確定していない')).toHaveText(
      `拠出の回答が確定していない参加金融機関があります: ${B_BANK}`,
    )
    await expect(contribution(page, B_BANK).getByRole('cell')).toHaveText([B_BANK, '3,000,000 円', '未回答', '—'])
    await expect(executeButton(page)).toHaveCount(0)
  })

  test('A1: 回答の稟議が否決された参加金融機関に、依頼額を指定し直す', { tag: '@UC-018' }, async ({ page }) => {
    await page.goto('/')
    await actAs(page, LEAD, LEAD_BANK)
    await openExecution(page, 18711)

    // A1 step 1: B's answer is not confirmed, its approval having been rejected (UC-017 BR-003).
    await expect(status(page, '拠出の回答が確定していない')).toHaveText(
      `拠出の回答が確定していない参加金融機関があります: ${B_BANK}。回答の稟議が否決されたか差し戻された参加金融機関があります: ${B_BANK}。依頼額を指定し直すか、ドローダウンを取り消してください。`,
    )
    await expect(contribution(page, B_BANK).getByRole('cell')).toHaveText([
      B_BANK, '3,000,000 円', '未回答(回答の稟議が否決か差し戻し)', '—',
    ])
    await expect(executeButton(page)).toHaveCount(0)

    // A1 step 2, BR-011: the amounts requested now change nothing.
    const form = page.getByRole('form', { name: '拠出の依頼額の指定し直し' })
    const respecify = form.getByRole('button', { name: '依頼額を指定し直す' })
    await respecify.click()
    await expect(status(page, '何も変えていません。')).toBeVisible()
    await expect(contribution(page, B_BANK).getByRole('cell')).toHaveText([
      B_BANK, '3,000,000 円', '未回答(回答の稟議が否決か差し戻し)', '—',
    ])

    // A1 step 2, BR-011: B's 1,000,000, the lead's 4,000,000 and A's confirmed 5,000,000 make 10,000,000.
    await form.getByLabel(B_BANK, { exact: true }).fill('1000000')
    await form.getByLabel(LEAD_BANK, { exact: true }).fill('4000000')
    await respecify.click()
    await expect(status(page, '拠出の依頼額を指定し直しました。')).toBeVisible()
    await expect(contribution(page, B_BANK).getByRole('cell')).toHaveText([B_BANK, '1,000,000 円', '未回答', '—'])
    await expect(contribution(page, LEAD_BANK).getByRole('cell')).toHaveText([LEAD_BANK, '4,000,000 円', '未回答', '—'])
    await expect(contribution(page, A_BANK).getByRole('cell')).toHaveText([A_BANK, '5,000,000 円', '応諾', '5,000,000 円'])
    // No answer is stuck any more, so the amounts wait for the answers (A1).
    await expect(form).toHaveCount(0)

    // A2 step 4 (UC-016 BR-010): B gets the contribution request and can answer it again; the lead bank gets none.
    await expect(await notices(page, '2040-06-11')).toHaveCount(0)
    await actAs(page, B, B_BANK)
    const notice = await notices(page, '2040-06-11')
    await expect(notice).toHaveCount(1)
    await notice.getByRole('button', { name: '開く' }).click()
    await page.getByRole('status').getByRole('link', { name: /への拠出の依頼を開く$/ }).click()
    await expect(page.getByRole('heading', { level: 1, name: 'ドローダウンへの拠出の回答' })).toBeVisible()
    await expect(page.getByRole('group', { name: '自社への拠出の依頼額' })).toContainText('1,000,000 円')
    await expect(page.getByRole('button', { name: '回答の稟議を起案する' })).toBeVisible()
  })

  test('A2: 拠出の合計が合わず、依頼額を指定し直す', { tag: '@UC-018' }, async ({ page }) => {
    await page.goto('/')
    await actAs(page, LEAD, LEAD_BANK)
    await openExecution(page, 18704)

    // A2 step 1: A's increase 3,000,000 and B's decline fall 3,000,000 short of 6,000,000.
    await expect(status(page, '確定した拠出額の合計が')).toHaveText(
      '確定した拠出額の合計が、引き出す額に 3,000,000 円 足りません。依頼額を指定し直すか、ドローダウンを取り消してください。',
    )
    await expect(executeButton(page)).toHaveCount(0)

    // A2 step 2: the requested amounts, from those requested now.
    const form = page.getByRole('form', { name: '拠出の依頼額の指定し直し' })
    const aAmount = form.getByLabel(A_BANK, { exact: true })
    const bAmount = form.getByLabel(B_BANK, { exact: true })
    await expect(aAmount).toHaveValue('2000000')
    await expect(bAmount).toHaveValue('4000000')
    const respecify = form.getByRole('button', { name: '依頼額を指定し直す' })

    // A2 step 3, BR-011: B's amount over its contribution room (its facility share 10,000,000, no loan).
    await bAmount.fill('10000001')
    await respecify.click()
    await expect(bAmount).toHaveAttribute('aria-invalid', 'true')
    await expect(bAmount).toHaveAccessibleDescription(/10,000,000 円/)

    // A2 step 3, BR-011: A's confirmed 3,000,000 (unchanged) and B's 2,000,000 are not the amount drawn.
    await bAmount.fill('2000000')
    await respecify.click()
    await expect(form.getByRole('alert')).toHaveText(/\S/)
    await expect(contribution(page, B_BANK).getByRole('cell')).toHaveText([B_BANK, '4,000,000 円', '辞退', '0 円'])

    // A2 step 2 again: A's confirmed 3,000,000 and B's 3,000,000 make 6,000,000.
    await bAmount.fill('3000000')
    await respecify.click()

    // A2 step 4: B's answer is pending again; A's stays confirmed. The drawdown now waits for B (A1).
    await expect(status(page, '拠出の依頼額を指定し直しました。')).toBeVisible()
    await expect(contribution(page, B_BANK).getByRole('cell')).toHaveText([B_BANK, '3,000,000 円', '未回答', '—'])
    await expect(contribution(page, A_BANK).getByRole('cell')).toHaveText([A_BANK, '2,000,000 円', '増額', '3,000,000 円'])
    await expect(status(page, '拠出の回答が確定していない')).toHaveText(
      `拠出の回答が確定していない参加金融機関があります: ${B_BANK}`,
    )

    // A2 step 4: B gets the contribution request, and can answer it again (UC-017).
    await actAs(page, B, B_BANK)
    const notice = await notices(page, '2040-06-06')
    await expect(notice).toHaveCount(1)
    await notice.getByRole('button', { name: '開く' }).click()
    await page.getByRole('status').getByRole('link', { name: /への拠出の依頼を開く$/ }).click()
    await expect(page.getByRole('heading', { level: 1, name: 'ドローダウンへの拠出の回答' })).toBeVisible()
    await expect(page.getByRole('group', { name: '自社への拠出の依頼額' })).toContainText('3,000,000 円')
    await expect(page.getByRole('button', { name: '回答の稟議を起案する' })).toBeVisible()
  })

  test('A3: 拠出の合計が合わず、ドローダウンを取り消す', { tag: '@UC-018' }, async ({ page }) => {
    await page.goto('/')
    await actAs(page, LEAD, LEAD_BANK)
    await openExecution(page, 18705)
    await expect(status(page, '確定した拠出額の合計が')).toContainText('引き出す額に 3,000,000 円 足りません。')

    // A3 step 1: the drawdown is cancelled.
    await cancel(page)
    await expect(page.getByRole('form', { name: '拠出の依頼額の指定し直し' })).toHaveCount(0)

    // A3 step 1: every participant gets a notice.
    await actAs(page, A, A_BANK)
    await expect(await notices(page, 'ドローダウン(実行日 2040-06-07、引き出す額 6,000,000 円)が取り消されました。')).toHaveCount(1)
    await actAs(page, B, B_BANK)
    await expect(await notices(page, 'ドローダウン(実行日 2040-06-07、引き出す額 6,000,000 円)が取り消されました。')).toHaveCount(1)
  })

  test('A4: 実行日より前', { tag: '@UC-018' }, async ({ page }) => {
    await page.goto('/')
    await actAs(page, LEAD, LEAD_BANK)
    await openExecution(page, 18706)

    // Every answer is confirmed and adds up, but the drawdown date is still to come (BR-002).
    await expect(confirmedTotal(page)).toContainText('10,000,000 円')
    await expect(status(page, '実行日(')).toHaveText(
      '実行日(2040年6月8日)より前のため、まだ実行できません。実行日の当日に実行できます。',
    )
    await expect(executeButton(page)).toHaveCount(0)
  })

  test('A5: 実行日を過ぎた', { tag: '@UC-018' }, async ({ page }) => {
    await page.goto('/')
    await actAs(page, LEAD, LEAD_BANK)
    await openExecution(page, 18707)

    // A5 step 1 (BR-010): past its drawdown date, the drawdown can only be cancelled.
    await expect(status(page, '実行日(')).toHaveText('実行日(2026年11月16日)を過ぎたため、実行できません。取り消すだけです。')
    await expect(executeButton(page)).toHaveCount(0)

    // A5 steps 2, 3.
    await cancel(page)
    await actAs(page, A, A_BANK)
    await expect(await notices(page, 'ドローダウン(実行日 2026-11-16、引き出す額 10,000,000 円)が取り消されました。')).toHaveCount(1)
  })

  test('A6: 担当者が実行せずに取り消す', { tag: '@UC-018' }, async ({ page }) => {
    await page.goto('/')
    await actAs(page, LEAD, LEAD_BANK)
    await openExecution(page, 18708)
    await expect(executeButton(page)).toBeVisible()

    // The lead may still step back from the cancellation before confirming it.
    await page.getByRole('button', { name: 'ドローダウンを取り消す' }).click()
    await page.getByRole('group', { name: '取り消しの確定' }).getByRole('button', { name: '取り消さない' }).click()
    await expect(page.getByRole('group', { name: '取り消しの確定' })).toHaveCount(0)
    await expect(executeButton(page)).toBeVisible()

    // A6 step 1: instead of executing, the lead cancels; nothing is drawn.
    await cancel(page)
    await expect(page.getByRole('region', { name: 'ローンのシェアパイ' })).toHaveCount(0)
    await actAs(page, A, A_BANK)
    await expect(
      await notices(page, `ドローダウン(実行日 ${today.iso}、引き出す額 7,000,000 円)が取り消されました。`),
    ).toHaveCount(1)
  })

  test('A7: 実行の間に別の操作がローンを変えた', { tag: '@UC-018' }, async ({ page, browser, baseURL }) => {
    await page.goto('/')
    await actAs(page, LEAD, LEAD_BANK)
    await openExecution(page, 18709)
    await expect(executeButton(page)).toBeVisible()

    // Meanwhile another user of the lead bank, in a browser of their own, executes the same drawdown.
    const other = await browser.newContext({ baseURL })
    try {
      const otherPage = await other.newPage()
      await otherPage.goto('/')
      await actAs(otherPage, OTHER_LEAD, LEAD_BANK)
      await openExecution(otherPage, 18709)
      await executeButton(otherPage).click()
      await expect(status(otherPage, 'ドローダウンを実行しました。')).toBeVisible()
    } finally {
      await other.close()
    }

    // A7 step 1: nothing changes, and the lead is told the drawdown was changed by another operation.
    await executeButton(page).click()
    await expect(page.getByRole('alert').filter({ hasText: /\S/ })).toContainText('別の操作で変わりました')
    await expect(page.getByRole('region', { name: 'ローンのシェアパイ' })).toHaveCount(0)

    // A7 step 2: step 2 again shows the drawdown executed once (NFR-002): the loan holds each contribution once,
    // and the schedule's principal adds up to the amount drawn once.
    await page.getByRole('button', { name: '最新の内容を読み直す' }).click()
    await expect(loanShare(page, A_BANK)).toHaveText('3,000,000 円')
    await expect(loanShare(page, B_BANK)).toHaveText('2,000,000 円')
    await expect(loanShare(page, LEAD_BANK)).toHaveText('1,000,000 円')
    await expect(loanShare(page, '元本の残高')).toHaveText('6,000,000 円')
    await expect(schedule(page).getByRole('row')).toHaveCount(1 + 12 + 1)
    await expect(row(schedule(page), '合計').getByRole('cell').nth(1)).toHaveText('6,000,000 円')
    await expect(executeButton(page)).toHaveCount(0)
  })

  test('A8: 担当者が実行をやめる', { tag: '@UC-018' }, async ({ page }) => {
    await page.goto('/')
    await actAs(page, LEAD, LEAD_BANK)
    await openExecution(page, 18710)
    await expect(executeButton(page)).toBeVisible()

    // A8 step 1: the screen closes, back to the facility, where the drawdown is still requested.
    await page.getByRole('link', { name: '実行をやめる' }).click()
    await expect(page.getByRole('heading', { level: 1, name: 'ドローダウンの依頼' })).toBeVisible()
    await expect(requestedOnFacility(page)).toContainText('8,000,000 円')

    // Nothing changed: the drawdown can still be executed, with the same contributions.
    await requestedOnFacility(page).getByRole('link', { name: 'ドローダウンの実行を開く' }).click()
    await expect(executeButton(page)).toBeVisible()
    await expect(contribution(page, A_BANK).getByRole('cell')).toHaveText([A_BANK, '4,000,000 円', '応諾', '4,000,000 円'])
    await expect(confirmedTotal(page)).toContainText('8,000,000 円')
  })

  test('A9: 返済予定表を作れない', { tag: '@UC-018' }, async ({ page }) => {
    await page.goto('/')
    await actAs(page, LEAD, LEAD_BANK)
    await openExecution(page, 18713)

    // A9 step 1 (BR-005): 600 monthly payments of 100,000 yen at 0% are 167 yen each (100,000 ÷ 600 rounded up),
    // which repay the principal by the 599th, before the last; the screen says so before the drawdown date.
    await expect(confirmedTotal(page)).toContainText('100,000 円')
    await expect(status(page, '返済予定表を作れません')).toHaveText(
      'この返済期間と年利では、最終回より前に元本の残りがなくなるため、返済予定表を作れません。実行できません。',
    )
    await expect(executeButton(page)).toHaveCount(0)
    await expect(page.getByRole('form', { name: '拠出の依頼額の指定し直し' })).toHaveCount(0)
    await expect(page.getByRole('region', { name: 'ローンのシェアパイ' })).toHaveCount(0)
  })

  test('A10: 実行日が銀行営業日でなくなった', { tag: '@UC-018' }, async ({ page }) => {
    await page.goto('/')
    await actAs(page, LEAD, LEAD_BANK)
    await openExecution(page, 18712)

    // A10 step 1 (BR-002): 2040-06-12 became a holiday after the request; the drawdown can only be cancelled.
    await expect(confirmedTotal(page)).toContainText('10,000,000 円')
    await expect(status(page, '実行日(')).toHaveText(
      '実行日(2040年6月12日)が銀行営業日でなくなったため、実行できません。取り消すだけです。',
    )
    await expect(executeButton(page)).toHaveCount(0)
    await expect(page.getByRole('form', { name: '拠出の依頼額の指定し直し' })).toHaveCount(0)

    // A10 steps 2, 3.
    await cancel(page)
    await actAs(page, A, A_BANK)
    await expect(await notices(page, 'ドローダウン(実行日 2040-06-12、引き出す額 10,000,000 円)が取り消されました。')).toHaveCount(1)
    await actAs(page, B, B_BANK)
    await expect(await notices(page, 'ドローダウン(実行日 2040-06-12、引き出す額 10,000,000 円)が取り消されました。')).toHaveCount(1)
  })

  test('precondition - a user of a participant bank cannot open the execution', { tag: '@UC-018' }, async ({ page }) => {
    // The address of the A4 drawdown, which its lead bank's user opens.
    await page.goto('/')
    await actAs(page, LEAD, LEAD_BANK)
    await page.goto('/drawdowns/18906/execution')
    await expect(page.getByRole('heading', { level: 1, name: 'ドローダウンの実行' })).toBeVisible()
    await expect(confirmedTotal(page)).toContainText('10,000,000 円')

    // NFR-007: to a participant bank's user, the drawdown of a facility whose lead bank is another organization is
    // not found. The UI offers no way there, so the user enters the address.
    await actAs(page, A, A_BANK)
    await page.goto('/drawdowns/18906/execution')
    await expect(page.getByText(/ドローダウンが見つかりません。/)).toBeVisible()
    await expect(page.getByRole('heading', { level: 1, name: 'ドローダウンの実行' })).toHaveCount(0)
    await expect(executeButton(page)).toHaveCount(0)
  })
})
