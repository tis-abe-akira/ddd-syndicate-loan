// UC-016 ドローダウンを依頼する (docs/use_cases/UC-016-ドローダウンを依頼する.md): what the lead bank's user sees in
// the browser. The business rules themselves are tested in the API layer (UC016RequestDrawdownApiTest).
//
// Test data: backend/src/test/resources/db/migration/R__uc016_request_drawdown.sql, the 'UC016 E2E' organizations.
// The E2E backend's business "today" is 2026-12-03 (TestSyndicateLoanApplication), and the drawdown dates are bank
// business days in 2040, inside the drawdown period of every E2E facility (2026-11-02 to 2040-12-28). Every test requests on a facility of its own. A request
// cannot be undone (UC-018 is not built), so there is no afterEach cleanup: every run starts a fresh database
// (playwright.config.ts).
//
// A1 金利指標サービスが応えない is not reached here: the rate index mock's error setting is per process (ADR-005), so
// one test cannot make it fail without failing the others. UC016RequestDrawdownApiTest and the rate index client
// tests (RateIndexClientTest, RateIndexClientTimeoutTest, RateIndexMockErrorTest) cover it.
import { expect, test, type Page } from '@playwright/test'

const LEAD_BANK = 'UC016 E2E リード銀行'
const LEAD = 'E2E リード担当'
const A = 'UC016 E2E 参加行A'
const B = 'UC016 E2E 参加行B'
const C = 'UC016 E2E 参加行C'
const D = 'UC016 E2E 参加行D'
const NOT_FOUND = /ファシリティが見つかりません/

/** Until login (UC-006) the user picks who they act as in the top bar, as a person does. */
async function actAs(page: Page, user: string, organization = LEAD_BANK) {
  await page.getByLabel('操作する利用者(開発用)').selectOption({ label: `${organization} / ${user}` })
}

/** Step 1: the lead opens the deal's fixed facility and starts the drawdown request from it. */
async function startRequest(page: Page, dealId: number) {
  await page.getByRole('link', { name: 'シンジケートローン' }).click()
  await page.getByLabel('融資案件の番号').fill(String(dealId))
  await page.getByRole('button', { name: '組成を始める' }).click()
  await expect(page.getByRole('status')).toContainText('ファシリティは確定しています。')
  await page.getByRole('link', { name: 'ドローダウンを依頼する' }).click()
  await expect(page.getByRole('heading', { level: 1, name: 'ドローダウンの依頼' })).toBeVisible()
}

type Terms = { amount: string; purpose: string; date: string; termMonths: string; rate: string }

const TERMS: Terms = { amount: '10000000', purpose: '運転資金', date: '2040-06-04', termMonths: '60', rate: '1.25' }

/** Steps 3 and 6. */
async function enterTerms(page: Page, terms: Partial<Terms> = {}) {
  const t = { ...TERMS, ...terms }
  await page.getByLabel('引き出す額(円)').fill(t.amount)
  await page.getByLabel('使途').fill(t.purpose)
  await page.getByLabel('実行日').fill(t.date)
  await page.getByLabel('返済期間(か月)').fill(t.termMonths)
  await page.getByRole('radio', { name: '元利均等返済' }).check()
  await page.getByLabel('年利(%)').fill(t.rate)
}

/** Step 7. */
async function confirm(page: Page) {
  await page.getByRole('button', { name: '依頼を確定する' }).click()
}

/** Step 11: the drawdown recorded as requested, with each participant's requested amount. */
function requested(page: Page) {
  return page.getByRole('status').filter({ hasText: 'ドローダウンを依頼しました' })
}

/** Step 2: a participant's row in the table of rooms; its last cell is the contribution room (BR-002). */
function room(page: Page, participant: string) {
  return page.getByRole('region', { name: '利用可能額と拠出の余地' }).getByRole('row', { name: participant }).getByRole('cell').last()
}

async function expectRequestedAmount(page: Page, participant: string, amount: string) {
  await expect(requested(page).getByRole('row', { name: participant }).getByRole('cell').last()).toHaveText(amount)
}

