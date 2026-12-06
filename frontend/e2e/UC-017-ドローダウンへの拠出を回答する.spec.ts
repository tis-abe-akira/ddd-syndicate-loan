// UC-017 ドローダウンへの拠出を回答する (docs/use_cases/UC-017-ドローダウンへの拠出を回答する.md): what the participant's
// user sees in the browser, from the contribution request to its confirmation by the request for approval.
// The business rules themselves are tested in the API layer (UC017AnswerDrawdownContributionApiTest).
//
// Test data: backend/src/test/resources/db/migration/R__uc017_answer_drawdown_contribution.sql, the 'UC017 E2E'
// organizations. Every test answers a drawdown of its own; the drawdown dates differ, so a test finds its notices by
// the date. A request for approval cannot be undone, so there is no afterEach cleanup: every run starts a fresh
// database (playwright.config.ts).
import { expect, test, type Page } from '@playwright/test'

const LEAD_BANK = 'UC017 E2E リード銀行'
const A_BANK = 'UC017 E2E 参加行A'
const LEAD = 'E2E リード担当'
const LEAD_MANAGER = 'E2E リード課長'
const A = 'E2E 参加行A担当'
const A_MANAGER = 'E2E 参加行A課長'

/** Until login (UC-006) the user picks who they act as in the top bar, as a person does. */
async function actAs(page: Page, user: string, organization: string) {
  await page.getByLabel('操作する利用者(開発用)').selectOption({ label: `${organization} / ${user}` })
}

async function openMenu(page: Page, item: '拠出の依頼' | '稟議' | 'お知らせ') {
  await page.getByRole('navigation', { name: 'メニュー' }).getByRole('link', { name: item }).click()
  await expect(page.getByRole('heading', { level: 1, name: item })).toBeVisible()
}

/** Step 1 (#92): the user opens the request from the contribution requests sent to the organization. */
async function openRequest(page: Page, drawdownId: number) {
  await openMenu(page, '拠出の依頼')
  await page.getByRole('link', { name: `ドローダウン #${drawdownId}`, exact: true }).click()
  await expect(page.getByRole('heading', { level: 1, name: 'ドローダウンへの拠出の回答' })).toBeVisible()
}

function stat(page: Page, label: string) {
  return page.getByRole('group', { name: label })
}

/** Steps 3, 4: the answer and the amount, checked by the system before the request for approval is drafted. */
async function answer(page: Page, choice: '応諾' | '辞退' | '増額', amount: string) {
  await page.getByRole('radio', { name: choice, exact: true }).check()
  await page.getByLabel('拠出額(円)').fill(amount)
  await page.getByRole('button', { name: '回答の稟議を起案する' }).click()
}

function drafting(page: Page) {
  return page.getByRole('heading', { level: 2, name: '回答の稟議を起案する' })
}

/** Step 5 (UC-024): the drafted request with the proposed route, submitted. */
async function submitRequest(page: Page) {
  await expect(drafting(page)).toBeVisible()
  await page.getByRole('button', { name: '稟議を申請する' }).click()
  await expect(page.getByRole('status')).toContainText('回答の稟議を申請しました')
}

/** UC-026: the approver opens the request from the requests waiting for their decision and approves it. */
async function approve(page: Page, title: string) {
  await openMenu(page, '稟議')
  await page.getByRole('region', { name: 'あなたの判断を待っている稟議' }).getByRole('link', { name: title }).click()
  await expect(page.getByRole('heading', { level: 1, name: title })).toBeVisible()
  await page.getByRole('radio', { name: '承認', exact: true }).check()
  await page.getByLabel(/^コメント/).fill('承認します')
  await page.getByRole('button', { name: '判断を確定する' }).click()
  await expect(page.getByRole('status').filter({ hasText: '判断を記録しました' })).toContainText('承認済')
}

