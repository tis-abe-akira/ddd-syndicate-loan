import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { ApiError } from '../api/client'
import { drawdownView, requestedDrawdown } from '../test/drawdown'
import { renderWithRouter } from '../test/router'
import { DrawdownRequest } from './DrawdownRequest'

type Props = Parameters<typeof DrawdownRequest>[0]

const defaults = (): Props => ({
  view: drawdownView(),
  baseRate: undefined,
  baseRateError: null,
  fetchingBaseRate: false,
  submitting: false,
  error: null,
  requested: undefined,
  onBaseRate: vi.fn(),
  onSubmit: vi.fn(),
  onReload: vi.fn(),
})

function renderRequest(overrides: Partial<Props> = {}) {
  const props = { ...defaults(), ...overrides }
  const result = render(<DrawdownRequest {...props} />)
  return {
    ...props,
    unmount: result.unmount,
    rerender: (next: Partial<Props>) => result.rerender(<DrawdownRequest {...props} {...next} />),
  }
}

/** Steps 3 and 6: the terms of a drawdown of 10,000,000 yen. */
async function fillTerms(amount = '10000000') {
  await userEvent.type(screen.getByLabelText('引き出す額(円)'), amount)
  await userEvent.type(screen.getByLabelText('使途'), '運転資金')
  await userEvent.type(screen.getByLabelText('実行日'), '2026-12-14')
  await userEvent.type(screen.getByLabelText('返済期間(か月)'), '60')
  await userEvent.click(screen.getByRole('radio', { name: '元利均等返済' }))
  await userEvent.type(screen.getByLabelText('年利(%)'), '1.25')
}

const confirm = () => userEvent.click(screen.getByRole('button', { name: '依頼を確定する' }))

const terms = {
  amount: 10_000_000,
  purpose: '運転資金',
  drawdownDate: '2026-12-14',
  termMonths: 60,
  repaymentMethod: 'EQUAL_INSTALLMENT',
  annualInterestRate: 1.25,
}

/** A6 step 1: 20,000,000 yen apportioned 5 : 3 : 2 asks みなと信託銀行 for 10,000,000, 9,000,000 beyond its room. */
const roomExceeded = () =>
  new ApiError(
    409,
    '按分した拠出の依頼額が、拠出の余地を超える参加金融機関があります。',
    '/problems/contribution-room-exceeded',
    [],
    [{ organizationId: 1002, requestedAmount: 10_000_000, contributionRoom: 1_000_000, excessAmount: 9_000_000 }],
  )

