// UC-019 返済の入金を記録する (docs/use_cases/UC-019-返済の入金を記録する.md): what the lead bank's user sees in the
// browser, from the deal's fixed facility to each participant's principal and interest and the loan's share pie after
// the repayment. The business rules themselves are tested in the API layer (UC019RecordRepaymentApiTest) and the
// domain (LoanRepaymentScheduleTest, RepaymentTest, LoanTest).
//
// Test data: backend/src/test/resources/db/migration/R__uc019_record_repayment.sql, the 'UC019 E2E' organizations.
// Every test has a deal, a facility and a loan of its own. The E2E backend's business "today" is pinned to 2026-12-03
// (TestSyndicateLoanApplication), so the rows due and the dates received are fixed against that day whatever day the
// suite runs on. A repayment cannot be undone, so there is no afterEach cleanup: every run starts a fresh database
// (playwright.config.ts).
//
// A6 (an older row of the same drawdown is unpaid) and A7 (a row not yet due, or already paid) are not reachable from
// the screen: step 2 shows only the oldest unpaid row of each drawdown once it is due (BR-008), and a screen shown
// before another repayment meets A4 first, since every repayment changes the loan. They are tested in the API layer
// only; the answer the screen gives them, offering step 2 again, is tested in the component test.
import { expect, test, type Locator, type Page } from '@playwright/test'

const LEAD_BANK = 'UC019 E2E リード銀行'
const A_BANK = 'UC019 E2E 参加行A'
const B_BANK = 'UC019 E2E 参加行B'
const LEAD = 'E2E リード担当'
const OTHER_LEAD = 'E2E リード担当2'
const LEAD_ADMIN = 'E2E リード管理者'
const A = 'E2E 参加行A担当'

/** Until login (UC-006) the user picks who they act as in the top bar, as a person does. */
async function actAs(page: Page, user: string, organization: string) {
  await page.getByLabel('操作する利用者(開発用)').selectOption({ label: `${organization} / ${user}` })
}

/** UC-015: the lead opens the deal's fixed facility. */
async function openFacility(page: Page, dealId: number) {
  await page.getByRole('link', { name: 'シンジケートローン' }).click()
  await page.getByLabel('融資案件の番号').fill(String(dealId))
  await page.getByRole('button', { name: '組成を始める' }).click()
  await expect(page.getByRole('heading', { level: 1, name: 'ファシリティの組成' })).toBeVisible()
}

/** Step 1: the lead starts recording a repayment of the facility's loan. */
async function openRepayment(page: Page, dealId: number) {
  await openFacility(page, dealId)
  await page.getByRole('link', { name: '返済の入金を記録する' }).click()
  await expect(page.getByRole('heading', { level: 1, name: '返済の入金の記録' })).toBeVisible()
}

/** Step 2: the rows to record, as their radio buttons, in the order shown. */
function dueRows(page: Page) {
  return page.getByRole('group', { name: /入金を記録する返済予定表の行/ }).getByRole('radio')
}

/** Step 3: the row chosen, the date received (today unless given) and the amount; step 4: confirming. */
async function record(page: Page, row: string, amount: string, receivedOn?: string) {
  await page.getByRole('radio', { name: row, exact: true }).check()
  if (receivedOn !== undefined) await page.getByLabel('入金日').fill(receivedOn)
  await page.getByLabel('入金額(円)').fill(amount)
  await confirmButton(page).click()
}

function confirmButton(page: Page) {
  return page.getByRole('button', { name: '入金の記録を確定する' })
}

function status(page: Page, text: string) {
  return page.getByRole('status').filter({ hasText: text })
}

/** A1. */
function noRow(page: Page) {
  return status(page, '記録する行がありません。')
}

/** A row of a table, by a cell's text. */
function row(table: Locator, text: string) {
  return table.getByRole('row').filter({ hasText: text })
}

function loanSharePie(page: Page) {
  return page.getByRole('region', { name: 'ローンのシェアパイ' })
}

/** The loan's share pie, a participant's share or the principal balance in its second column. */
function loanShare(page: Page, name: string) {
  return row(loanSharePie(page), name).getByRole('cell').nth(1)
}