test.describe('UC-016: ドローダウンを依頼する', () => {
  test('main scenario - requests a drawdown apportioned by the share pie', { tag: '@UC-016' }, async ({ page }) => {
    await page.goto('/')
    await actAs(page, LEAD)
    await startRequest(page, 4221)

    // Step 2, BR-001, BR-002: there is no loan yet, so the whole commitment is available and each share is the room.
    await expect(page.getByRole('group', { name: '利用可能額' })).toContainText('100,000,000 円')
    await expect(room(page, A)).toHaveText('50,000,000 円')
    await expect(room(page, B)).toHaveText('30,000,000 円')
    await expect(room(page, LEAD_BANK)).toHaveText('20,000,000 円')

    // Steps 3 to 5: the terms, then the base rate from the rate index service (the development mock answers 0.5%).
    await enterTerms(page)
    await page.getByRole('button', { name: '基準金利を求める' }).click()
    await expect(page.getByRole('status')).toHaveText('基準金利 0.5%')
    // Steps 6, 7, BR-009: the annual rate is the lead's, whatever the base rate.
    await expect(page.getByLabel('年利(%)')).toHaveValue('1.25')
    await confirm(page)

    // Step 11, BR-005: 10,000,000 yen in the shares 5 : 3 : 2, with the terms the lead entered (BR-008: monthly).
    await expect(requested(page)).toContainText('10,000,000 円')
    await expect(requested(page)).toContainText('実行日 2040年6月4日 ・ 使途 運転資金')
    await expect(requested(page)).toContainText('年利 1.25% ・ 返済期間 60 か月 ・ 元利均等返済 ・ 返済サイクル 毎月')
    await expectRequestedAmount(page, A, '5,000,000 円')
    await expectRequestedAmount(page, B, '3,000,000 円')
    await expectRequestedAmount(page, LEAD_BANK, '2,000,000 円')

    // Step 10, BR-010: the lead bank asked for the contributions, so it gets no notice.
    await page.getByRole('navigation', { name: 'メニュー' }).getByRole('link', { name: 'お知らせ' }).click()
    await expect(page.getByText('お知らせはありません。')).toBeVisible()
    // A participant gets a contribution request notice with its own requested amount.
    await actAs(page, 'E2E 参加行A担当', A)
    const notice = page.getByRole('row').filter({ has: page.getByRole('button', { name: '開く' }) })
    await expect(notice).toHaveCount(1)
    await expect(notice).toContainText('拠出の依頼')
    await expect(notice).toContainText('5,000,000')

    // Success postconditions: the drawdown is recorded as requested, so the facility now shows it (A2).
    await actAs(page, LEAD)
    await startRequest(page, 4221)
    await expect(page.getByRole('status')).toContainText('依頼中のドローダウンがあります')
    await expect(page.getByRole('status')).toContainText('10,000,000 円')
  })

  test('A2: 依頼中のドローダウンがすでにある', { tag: '@UC-016' }, async ({ page }) => {
    await page.goto('/')
    await actAs(page, LEAD)
    await startRequest(page, 4222)

    // The requested drawdown, and that no new request is possible until it is executed or cancelled (UC-018).
    const notice = page.getByRole('status')
    await expect(notice).toContainText('依頼中のドローダウンがあります。')
    await expect(notice).toContainText('それを実行するか取り消すまで、新しい依頼はできません。')
    await expect(notice).toContainText('10,000,000 円')
    await expect(notice).toContainText('実行日 2040年6月11日 ・ 使途 E2E 設備資金')
    await expect(notice.getByRole('row', { name: C }).getByRole('cell').last()).toHaveText('6,000,000 円')
    await expect(notice.getByRole('row', { name: D }).getByRole('cell').last()).toHaveText('4,000,000 円')
    await expect(page.getByRole('button', { name: '依頼を確定する' })).toHaveCount(0)
  })

  test('A3: 引き出す額が利用可能額を超える', { tag: '@UC-016' }, async ({ page }) => {
    await page.goto('/')
    await actAs(page, LEAD)
    await startRequest(page, 4223)
    // BR-001: the commitment 100,000,000 less the loan's principal balance 80,000,000.
    await expect(page.getByRole('group', { name: '利用可能額' })).toContainText('20,000,000 円')

    await enterTerms(page, { amount: '20000001' })
    await confirm(page)

    // The available amount is shown with the amount to correct, and nothing is recorded.
    await expect(page.getByLabel('引き出す額(円)')).toHaveAttribute('aria-invalid', 'true')
    await expect(page.getByLabel('引き出す額(円)')).toHaveAccessibleDescription(/20,000,000 円/)
    await expect(requested(page)).toHaveCount(0)

    // The use case continues at step 3.
    await page.getByLabel('引き出す額(円)').fill('10000000')
    await confirm(page)
    await expectRequestedAmount(page, C, '6,000,000 円')
    await expectRequestedAmount(page, D, '4,000,000 円')
  })

  test('A4: 実行日が正しくない', { tag: '@UC-016' }, async ({ page }) => {
    await page.goto('/')
    await actAs(page, LEAD)
    await startRequest(page, 4224)
    const date = page.getByLabel('実行日')

    // BR-004: before today.
    await enterTerms(page, { date: '2026-11-30' })
    await confirm(page)
    await expect(date).toHaveAccessibleDescription(/今日/)

    // BR-004: a weekday holiday (海の日, in the test data) is not a bank business day.
    await date.fill('2040-07-16')
    await confirm(page)
    await expect(date).toHaveAccessibleDescription(/銀行営業日/)

    // BR-004: after the last day of the drawdown period (a Monday).
    await date.fill('2041-01-07')
    await confirm(page)
    await expect(date).toHaveAccessibleDescription(/期間/)
    await expect(requested(page)).toHaveCount(0)

    // The use case continues at step 3: the business day after the holiday.
    await date.fill('2040-07-17')
    await confirm(page)
    await expect(requested(page)).toContainText('実行日 2040年7月17日')
  })

  test('A5: 入力の値が範囲の外', { tag: '@UC-016' }, async ({ page }) => {
    await page.goto('/')
    await actAs(page, LEAD)
    await startRequest(page, 4225)

    // Every required item is empty.
    await confirm(page)
    for (const field of ['引き出す額(円)', '使途', '実行日', '返済期間(か月)', '年利(%)']) {
      await expect(page.getByLabel(field)).toHaveAttribute('aria-invalid', 'true')
      await expect(page.getByLabel(field)).toHaveAccessibleDescription(/\S/)
    }
    await expect(page.getByRole('group', { name: '返済方法' })).toHaveAccessibleDescription(/\S/)

    // BR-003, BR-008: an amount below one yen, a term over 600 months, an annual rate over 100%.
    await enterTerms(page, { amount: '0', termMonths: '601', rate: '100.5' })
    await confirm(page)
    // The fields now filled in are no longer marked first, so the marks below are the answer to this request.
    for (const field of ['使途', '実行日']) {
      await expect(page.getByLabel(field)).not.toHaveAttribute('aria-invalid', 'true')
    }
    for (const field of ['引き出す額(円)', '返済期間(か月)', '年利(%)']) {
      await expect(page.getByLabel(field)).toHaveAttribute('aria-invalid', 'true')
    }
    await expect(requested(page)).toHaveCount(0)

    // The use case continues at step 3: the boundaries are accepted.
    await enterTerms(page, { amount: '1', termMonths: '600', rate: '100' })
    await confirm(page)
    await expect(requested(page)).toContainText('年利 100% ・ 返済期間 600 か月')
  })

  test('A6: 按分した依頼額が拠出の余地を超える', { tag: '@UC-016' }, async ({ page }) => {
    await page.goto('/')
    await actAs(page, LEAD)
    await startRequest(page, 4226)
    // BR-002: the shares 50,000,000 less the loan shares 49,000,000 and 10,000,000.
    await expect(room(page, C)).toHaveText('1,000,000 円')
    await expect(room(page, D)).toHaveText('40,000,000 円')

    await enterTerms(page)
    await confirm(page)

    // Step 1: the participant beyond its room, and by how much (5,000,000 apportioned against a room of 1,000,000).
    const specify = page.getByRole('region', { name: '拠出の依頼額の指定' })
    const exceeded = specify.getByRole('row', { name: C })
    await expect(exceeded.getByRole('cell').nth(2)).toHaveText('5,000,000 円')
    await expect(exceeded.getByRole('cell').nth(3)).toHaveText('4,000,000 円')
    await expect(specify.getByRole('row', { name: D }).getByRole('cell').nth(3)).toHaveText('—')
    await expect(specify.getByRole('alert')).toHaveCount(0)
    await expect(requested(page)).toHaveCount(0)

    // Steps 2, 3: an amount beyond the room, then amounts that do not add up to the amount drawn, are refused.
    await specify.getByLabel(C).fill('2000000')
    await specify.getByLabel(D).fill('8000000')
    await confirm(page)
    await expect(specify.getByLabel(C)).toHaveAccessibleDescription(/\S/)
    await specify.getByLabel(C).fill('1000000')
    await confirm(page)
    await expect(specify.getByLabel(C)).not.toHaveAttribute('aria-invalid', 'true')
    await expect(specify.getByRole('alert')).toHaveText(/\S/)
    await expect(requested(page)).toHaveCount(0)

    // Within each room and adding up to 10,000,000: the use case continues at step 10.
    await specify.getByLabel(D).fill('9000000')
    await confirm(page)
    await expectRequestedAmount(page, C, '1,000,000 円')
    await expectRequestedAmount(page, D, '9,000,000 円')
  })

  test('A7: 担当者が依頼をやめる', { tag: '@UC-016' }, async ({ page }) => {
    await page.goto('/')
    await actAs(page, LEAD)
    await startRequest(page, 4227)
    await enterTerms(page)
    await page.getByRole('button', { name: '基準金利を求める' }).click()
    await expect(page.getByRole('status')).toHaveText('基準金利 0.5%')

    // Leaves without confirming.
    await page.getByRole('navigation', { name: 'メニュー' }).getByRole('link', { name: '稟議' }).click()
    await expect(page.getByRole('heading', { level: 1, name: '稟議' })).toBeVisible()

    // The input is discarded, and nothing was recorded: the facility still takes a new request.
    await startRequest(page, 4227)
    await expect(page.getByLabel('引き出す額(円)')).toHaveValue('')
    await expect(page.getByLabel('使途')).toHaveValue('')
    await expect(page.getByLabel('実行日')).toHaveValue('')
    await expect(page.getByLabel('返済期間(か月)')).toHaveValue('')
    await expect(page.getByRole('radio', { name: '元利均等返済' })).not.toBeChecked()
    await expect(page.getByLabel('年利(%)')).toHaveValue('')
    await expect(page.getByRole('status')).toHaveCount(0)
    await expect(page.getByRole('button', { name: '依頼を確定する' })).toBeEnabled()
  })

  test('precondition - a facility that is not fixed cannot be drawn from', { tag: '@UC-016' }, async ({ page }) => {
    await page.goto('/')
    await actAs(page, LEAD)
    // The facility under formation offers no drawdown.
    await page.getByLabel('融資案件の番号').fill('4228')
    await page.getByRole('button', { name: '組成を始める' }).click()
    await expect(page.getByRole('status')).toContainText('今のファシリティ: 組成中')
    await expect(page.getByRole('link', { name: 'ドローダウンを依頼する' })).toHaveCount(0)

    // Opened by its address, the facility tells why no drawdown can be requested.
    await page.goto('/facilities/4328/drawdown')
    await expect(page.getByRole('status')).toHaveText('ファシリティが確定していないため、ドローダウンを依頼できません。')
    await expect(page.getByRole('button', { name: '依頼を確定する' })).toHaveCount(0)
  })

  test('precondition - only the lead bank sees the facility', { tag: '@UC-016' }, async ({ page }) => {
    await page.goto('/')
    // NFR-007: a business user of another bank, and a facility that does not exist, look the same.
    await actAs(page, 'E2E 他行担当', 'UC016 E2E 他行')
    await page.goto('/facilities/4321/drawdown')
    await expect(page.getByText(NOT_FOUND)).toBeVisible()
    await expect(page.getByRole('group', { name: '利用可能額' })).toHaveCount(0)

    await actAs(page, LEAD)
    await page.goto('/facilities/4399/drawdown')
    await expect(page.getByText(NOT_FOUND)).toBeVisible()
  })
})