/** A route attribute or condition of the request for approval, as the approver reads it. */
function requestValue(page: Page, label: string) {
  return page.locator('dl > div').filter({ has: page.getByRole('term').filter({ hasText: new RegExp(`^${label}$`) }) })
}

/** A row of the list of contribution requests. */
function listed(page: Page, drawdownId: number) {
  return page.getByRole('row').filter({ has: page.getByRole('link', { name: `ドローダウン #${drawdownId}`, exact: true }) })
}

test.describe('UC-017: ドローダウンへの拠出を回答する', () => {
  test('main scenario - the participant accepts, and the approval confirms the answer', { tag: '@UC-017' }, async ({ page }) => {
    const title = 'ドローダウン #17901(実行日 2040-06-04)への拠出の回答'
    await page.goto('/')
    await actAs(page, A, A_BANK)

    // Step 1 (#92): the request is listed as one to answer.
    await openMenu(page, '拠出の依頼')
    await expect(listed(page, 17901)).toContainText('回答できます')
    await openRequest(page, 17901)

    // Step 2: the drawdown, the amount requested of the organization and its room (no loan yet: the whole share).
    await expect(stat(page, 'ドローダウンの額')).toContainText('10,000,000 円')
    await expect(stat(page, '自社への拠出の依頼額')).toContainText('5,000,000 円')
    await expect(stat(page, '自社の拠出の余地')).toContainText('50,000,000 円')
    const terms = page.getByRole('region', { name: '拠出の依頼' })
    await expect(terms).toContainText('実行日 2040年6月4日')
    await expect(terms).toContainText('年利 1.25%')
    await expect(terms).toContainText('返済期間 36 か月')
    await expect(terms).toContainText('バレット返済')

    // Steps 3 to 5: an acceptance of the requested amount goes into the request for approval.
    await answer(page, '応諾', '5000000')
    await expect(drafting(page)).toBeVisible()
    await expect(page.getByText(/が、稟議にかかります/)).toHaveText('回答 応諾 ・ 拠出額 5,000,000 円 が、稟議にかかります。')
    await expect(page.getByLabel('承認 1 段目(課長以上)')).toHaveValue(/\d+/)
    await submitRequest(page)

    // Step 6, success postconditions: the answer is in approval and stays pending.
    await expect(page.getByRole('status')).toContainText('承認中です。')
    await expect(page.getByRole('status')).toContainText('自社の回答は、稟議の承認を待つ未回答のままです。')
    await page.getByRole('button', { name: '依頼に戻る' }).click()
    await expect(page.getByRole('status')).toContainText('自社の回答は稟議にかかっています。')
    await expect(page.getByRole('region', { name: '拠出の依頼' })).toContainText('自社の回答: 未回答')

    // BR-004: the approver reads the answer and the amount as the request's attribute and conditions.
    await actAs(page, A_MANAGER, A_BANK)
    await openMenu(page, '稟議')
    await page.getByRole('region', { name: 'あなたの判断を待っている稟議' }).getByRole('link', { name: title }).click()
    await expect(requestValue(page, '金額')).toContainText('5,000,000 円')
    await expect(requestValue(page, '依頼額')).toContainText('5,000,000 円')
    await expect(requestValue(page, '回答')).toContainText('応諾')
    await expect(requestValue(page, '拠出額')).toContainText('5,000,000 円')
    // BR-003: the final approval confirms the answer.
    await approve(page, title)

    await actAs(page, A, A_BANK)
    await openMenu(page, '拠出の依頼')
    await expect(listed(page, 17901)).toContainText('応諾 5,000,000 円')
    await expect(listed(page, 17901)).toContainText('回答は確定')
    await openRequest(page, 17901)
    await expect(page.getByRole('status')).toContainText('確定した回答は変えられません。')
    await expect(page.getByRole('region', { name: '拠出の依頼' })).toContainText('自社の回答: 応諾 ・ 拠出額 5,000,000 円')
    await expect(page.getByRole('button', { name: '回答の稟議を起案する' })).toHaveCount(0)

    // BR-003: the lead bank's user gets a notice of the confirmed answer.
    await actAs(page, LEAD, LEAD_BANK)
    await openMenu(page, 'お知らせ')
    const notice = page.getByRole('row').filter({ hasText: '2040-06-04' })
    await expect(notice).toHaveCount(1)
    await expect(notice).toContainText(`${A_BANK} のドローダウン(実行日 2040-06-04)への拠出の回答が確定しました。`)
    await expect(notice).toContainText('応諾、拠出額 5,000,000 円です。')
  })

  test('trigger - the participant opens the request from the contribution request notice', { tag: '@UC-017' }, async ({ page }) => {
    await page.goto('/')
    // UC-016: the lead bank requests a drawdown; the participants get a contribution request notice.
    await actAs(page, LEAD, LEAD_BANK)
    await page.getByRole('link', { name: 'シンジケートローン' }).click()
    await page.getByLabel('融資案件の番号').fill('17707')
    await page.getByRole('button', { name: '組成を始める' }).click()
    await page.getByRole('link', { name: 'ドローダウンを依頼する' }).click()
    await page.getByLabel('引き出す額(円)').fill('10000000')
    await page.getByLabel('使途').fill('E2E 運転資金')
    await page.getByLabel('実行日').fill('2040-07-02')
    await page.getByLabel('返済期間(か月)').fill('60')
    await page.getByRole('radio', { name: '元利均等返済' }).check()
    await page.getByLabel('年利(%)').fill('1.25')
    await page.getByRole('button', { name: '依頼を確定する' }).click()
    await expect(page.getByRole('status').filter({ hasText: 'ドローダウンを依頼しました' })).toBeVisible()

    // Trigger, step 1 (#92): the notice opens the request for the participant's own organization.
    await actAs(page, A, A_BANK)
    await openMenu(page, 'お知らせ')
    await page.getByRole('row').filter({ hasText: '2040-07-02' }).getByRole('button', { name: '開く' }).click()
    await page.getByRole('status').getByRole('link', { name: /への拠出の依頼を開く$/ }).click()
    await expect(page.getByRole('heading', { level: 1, name: 'ドローダウンへの拠出の回答' })).toBeVisible()
    await expect(page.getByText(`自社 ${A_BANK}`)).toBeVisible()
    await expect(stat(page, '自社への拠出の依頼額')).toContainText('5,000,000 円')
    await expect(page.getByRole('region', { name: '拠出の依頼' })).toContainText('実行日 2040年7月2日')
    await expect(page.getByRole('button', { name: '回答の稟議を起案する' })).toBeVisible()
  })

  test('main scenario - the lead bank answers its own contribution', { tag: '@UC-017' }, async ({ page }) => {
    const title = 'ドローダウン #17906(実行日 2040-06-11)への拠出の回答'
    await page.goto('/')
    await actAs(page, LEAD, LEAD_BANK)

    // Step 1 (#92): the lead bank starts from the same list.
    await openRequest(page, 17906)
    await expect(stat(page, '自社への拠出の依頼額')).toContainText('2,000,000 円')
    await expect(page.getByText(`自社 ${LEAD_BANK}`)).toBeVisible()

    // BR-001: a decline is 0 yen.
    await answer(page, '辞退', '0')
    await submitRequest(page)

    await actAs(page, LEAD_MANAGER, LEAD_BANK)
    await approve(page, title)

    await actAs(page, LEAD, LEAD_BANK)
    await openMenu(page, '拠出の依頼')
    await expect(listed(page, 17906)).toContainText('辞退 0 円')
    await expect(listed(page, 17906)).toContainText('回答は確定')
  })

  test('A1: 依頼に回答できない', { tag: '@UC-017' }, async ({ page }) => {
    await page.goto('/')
    await actAs(page, A, A_BANK)
    await openMenu(page, '拠出の依頼')
    await expect(listed(page, 17905)).toContainText('取り消し済み')

    await openRequest(page, 17905)

    // The system says the request cannot be answered now, and why; the use case ends.
    await expect(page.getByRole('status')).toHaveText('ドローダウンが取り消されたため、拠出を回答できません。')
    await expect(page.getByRole('button', { name: '回答の稟議を起案する' })).toHaveCount(0)
  })

  test('A2: 拠出額が拠出の余地を超える', { tag: '@UC-017' }, async ({ page }) => {
    await page.goto('/')
    await actAs(page, A, A_BANK)
    await openRequest(page, 17902)
    // BR-002: the facility share 10,000,000 less the loan share 8,000,000.
    await expect(stat(page, '自社の拠出の余地')).toContainText('2,000,000 円')

    await answer(page, '増額', '2000001')

    // The system shows the room next to the amount; nothing is drafted.
    const amount = page.getByLabel('拠出額(円)')
    await expect(amount).toHaveAttribute('aria-invalid', 'true')
    await expect(amount).toHaveAccessibleDescription(/2,000,000 円/)
    await expect(drafting(page)).toHaveCount(0)

    // The use case continues at step 3.
    await amount.fill('2000000')
    await page.getByRole('button', { name: '回答の稟議を起案する' }).click()
    await expect(drafting(page)).toBeVisible()
    await expect(page.getByText(/が、稟議にかかります/)).toHaveText('回答 増額 ・ 拠出額 2,000,000 円 が、稟議にかかります。')
  })

  test('A3: 回答と拠出額が合わない', { tag: '@UC-017' }, async ({ page }) => {
    await page.goto('/')
    await actAs(page, A, A_BANK)
    await openRequest(page, 17903)
    const amount = page.getByLabel('拠出額(円)')

    // BR-001: an acceptance of other than the requested amount 3,000,000 yen.
    await answer(page, '応諾', '2999999')
    await expect(amount).toHaveAttribute('aria-invalid', 'true')
    await expect(amount).toHaveAccessibleDescription(/\S/)
    await expect(drafting(page)).toHaveCount(0)

    // BR-001: a decline of other than 0 yen.
    await answer(page, '辞退', '1')
    await expect(amount).toHaveAccessibleDescription(/\S/)
    await expect(drafting(page)).toHaveCount(0)

    // BR-001: an increase of no more than the requested amount.
    await answer(page, '増額', '3000000')
    await expect(amount).toHaveAccessibleDescription(/\S/)
    await expect(drafting(page)).toHaveCount(0)

    // The use case continues at step 3.
    await answer(page, '増額', '3000001')
    await expect(drafting(page)).toBeVisible()
  })

  test('A4: 担当者が稟議を起案せずに終える', { tag: '@UC-017' }, async ({ page }) => {
    await page.goto('/')
    await actAs(page, A, A_BANK)
    await openRequest(page, 17904)
    await answer(page, '応諾', '3000000')
    await expect(drafting(page)).toBeVisible()

    await page.getByRole('button', { name: '起案をやめる' }).click()

    // The input is discarded; the organization's answer stays pending and can be answered again.
    await expect(drafting(page)).toHaveCount(0)
    await expect(page.getByLabel('拠出額(円)')).toHaveValue('')
    await expect(page.getByRole('radio', { name: '応諾', exact: true })).not.toBeChecked()
    await expect(page.getByRole('region', { name: '拠出の依頼' })).toContainText('自社の回答: 未回答')
    await openMenu(page, '拠出の依頼')
    await expect(listed(page, 17904)).toContainText('未回答')
    await expect(listed(page, 17904)).toContainText('回答できます')
    // No request for approval was recorded.
    await openMenu(page, '稟議')
    await expect(page.getByRole('region', { name: '関わった稟議' })).toBeVisible()
    await expect(page.getByRole('link', { name: 'ドローダウン #17904(実行日 2040-06-07)への拠出の回答' })).toHaveCount(0)
  })
})