describe('DrawdownRequest', () => {
  it('shows the available amount and each participant’s room (step 2, BR-001, BR-002)', () => {
    renderRequest()
    expect(screen.getByRole('group', { name: '利用可能額' })).toHaveTextContent('20,000,000 円')
    expect(screen.getByRole('group', { name: 'コミットメント額' })).toHaveTextContent('100,000,000 円')
    expect(screen.getByRole('row', { name: /みなと信託銀行/ })).toHaveTextContent(
      'みなと信託銀行50,000,000 円49,000,000 円1,000,000 円',
    )
    expect(screen.getByRole('row', { name: /あおば生命保険/ })).toHaveTextContent('15,000,000 円')
    expect(screen.getByRole('row', { name: /さくら銀行/ })).toHaveTextContent('4,000,000 円')
  })

  it('sends the terms the lead enters when the request is confirmed (steps 3 to 7)', async () => {
    const { onSubmit } = renderRequest()
    await fillTerms()
    await confirm()
    expect(onSubmit).toHaveBeenCalledWith({ ...terms, contributions: null })
  })

  it('shows the repayment cycle, which is always monthly (BR-008)', () => {
    renderRequest()
    expect(screen.getByText('返済サイクル 毎月')).toBeInTheDocument()
  })

  it('asks for the base rate and shows it as a reference, leaving the annual rate to the lead (steps 4, 5, BR-009)', async () => {
    const { onBaseRate, rerender } = renderRequest()
    await userEvent.click(screen.getByRole('button', { name: '基準金利を求める' }))
    expect(onBaseRate).toHaveBeenCalled()

    rerender({ baseRate: { rate: 0.5 } })
    expect(screen.getByRole('status')).toHaveTextContent('基準金利 0.5%')
    expect(screen.getByLabelText('年利(%)')).toHaveValue('')
  })

  it('tells that the base rate cannot be had now, and still lets the lead request (A1)', async () => {
    const { onSubmit } = renderRequest({
      baseRateError: new ApiError(503, '基準金利を今は得られません。', '/problems/external-system-unavailable'),
    })
    expect(screen.getByRole('alert')).toHaveTextContent('基準金利を今は得られません。')
    await fillTerms()
    await confirm()
    expect(onSubmit).toHaveBeenCalledWith({ ...terms, contributions: null })
  })

  it('shows the requested drawdown and that no new request is possible until it is executed or cancelled (A2)', async () => {
    const existing = requestedDrawdown()
    // The requested drawdown links to its execution (UC-018), so it renders inside a router.
    await renderWithRouter(
      <DrawdownRequest {...defaults()} view={drawdownView({ blockedReason: 'DRAWDOWN_REQUESTED', requestedDrawdown: existing })} />,
    )
    const notice = screen.getByRole('status')
    expect(notice).toHaveTextContent('依頼中のドローダウンがあります。それを実行するか取り消すまで、新しい依頼はできません。')
    expect(notice).toHaveTextContent('10,000,000 円')
    expect(notice).toHaveTextContent('実行日 2026年12月14日')
    expect(within(notice).getByRole('row', { name: /みなと信託銀行/ })).toHaveTextContent('5,000,000 円')
    expect(screen.queryByRole('button', { name: '依頼を確定する' })).not.toBeInTheDocument()
    // UC-018 step 1: the lead goes on to execute or cancel it.
    expect(screen.getByRole('link', { name: 'ドローダウンの実行を開く' })).toHaveAttribute('href', '/drawdowns/1/execution')
  })

  it('shows that a facility that is not fixed cannot be drawn from, with no form (precondition)', () => {
    renderRequest({ view: drawdownView({ blockedReason: 'FACILITY_NOT_FIXED' }) })
    expect(screen.getByRole('status')).toHaveTextContent('ファシリティが確定していないため、ドローダウンを依頼できません。')
    expect(screen.queryByRole('button', { name: '依頼を確定する' })).not.toBeInTheDocument()
  })

  it('shows each field the backend asks to correct next to it, every condition a date breaks included (A3, A4, A5)', () => {
    renderRequest({
      error: new ApiError(400, '入力に直すべき項目があります。', '/problems/invalid-input', [
        { field: 'amount', message: '引き出す額は利用可能額(20,000,000 円)以下にしてください。' },
        { field: 'drawdownDate', message: '実行日は今日以降にしてください。' },
        { field: 'drawdownDate', message: '実行日は銀行営業日にしてください。' },
        { field: 'purpose', message: '使途を入力してください。' },
        { field: 'termMonths', message: '返済期間は1か月から600か月にしてください。' },
        { field: 'repaymentMethod', message: '返済方法を選んでください。' },
        { field: 'annualInterestRate', message: '年利は0%から100%にしてください。' },
      ]),
    })
    expect(screen.getByLabelText('引き出す額(円)')).toHaveAttribute('aria-invalid', 'true')
    expect(screen.getByLabelText('引き出す額(円)')).toHaveAccessibleDescription('引き出す額は利用可能額(20,000,000 円)以下にしてください。')
    expect(screen.getByLabelText('実行日')).toHaveAccessibleDescription(/実行日は今日以降にしてください。/)
    expect(screen.getByLabelText('実行日')).toHaveAccessibleDescription(/実行日は銀行営業日にしてください。/)
    expect(screen.getByLabelText('使途')).toHaveAccessibleDescription('使途を入力してください。')
    expect(screen.getByLabelText('返済期間(か月)')).toHaveAccessibleDescription('返済期間は1か月から600か月にしてください。')
    expect(screen.getByRole('group', { name: '返済方法' })).toHaveAccessibleDescription('返済方法を選んでください。')
    expect(screen.getByLabelText('年利(%)')).toHaveAccessibleDescription('年利は0%から100%にしてください。')
  })

  it('sends empty fields as empty, so the backend reports them (A5)', async () => {
    const { onSubmit } = renderRequest()
    await confirm()
    expect(onSubmit).toHaveBeenCalledWith({
      amount: null,
      purpose: null,
      drawdownDate: null,
      termMonths: null,
      repaymentMethod: null,
      annualInterestRate: null,
      contributions: null,
    })
  })

  it('does not send an amount, a term or a rate that is not a number', async () => {
    const { onSubmit } = renderRequest()
    await userEvent.type(screen.getByLabelText('引き出す額(円)'), '1千万')
    await userEvent.type(screen.getByLabelText('返済期間(か月)'), '1.5')
    await userEvent.type(screen.getByLabelText('年利(%)'), '1,25')
    await confirm()
    expect(onSubmit).not.toHaveBeenCalled()
    expect(screen.getByLabelText('引き出す額(円)')).toHaveAttribute('aria-invalid', 'true')
    expect(screen.getByLabelText('返済期間(か月)')).toHaveAccessibleDescription('整数で入力してください。')
    expect(screen.getByLabelText('年利(%)')).toHaveAttribute('aria-invalid', 'true')
  })

  it('shows the participants beyond their room and by how much, then sends the amounts the lead specifies (A6)', async () => {
    const { onSubmit, rerender } = renderRequest()
    await fillTerms('20000000')
    await confirm()
    expect(onSubmit).toHaveBeenLastCalledWith({ ...terms, amount: 20_000_000, contributions: null })

    rerender({ error: roomExceeded() })
    const specify = screen.getByRole('region', { name: '拠出の依頼額の指定' })
    expect(within(specify).getByRole('status')).toHaveTextContent('拠出の余地を超える参加金融機関があります。')
    expect(within(specify).queryByRole('alert')).not.toBeInTheDocument()
    expect(within(specify).getByRole('row', { name: /みなと信託銀行/ })).toHaveTextContent(
      'みなと信託銀行1,000,000 円10,000,000 円9,000,000 円',
    )
    expect(within(specify).getByRole('row', { name: /あおば生命保険/ })).toHaveTextContent('15,000,000 円——')

    await userEvent.type(within(specify).getByLabelText('みなと信託銀行'), '1000000')
    await userEvent.type(within(specify).getByLabelText('あおば生命保険'), '15000000')
    await userEvent.type(within(specify).getByLabelText('さくら銀行'), '4000000')
    expect(within(specify).getByRole('row', { name: /指定した依頼額の合計/ })).toHaveTextContent(
      '指定した依頼額の合計(引き出す額 20,000,000 円)20,000,000 円',
    )
    await confirm()
    expect(onSubmit).toHaveBeenLastCalledWith({
      ...terms,
      amount: 20_000_000,
      contributions: [
        { organizationId: 1002, amount: 1_000_000 },
        { organizationId: 1003, amount: 15_000_000 },
        { organizationId: 1001, amount: 4_000_000 },
      ],
    })
  })

  it('keeps the specification and shows what the backend asks to correct in it (A6 step 3)', () => {
    const { rerender } = renderRequest({ error: roomExceeded() })
    rerender({
      error: new ApiError(400, '入力に直すべき項目があります。', '/problems/invalid-input', [
        { field: 'contributions[1002]', message: '拠出の依頼額は拠出の余地(1,000,000 円)以下にしてください。' },
        { field: 'contributions', message: '拠出の依頼額の合計を、引き出す額(20,000,000 円)に合わせてください。' },
      ]),
    })
    const specify = screen.getByRole('region', { name: '拠出の依頼額の指定' })
    expect(within(specify).getByLabelText('みなと信託銀行')).toHaveAccessibleDescription(
      '拠出の依頼額は拠出の余地(1,000,000 円)以下にしてください。',
    )
    expect(within(specify).getByRole('alert')).toHaveTextContent('拠出の依頼額の合計を、引き出す額(20,000,000 円)に合わせてください。')
  })

  it('apportions again when the lead changes the amount after A6 (step 9)', async () => {
    const { onSubmit } = renderRequest({ error: roomExceeded() })
    expect(screen.getByRole('region', { name: '拠出の依頼額の指定' })).toBeInTheDocument()
    await fillTerms('2000000')
    expect(screen.queryByRole('region', { name: '拠出の依頼額の指定' })).not.toBeInTheDocument()
    await confirm()
    expect(onSubmit).toHaveBeenLastCalledWith({ ...terms, amount: 2_000_000, contributions: null })
  })

  it('shows the requested drawdown and each participant’s requested amount (step 11)', () => {
    renderRequest({ requested: requestedDrawdown() })
    const result = screen.getByRole('status')
    expect(result).toHaveTextContent('ドローダウンを依頼しました')
    expect(result).toHaveTextContent('年利 1.25% ・ 返済期間 60 か月 ・ 元利均等返済 ・ 返済サイクル 毎月')
    expect(within(result).getByRole('row', { name: /みなと信託銀行/ })).toHaveTextContent('5,000,000 円')
    expect(within(result).getByRole('row', { name: /あおば生命保険/ })).toHaveTextContent('3,000,000 円')
    expect(within(result).getByRole('row', { name: /さくら銀行/ })).toHaveTextContent('2,000,000 円')
  })

  it('offers to read the facility again when the backend refuses the request by a rule (A2 at step 8)', async () => {
    const { onReload } = renderRequest({
      error: new ApiError(409, '依頼中のドローダウンがあります。', '/problems/business-rule'),
    })
    expect(screen.getByRole('alert')).toHaveTextContent('依頼中のドローダウンがあります。')
    await userEvent.click(screen.getByRole('button', { name: '最新の内容を読み直す' }))
    expect(onReload).toHaveBeenCalled()
  })

  it('starts with an empty form each time it is opened, so leaving discards the input (A7)', async () => {
    const { onSubmit, unmount } = renderRequest()
    await fillTerms()
    unmount()
    renderRequest()
    expect(screen.getByLabelText('引き出す額(円)')).toHaveValue('')
    expect(screen.getByLabelText('使途')).toHaveValue('')
    expect(screen.getByRole('radio', { name: '元利均等返済' })).not.toBeChecked()
    expect(onSubmit).not.toHaveBeenCalled()
  })
})
