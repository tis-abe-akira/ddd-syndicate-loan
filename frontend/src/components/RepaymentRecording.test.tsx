import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { ApiError } from '../api/client'
import { recordedRepayment, recordingAfter, recordingView } from '../test/repayment'
import { renderWithRouter } from '../test/router'
import { RepaymentRecording } from './RepaymentRecording'

type Props = Parameters<typeof RepaymentRecording>[0]

async function renderRecording(overrides: Partial<Props> = {}) {
  const props: Props = {
    view: recordingView(),
    recorded: undefined,
    busy: false,
    error: null,
    onRecord: vi.fn(),
    onReload: vi.fn(),
    ...overrides,
  }
  await renderWithRouter(<RepaymentRecording {...props} />)
  return props
}

const rows = () => within(screen.getByRole('group', { name: /入金を記録する返済予定表の行/ }))
const loanSharePie = () => within(screen.getByRole('region', { name: /ローンのシェアパイ/ }))

describe('RepaymentRecording', () => {
  it('shows the oldest due, unpaid row of each drawdown with its payment (step 2, BR-008)', async () => {
    await renderRecording()
    const shown = rows().getAllByRole('radio')
    expect(shown).toHaveLength(2)
    expect(shown[0]).toHaveAccessibleName('ドローダウン #1401 第 1 回(返済日 2026年11月5日)')
    expect(shown[1]).toHaveAccessibleName('ドローダウン #1402 第 2 回(返済日 2026年12月3日)')
    expect(rows().getAllByRole('row')[1]).toHaveTextContent(
      '#14012026年10月5日12026年11月5日20,000,000 円1,000,001 円21,000,001 円',
    )
  })

  it('shows the loan’s share pie, its status and the principal balance before the repayment (step 2)', async () => {
    await renderRecording()
    expect(loanSharePie().getByRole('heading', { name: 'ローンのシェアパイ' })).toBeInTheDocument()
    expect(loanSharePie().getByText('返済中')).toBeInTheDocument()
    expect(loanSharePie().getByRole('row', { name: /みなと信託銀行/ })).toHaveTextContent('みなと信託銀行49,000,000 円61.25%')
    expect(loanSharePie().getByRole('row', { name: /元本の残高/ })).toHaveTextContent('元本の残高80,000,000 円')
  })

  it('records the row chosen with the date and the amount entered, and the version of the loan shown (steps 3, 4)', async () => {
    const { onRecord } = await renderRecording()
    await userEvent.click(rows().getByRole('radio', { name: /ドローダウン #1401/ }))
    const date = screen.getByLabelText('入金日')
    expect(date).toHaveValue('2026-12-03')
    await userEvent.clear(date)
    await userEvent.type(date, '2026-11-30')
    await userEvent.type(screen.getByLabelText('入金額(円)'), '21,000,001')
    await userEvent.click(screen.getByRole('button', { name: '入金の記録を確定する' }))
    expect(onRecord).toHaveBeenCalledWith({ loanVersion: 2, scheduleItemId: 1441, receivedOn: '2026-11-30', amount: 21_000_001 })
  })

  it('sends a form without a row for the backend to ask for one', async () => {
    const { onRecord } = await renderRecording()
    await userEvent.type(screen.getByLabelText('入金額(円)'), '1001000')
    await userEvent.click(screen.getByRole('button', { name: '入金の記録を確定する' }))
    expect(onRecord).toHaveBeenCalledWith({ loanVersion: 2, scheduleItemId: null, receivedOn: '2026-12-03', amount: 1_001_000 })
  })

  it('catches an amount that is not a number, and sends nothing', async () => {
    const { onRecord } = await renderRecording()
    await userEvent.click(rows().getByRole('radio', { name: /ドローダウン #1401/ }))
    await userEvent.type(screen.getByLabelText('入金額(円)'), '二千百万')
    await userEvent.click(screen.getByRole('button', { name: '入金の記録を確定する' }))
    expect(onRecord).not.toHaveBeenCalled()
    expect(screen.getByLabelText('入金額(円)')).toHaveAccessibleDescription('数値で入力してください。')
  })

  it('cannot be confirmed twice while it is being recorded', async () => {
    await renderRecording({ busy: true })
    expect(screen.getByRole('button', { name: '記録しています…' })).toBeDisabled()
  })

  it('shows the condition a date received breaks, keeping the input (A3)', async () => {
    await renderRecording({
      error: new ApiError(400, '入力に誤りがあります。', '/problems/invalid-input', [
        { field: 'receivedOn', message: '入金日は選んだ行の返済日(2026-11-05)以降にしてください。' },
        { field: 'scheduleItemId', message: '入金を記録する行を選んでください。' },
      ]),
    })
    expect(screen.getByLabelText('入金日')).toHaveAccessibleDescription('入金日は選んだ行の返済日(2026-11-05)以降にしてください。')
    expect(screen.getByRole('group', { name: /入金を記録する返済予定表の行/ })).toHaveAccessibleDescription(
      '入金を記録する行を選んでください。',
    )
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it('shows the row’s amount when the amount differs, and offers to read the loan again (A2)', async () => {
    const { onReload } = await renderRecording({
      error: new ApiError(
        409,
        '入金額が、行の額 21,000,001 円(元本 20,000,000 円、利息 1,000,001 円)と違います。一部入金と超過の入金は記録できません。',
        '/problems/business-rule',
      ),
    })
    expect(screen.getByRole('alert')).toHaveTextContent('行の額 21,000,001 円')
    await userEvent.click(screen.getByRole('button', { name: '最新の内容を読み直す' }))
    expect(onReload).toHaveBeenCalled()
  })

  it('says why the row chosen cannot be recorded and offers to start again from step 2 (A7)', async () => {
    const { onReload } = await renderRecording({
      error: new ApiError(
        409,
        '選んだ行 第 1 回(返済日 2026-12-04)の返済日が来ていないため、入金を記録できません。返済日前の繰上返済は扱いません。',
        '/problems/business-rule',
      ),
    })
    expect(screen.getByRole('alert')).toHaveTextContent('返済日が来ていないため、入金を記録できません。')
    await userEvent.click(screen.getByRole('button', { name: '最新の内容を読み直す' }))
    expect(onReload).toHaveBeenCalled()
  })

  it('says another operation recorded first and offers to start again from step 2 (A4)', async () => {
    const { onReload } = await renderRecording({
      error: new ApiError(409, 'ローンが、別の操作で変わりました。', '/problems/concurrent-change'),
    })
    expect(screen.getByRole('alert')).toHaveTextContent('ローンが、別の操作で変わりました。')
    await userEvent.click(screen.getByRole('button', { name: '最新の内容を読み直す' }))
    expect(onReload).toHaveBeenCalled()
  })

  it('leaves without recording back to the deal’s facility (A5)', async () => {
    await renderRecording()
    expect(screen.getByRole('link', { name: '記録をやめる' })).toHaveAttribute('href', '/deals/1201/facility')
  })

  it('says there is no row to record, and offers no form (A1)', async () => {
    await renderRecording({ view: recordingView({ items: [] }) })
    expect(screen.getByRole('status')).toHaveTextContent('記録する行がありません。')
    expect(screen.queryByRole('button', { name: '入金の記録を確定する' })).not.toBeInTheDocument()
    expect(screen.getByRole('link', { name: '融資案件のファシリティに戻る' })).toHaveAttribute('href', '/deals/1201/facility')
  })

  it('shows no loan before the first drawdown (A1)', async () => {
    await renderRecording({
      view: recordingView({ items: [], loanStatus: null, loanVersion: null, loanShares: [], principalBalance: 0 }),
    })
    expect(screen.getByRole('status')).toHaveTextContent('記録する行がありません。')
    expect(screen.queryByRole('region', { name: /ローンのシェアパイ/ })).not.toBeInTheDocument()
  })

  it('shows each participant’s principal and interest and the loan’s share pie after the repayment (step 9)', async () => {
    await renderRecording({ view: recordingAfter(), recorded: recordedRepayment() })
    expect(screen.getAllByRole('status')[0]).toHaveTextContent(
      'ドローダウン #1401 第 1 回(返済日 2026年11月5日)の入金 21,000,001 円 を記録しました。',
    )
    const distributions = within(screen.getByRole('region', { name: '各参加金融機関への配分' }))
    expect(distributions.getByRole('row', { name: /みなと信託銀行/ })).toHaveTextContent('みなと信託銀行12,250,000 円612,501 円')
    expect(distributions.getByRole('row', { name: /合計/ })).toHaveTextContent('合計20,000,000 円1,000,001 円')
    expect(loanSharePie().getByRole('heading', { name: '入金後のローンのシェアパイ' })).toBeInTheDocument()
    expect(loanSharePie().getByRole('row', { name: /みなと信託銀行/ })).toHaveTextContent('みなと信託銀行36,750,000 円61.25%')
    expect(loanSharePie().getByRole('row', { name: /元本の残高/ })).toHaveTextContent('元本の残高60,000,000 円')
    // The next row can be recorded at once.
    expect(rows().getAllByRole('radio')).toHaveLength(1)
  })

  it('says the loan is paid off once the last row is recorded (BR-006)', async () => {
    await renderRecording({
      view: recordingView({
        items: [],
        loanStatus: 'COMPLETED',
        loanVersion: 4,
        loanShares: recordingView().loanShares.map((share) => ({ ...share, amount: 0 })),
        principalBalance: 0,
      }),
      recorded: recordedRepayment(),
    })
    expect(screen.getAllByRole('status')[0]).toHaveTextContent('ローンは完済済みになりました。')
    expect(loanSharePie().getByText('完済済み')).toBeInTheDocument()
    expect(loanSharePie().getByRole('row', { name: /元本の残高/ })).toHaveTextContent('元本の残高0 円')
  })
})