/** BR-006: the loan's status beside its share pie. */
function loanStatus(page: Page, label: '返済中' | '遅延中' | '完済済み') {
  return loanSharePie(page).getByText(label, { exact: true })
}

/** Step 9: a participant's principal and interest, or their totals. */
function distribution(page: Page, name: string) {
  return row(page.getByRole('region', { name: '各参加金融機関への配分' }), name).getByRole('cell')
}

const today = { iso: '2026-12-03', label: '2026年12月3日' }

test.describe('UC-019: 返済の入金を記録する', () => {
  test('main scenario - the lead bank records a repayment and apportions it by the loan share pie', { tag: '@UC-019' }, async ({ page }) => {
    await page.goto('/')
    await actAs(page, LEAD, LEAD_BANK)

    // Step 1: from the deal's fixed facility.
    await openRepayment(page, 19701)

    // Step 2: the row due 2026-11-05 and unpaid; the second row, due 2026-12-07, is not due yet.
    await expect(dueRows(page)).toHaveCount(1)
    await expect(dueRows(page).first()).toHaveAccessibleName('ドローダウン #19901 第 1 回(返済日 2026年11月5日)')
    await expect(row(page.getByRole('group', { name: /入金を記録する返済予定表の行/ }), '#19901').getByRole('cell')).toHaveText(
      ['', '#19901', '2026年10月5日', '1', '2026年11月5日', '20,000,000 円', '1,000,001 円', '21,000,001 円'],
    )
    await expect(loanStatus(page, '返済中')).toBeVisible()
    await expect(loanShare(page, A_BANK)).toHaveText('49,000,000 円')
    await expect(loanShare(page, '元本の残高')).toHaveText('80,000,000 円')

    // Steps 3, 4: the date received starts at today.
    await expect(page.getByLabel('入金日')).toHaveValue(today.iso)
    await record(page, 'ドローダウン #19901 第 1 回(返済日 2026年11月5日)', '21,000,001')

    // Step 9 (BR-004): the principal and the interest apportioned by the loan's share pie
    // (A 49,000,000 / B 15,000,000 / lead 16,000,000), not the facility's (50% / 30% / 20%).
    await expect(status(page, 'を記録しました。')).toContainText(
      'ドローダウン #19901 第 1 回(返済日 2026年11月5日)の入金 21,000,001 円 を記録しました。',
    )
    await expect(status(page, 'を記録しました。')).toContainText(`入金日 ${today.label}`)
    await expect(distribution(page, A_BANK)).toHaveText([A_BANK, '12,250,000 円', '612,501 円'])
    await expect(distribution(page, B_BANK)).toHaveText([B_BANK, '3,750,000 円', '187,500 円'])
    await expect(distribution(page, LEAD_BANK)).toHaveText([LEAD_BANK, '4,000,000 円', '200,000 円'])
    // NFR-001: to the yen, the row's principal and interest.
    await expect(distribution(page, '合計')).toHaveText(['合計', '20,000,000 円', '1,000,001 円'])
    // Step 9 (BR-005): only the principal comes off each share.
    await expect(page.getByRole('heading', { name: '入金後のローンのシェアパイ' })).toBeVisible()
    await expect(loanShare(page, A_BANK)).toHaveText('36,750,000 円')
    await expect(loanShare(page, B_BANK)).toHaveText('11,250,000 円')
    await expect(loanShare(page, LEAD_BANK)).toHaveText('12,000,000 円')
    await expect(loanShare(page, '元本の残高')).toHaveText('60,000,000 円')
    // Step 8 (BR-006): a row is left, so the loan is still being repaid; no other row is due.
    await expect(loanStatus(page, '返済中')).toBeVisible()
    await expect(noRow(page)).toBeVisible()

    // Success Postconditions: opened again, the loan stands as recorded.
    await openRepayment(page, 19701)
    await expect(noRow(page)).toBeVisible()
    await expect(loanShare(page, A_BANK)).toHaveText('36,750,000 円')
    await expect(loanShare(page, '元本の残高')).toHaveText('60,000,000 円')
  })

  test('BR-008: 返済日の古い行から順に記録する', { tag: '@UC-019' }, async ({ page }) => {
    await page.goto('/')
    await actAs(page, LEAD, LEAD_BANK)
    await openRepayment(page, 19707)

    // Step 2: the oldest unpaid row of each drawdown, by due date; the second row of #19907 is not shown yet.
    await expect(dueRows(page)).toHaveCount(2)
    await expect(dueRows(page).nth(0)).toHaveAccessibleName('ドローダウン #19907 第 1 回(返済日 2026年9月3日)')
    await expect(dueRows(page).nth(1)).toHaveAccessibleName('ドローダウン #19908 第 1 回(返済日 2026年9月4日)')

    await record(page, 'ドローダウン #19907 第 1 回(返済日 2026年9月3日)', '1002000')
    await expect(distribution(page, A_BANK)).toHaveText([A_BANK, '600,000 円', '1,200 円'])
    await expect(distribution(page, B_BANK)).toHaveText([B_BANK, '400,000 円', '800 円'])

    // Back at step 2, the next row of #19907 is shown, after the row of #19908 due earlier.
    await expect(dueRows(page)).toHaveCount(2)
    await expect(dueRows(page).nth(0)).toHaveAccessibleName('ドローダウン #19908 第 1 回(返済日 2026年9月4日)')
    await expect(dueRows(page).nth(1)).toHaveAccessibleName('ドローダウン #19907 第 2 回(返済日 2026年10月5日)')
    // BR-006: rows past their due date are left unpaid, but recording never makes the loan overdue.
    await expect(loanStatus(page, '返済中')).toBeVisible()
    await expect(loanShare(page, '元本の残高')).toHaveText('2,000,000 円')
  })

  test('BR-006: 最後の行の入金で、ローンが完済済みになる', { tag: '@UC-019' }, async ({ page }) => {
    await page.goto('/')
    await actAs(page, LEAD, LEAD_BANK)
    await openRepayment(page, 19708)
    await expect(dueRows(page)).toHaveCount(1)

    await record(page, 'ドローダウン #19909 第 3 回(返済日 2026年9月3日)', '500101')

    // The interest of 100 yen: A 60.00008, B 39.99992; the yen left over goes to the larger fraction (UC-016 BR-005).
    await expect(distribution(page, A_BANK)).toHaveText([A_BANK, '300,001 円', '60 円'])
    await expect(distribution(page, B_BANK)).toHaveText([B_BANK, '200,000 円', '40 円'])
    await expect(status(page, 'を記録しました。')).toContainText('ローンは完済済みになりました。')
    await expect(loanStatus(page, '完済済み')).toBeVisible()
    await expect(loanShare(page, A_BANK)).toHaveText('0 円')
    await expect(loanShare(page, '元本の残高')).toHaveText('0 円')
    await expect(noRow(page)).toBeVisible()
  })

  test('BR-006: 遅延中のローンは、返済日を過ぎた入金のない行がなくなると返済中に戻る', { tag: '@UC-019' }, async ({ page }) => {
    await page.goto('/')
    await actAs(page, LEAD, LEAD_BANK)
    await openRepayment(page, 19709)
    await expect(loanStatus(page, '遅延中')).toBeVisible()

    // The third row, due 2026-11-04, is still past due and unpaid.
    await record(page, 'ドローダウン #19910 第 2 回(返済日 2026年10月5日)', '1002000')
    await expect(status(page, 'を記録しました。')).toBeVisible()
    await expect(loanStatus(page, '遅延中')).toBeVisible()

    // The fourth row left is due today, which is not past.
    await record(page, 'ドローダウン #19910 第 3 回(返済日 2026年11月4日)', '1001500')
    await expect(distribution(page, A_BANK)).toHaveText([A_BANK, '600,000 円', '900 円'])
    await expect(loanStatus(page, '返済中')).toBeVisible()
    await expect(dueRows(page)).toHaveCount(1)
    await expect(dueRows(page).first()).toHaveAccessibleName(`ドローダウン #19910 第 4 回(返済日 ${today.label})`)
    await expect(loanShare(page, '元本の残高')).toHaveText('1,000,000 円')
  })

  test('A1: 記録する行がない', { tag: '@UC-019' }, async ({ page }) => {
    await page.goto('/')
    await actAs(page, LEAD, LEAD_BANK)

    // The first row is due tomorrow, 2026-12-04.
    await openRepayment(page, 19703)
    await expect(noRow(page)).toBeVisible()
    await expect(confirmButton(page)).toHaveCount(0)
    await expect(loanShare(page, '元本の残高')).toHaveText('500,000 円')

    // A1 step 2: the lead goes back to the facility.
    await page.getByRole('link', { name: '融資案件のファシリティに戻る' }).click()
    await expect(page.getByRole('heading', { level: 1, name: 'ファシリティの組成' })).toBeVisible()

    // A facility from which nothing has been drawn has no loan and no row.
    await openRepayment(page, 19710)
    await expect(noRow(page)).toBeVisible()
    await expect(loanSharePie(page)).toHaveCount(0)
  })

  test('A2: 入金額が行の額と違う', { tag: '@UC-019' }, async ({ page }) => {
    await page.goto('/')
    await actAs(page, LEAD, LEAD_BANK)
    await openRepayment(page, 19704)
    const item = 'ドローダウン #19904 第 1 回(返済日 2026年11月5日)'

    // A2 step 1 (BR-001): one yen short of the row's 1,001,000 yen, and one yen over.
    for (const amount of ['1000999', '1001001']) {
      await record(page, item, amount)
      await expect(page.getByRole('alert')).toContainText(
        '入金額が、行の額 1,001,000 円(元本 1,000,000 円、利息 1,000 円)と違います。一部入金と超過の入金は記録できません。',
      )
      await expect(status(page, 'を記録しました。')).toHaveCount(0)
    }

    // Failure Postconditions: nothing recorded.
    await openRepayment(page, 19704)
    await expect(dueRows(page)).toHaveCount(1)
    await expect(loanShare(page, A_BANK)).toHaveText('600,000 円')
    await expect(loanShare(page, '元本の残高')).toHaveText('1,000,000 円')
  })

  test('A3: 入金日が正しくない', { tag: '@UC-019' }, async ({ page }) => {
    await page.goto('/')
    await actAs(page, LEAD, LEAD_BANK)
    await openRepayment(page, 19705)
    const item = 'ドローダウン #19905 第 1 回(返済日 2026年11月5日)'

    // A3 step 1 (BR-003): tomorrow.
    await record(page, item, '501000', '2026-12-04')
    await expect(page.getByLabel('入金日')).toHaveAccessibleDescription(`入金日は今日(${today.iso})以前にしてください。`)
    await expect(status(page, 'を記録しました。')).toHaveCount(0)

    // The day before the row's due date, 2026-11-05 (the drawdown was executed on 2026-10-05).
    await page.getByLabel('入金日').fill('2026-11-04')
    await confirmButton(page).click()
    await expect(page.getByLabel('入金日')).toHaveAccessibleDescription(
      '入金日は選んだ行の返済日(2026-11-05)以降にしてください。',
    )
    await expect(status(page, 'を記録しました。')).toHaveCount(0)
    await expect(loanShare(page, '元本の残高')).toHaveText('1,000,000 円')

    // A3 step 2: back at step 3, the row and the amount entered are kept; the due date itself is accepted.
    await expect(page.getByRole('radio', { name: item })).toBeChecked()
    await expect(page.getByLabel('入金額(円)')).toHaveValue('501000')
    await page.getByLabel('入金日').fill('2026-11-05')
    await confirmButton(page).click()
    await expect(status(page, 'を記録しました。')).toContainText('入金日 2026年11月5日')
    await expect(distribution(page, A_BANK)).toHaveText([A_BANK, '300,000 円', '600 円'])
    await expect(loanShare(page, '元本の残高')).toHaveText('500,000 円')
  })

  test('A4: 記録の間に同じ行が記録された', { tag: '@UC-019' }, async ({ page, browser, baseURL }) => {
    await page.goto('/')
    await actAs(page, LEAD, LEAD_BANK)
    await openRepayment(page, 19706)
    const item = 'ドローダウン #19906 第 1 回(返済日 2026年11月5日)'
    await expect(dueRows(page)).toHaveCount(1)

    // Meanwhile another user of the lead bank, in a browser of their own, records the same row.
    const other = await browser.newContext({ baseURL })
    try {
      const otherPage = await other.newPage()
      await otherPage.goto('/')
      await actAs(otherPage, OTHER_LEAD, LEAD_BANK)
      await openRepayment(otherPage, 19706)
      await record(otherPage, item, '501000')
      await expect(status(otherPage, 'を記録しました。')).toBeVisible()
    } finally {
      await other.close()
    }

    // A4 step 1: nothing is recorded, and the lead is told another operation came first.
    await record(page, item, '501000')
    await expect(page.getByRole('alert')).toContainText('別の操作で変わりました')
    await expect(status(page, 'を記録しました。')).toHaveCount(0)

    // A4 step 2: step 2 again shows the row recorded once (NFR-002): the shares came down once.
    await page.getByRole('button', { name: '最新の内容を読み直す' }).click()
    await expect(noRow(page)).toBeVisible()
    await expect(loanShare(page, A_BANK)).toHaveText('300,000 円')
    await expect(loanShare(page, B_BANK)).toHaveText('200,000 円')
    await expect(loanShare(page, '元本の残高')).toHaveText('500,000 円')
  })

  test('A5: 担当者が記録をやめる', { tag: '@UC-019' }, async ({ page }) => {
    await page.goto('/')
    await actAs(page, LEAD, LEAD_BANK)
    await openRepayment(page, 19702)
    const item = 'ドローダウン #19902 第 1 回(返済日 2026年11月5日)'
    await page.getByRole('radio', { name: item }).check()
    await page.getByLabel('入金額(円)').fill('1001000')

    // A5 step 1: the screen closes, back to the facility, and the input is discarded.
    await page.getByRole('link', { name: '記録をやめる' }).click()
    await expect(page.getByRole('heading', { level: 1, name: 'ファシリティの組成' })).toBeVisible()

    // Nothing changed: the row can still be recorded, and the loan is as it was.
    await page.getByRole('link', { name: '返済の入金を記録する' }).click()
    await expect(dueRows(page)).toHaveCount(1)
    await expect(page.getByRole('radio', { name: item })).not.toBeChecked()
    await expect(page.getByLabel('入金額(円)')).toHaveValue('')
    await expect(loanShare(page, A_BANK)).toHaveText('600,000 円')
    await expect(loanShare(page, '元本の残高')).toHaveText('1,000,000 円')
  })

  test('precondition - only a business user of the lead bank records repayments', { tag: '@UC-019' }, async ({ page }) => {
    // The address of the main scenario's loan, which its lead bank's user opens.
    await page.goto('/')
    await actAs(page, LEAD, LEAD_BANK)
    await page.goto('/facilities/19801/repayment')
    await expect(page.getByRole('heading', { level: 1, name: '返済の入金の記録' })).toBeVisible()

    // NFR-007: to a participant bank's user, the loan of a facility whose lead bank is another organization is not
    // found. The UI offers no way there, so the user enters the address.
    await actAs(page, A, A_BANK)
    await page.goto('/facilities/19801/repayment')
    await expect(page.getByText(/ファシリティが見つかりません。/)).toBeVisible()
    await expect(page.getByRole('heading', { level: 1, name: '返済の入金の記録' })).toHaveCount(0)
    await expect(confirmButton(page)).toHaveCount(0)

    // A user of the lead bank without the business user's role cannot record.
    await actAs(page, LEAD_ADMIN, LEAD_BANK)
    await page.goto('/facilities/19801/repayment')
    await expect(page.getByText('この操作には、業務ユーザーのロールが必要です。')).toBeVisible()
    await expect(confirmButton(page)).toHaveCount(0)
  })
})
