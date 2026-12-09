import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { ApiError, type DrawdownExecutionView } from '../api/client'
import { executedView, executionView, shortView, stuckView } from '../test/execution'
import { renderWithRouter } from '../test/router'
import { DrawdownExecution } from './DrawdownExecution'

type Props = Parameters<typeof DrawdownExecution>[0]

async function renderExecution(overrides: Partial<Props> = {}) {
  const props: Props = {
    view: executionView(),
    busy: false,
    error: null,
    outcome: undefined,
    onExecute: vi.fn(),
    onCancel: vi.fn(),
    onRespecify: vi.fn(),
    onReload: vi.fn(),
    ...overrides,
  }
  await renderWithRouter(<DrawdownExecution {...props} />)
  return props
}

const contributionsTable = () => within(screen.getByRole('region', { name: '確定した拠出額' }))

describe('DrawdownExecution', () => {
  it('shows each participant’s confirmed contribution and their total (step 2)', async () => {
    await renderExecution()
    expect(screen.getByRole('region', { name: 'ドローダウンの条件' })).toHaveTextContent('10,000,000 円')
    expect(contributionsTable().getByRole('row', { name: /みなと信託銀行/ })).toHaveTextContent(
      'みなと信託銀行5,000,000 円応諾5,000,000 円',
    )
    expect(contributionsTable().getByRole('row', { name: /確定した拠出額の合計/ })).toHaveTextContent(
      '確定した拠出額の合計(引き出す額 10,000,000 円)10,000,000 円',
    )
  })

  it('executes the drawdown with the versions shown (step 3, A7)', async () => {
    const { onExecute } = await renderExecution({ view: executionView({ version: 3, loanVersion: 2 }) })
    await userEvent.click(screen.getByRole('button', { name: '実行を確定する' }))
    expect(onExecute).toHaveBeenCalledWith({ version: 3, loanVersion: 2 })
  })

  it('executes the first drawdown of a facility without a loan (BR-003)', async () => {
    const { onExecute } = await renderExecution()
    await userEvent.click(screen.getByRole('button', { name: '実行を確定する' }))
    expect(onExecute).toHaveBeenCalledWith({ version: 3, loanVersion: null })
  })

  it('cannot be confirmed twice while it is being executed', async () => {
    await renderExecution({ busy: true })
    expect(screen.getByRole('button', { name: '実行しています…' })).toBeDisabled()
  })

  it('shows the participants whose answer is not confirmed, and offers no execution (A1)', async () => {
    const view = executionView()
    await renderExecution({
      view: {
        ...view,
        contributions: view.contributions.map((c) =>
          c.organizationId === 1002 ? c : { ...c, answer: 'PENDING' as const, confirmedAmount: null },
        ),
        confirmedTotal: 5_000_000,
        difference: null,
        blockedReason: 'UNCONFIRMED_ANSWERS',
      },
    })
    expect(screen.getByRole('status')).toHaveTextContent(
      '拠出の回答が確定していない参加金融機関があります: さくら銀行、あおば生命保険',
    )
    expect(contributionsTable().getByRole('row', { name: /あおば生命保険/ })).toHaveTextContent('あおば生命保険3,000,000 円未回答—')
    expect(screen.queryByRole('button', { name: '実行を確定する' })).not.toBeInTheDocument()
    expect(screen.queryByRole('form', { name: '拠出の依頼額の指定し直し' })).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'ドローダウンを取り消す' })).toBeInTheDocument()
  })

  it('lets the lead specify the amounts again when an answer’s approval was rejected or sent back (A1 step 2, BR-011)', async () => {
    const { onRespecify } = await renderExecution({ view: stuckView() })
    expect(screen.getByRole('status')).toHaveTextContent(
      '拠出の回答が確定していない参加金融機関があります: あおば生命保険。回答の稟議が否決されたか差し戻された参加金融機関があります: あおば生命保険。依頼額を指定し直すか、ドローダウンを取り消してください。',
    )
    expect(contributionsTable().getByRole('row', { name: /あおば生命保険/ })).toHaveTextContent(
      'あおば生命保険3,000,000 円未回答(回答の稟議が否決か差し戻し)—',
    )
    expect(contributionsTable().getByRole('row', { name: /みなと信託銀行/ })).toHaveTextContent('みなと信託銀行5,000,000 円応諾5,000,000 円')
    expect(screen.queryByRole('button', { name: '実行を確定する' })).not.toBeInTheDocument()
    const form = within(screen.getByRole('form', { name: '拠出の依頼額の指定し直し' }))
    await userEvent.clear(form.getByLabelText('あおば生命保険'))
    await userEvent.type(form.getByLabelText('あおば生命保険'), '1000000')
    await userEvent.clear(form.getByLabelText('さくら銀行'))
    await userEvent.type(form.getByLabelText('さくら銀行'), '4000000')
    await userEvent.click(form.getByRole('button', { name: '依頼額を指定し直す' }))
    expect(onRespecify).toHaveBeenCalledWith({
      version: 3,
      contributions: [
        { organizationId: 1001, requestedAmount: 4_000_000 },
        { organizationId: 1002, requestedAmount: 5_000_000 },
        { organizationId: 1003, requestedAmount: 1_000_000 },
      ],
    })
  })

  it('shows the amount the confirmed total falls short by, and the amounts to specify again (A2 step 1)', async () => {
    await renderExecution({ view: shortView() })
    expect(screen.getByRole('status')).toHaveTextContent(
      '確定した拠出額の合計が、引き出す額に 3,000,000 円 足りません。依頼額を指定し直すか、ドローダウンを取り消してください。',
    )
    expect(screen.queryByRole('button', { name: '実行を確定する' })).not.toBeInTheDocument()
    const form = within(screen.getByRole('form', { name: '拠出の依頼額の指定し直し' }))
    expect(form.getByRole('row', { name: /みなと信託銀行/ })).toHaveTextContent('5,000,000 円6,000,000 円')
    expect(form.getByLabelText('みなと信託銀行')).toHaveValue('5000000')
    expect(form.getByLabelText('あおば生命保険')).toHaveValue('3000000')
  })

  it('shows the amount an increased answer exceeds the drawdown by (A2 step 1)', async () => {
    const view = executionView()
    await renderExecution({
      view: {
        ...view,
        contributions: view.contributions.map((c) =>
          c.organizationId === 1002 ? { ...c, answer: 'INCREASED' as const, confirmedAmount: 6_000_000 } : c,
        ),
        confirmedTotal: 11_000_000,
        difference: 1_000_000,
        blockedReason: 'AMOUNT_MISMATCH',
      },
    })
    expect(screen.getByRole('status')).toHaveTextContent('確定した拠出額の合計が、引き出す額を 1,000,000 円 超えています。')
  })

  it('sends every participant’s requested amount as specified again (A2 steps 2, 3, BR-011)', async () => {
    const { onRespecify } = await renderExecution({ view: shortView() })
    const form = within(screen.getByRole('form', { name: '拠出の依頼額の指定し直し' }))
    await userEvent.clear(form.getByLabelText('みなと信託銀行'))
    await userEvent.type(form.getByLabelText('みなと信託銀行'), '6,000,000')
    await userEvent.clear(form.getByLabelText('あおば生命保険'))
    await userEvent.type(form.getByLabelText('あおば生命保険'), '2000000')
    await userEvent.click(form.getByRole('button', { name: '依頼額を指定し直す' }))
    expect(onRespecify).toHaveBeenCalledWith({
      version: 3,
      contributions: [
        { organizationId: 1001, requestedAmount: 2_000_000 },
        { organizationId: 1002, requestedAmount: 6_000_000 },
        { organizationId: 1003, requestedAmount: 2_000_000 },
      ],
    })
  })

  it('does not send a requested amount that is not a number', async () => {
    const { onRespecify } = await renderExecution({ view: shortView() })
    const form = within(screen.getByRole('form', { name: '拠出の依頼額の指定し直し' }))
    await userEvent.clear(form.getByLabelText('みなと信託銀行'))
    await userEvent.type(form.getByLabelText('みなと信託銀行'), '六百万')
    await userEvent.click(form.getByRole('button', { name: '依頼額を指定し直す' }))
    expect(onRespecify).not.toHaveBeenCalled()
    expect(form.getByLabelText('みなと信託銀行')).toHaveAccessibleDescription('数値で入力してください。')
  })

  it('shows what the backend says does not meet BR-011, field by field and as a whole (A2 step 3)', async () => {
    await renderExecution({
      view: shortView(),
      error: new ApiError(400, '入力に誤りがあります。', '/problems/invalid-input', [
        { field: 'contributions[1002]', message: '拠出の依頼額は拠出の余地(6,000,000 円)以下にしてください。' },
        { field: 'contributions', message: '合計(9,999,999 円)を、引き出す額(10,000,000 円)に合わせてください。' },
      ]),
    })
    const form = within(screen.getByRole('form', { name: '拠出の依頼額の指定し直し' }))
    expect(form.getByLabelText('みなと信託銀行')).toHaveAccessibleDescription(
      '拠出の依頼額は拠出の余地(6,000,000 円)以下にしてください。',
    )
    expect(form.getByRole('alert')).toHaveTextContent('合計(9,999,999 円)を、引き出す額(10,000,000 円)に合わせてください。')
  })

  it('cancels the drawdown once the lead confirms it (A3, A6)', async () => {
    const { onCancel } = await renderExecution({ view: shortView() })
    await userEvent.click(screen.getByRole('button', { name: 'ドローダウンを取り消す' }))
    const confirm = within(screen.getByRole('group', { name: '取り消しの確定' }))
    expect(screen.queryByRole('form', { name: '拠出の依頼額の指定し直し' })).not.toBeInTheDocument()
    await userEvent.click(confirm.getByRole('button', { name: '取り消しを確定する' }))
    expect(onCancel).toHaveBeenCalledWith({ version: 3 })
  })

  it('keeps the drawdown when the lead does not confirm the cancellation', async () => {
    const { onCancel } = await renderExecution()
    await userEvent.click(screen.getByRole('button', { name: 'ドローダウンを取り消す' }))
    await userEvent.click(screen.getByRole('button', { name: '取り消さない' }))
    expect(screen.queryByRole('group', { name: '取り消しの確定' })).not.toBeInTheDocument()
    expect(onCancel).not.toHaveBeenCalled()
  })

  it('shows the drawdown date before the day, and offers no execution (A4)', async () => {
    await renderExecution({ view: executionView({ blockedReason: 'BEFORE_DRAWDOWN_DATE' }) })
    expect(screen.getByRole('status')).toHaveTextContent(
      '実行日(2026年12月14日)より前のため、まだ実行できません。実行日の当日に実行できます。',
    )
    expect(screen.queryByRole('button', { name: '実行を確定する' })).not.toBeInTheDocument()
  })

  it('offers only the cancellation after the drawdown date (A5, BR-010)', async () => {
    // The backend lets nothing be specified again after the drawdown date (BR-011).
    await renderExecution({ view: { ...shortView(), blockedReason: 'PAST_DRAWDOWN_DATE', respecifiable: false } })
    expect(screen.getByRole('status')).toHaveTextContent('実行日(2026年12月14日)を過ぎたため、実行できません。取り消すだけです。')
    expect(screen.queryByRole('button', { name: '実行を確定する' })).not.toBeInTheDocument()
    expect(screen.queryByRole('form', { name: '拠出の依頼額の指定し直し' })).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'ドローダウンを取り消す' })).toBeInTheDocument()
  })

  it('offers only the cancellation when the drawdown date is no longer a business day (A10 step 1, BR-002)', async () => {
    const { onCancel } = await renderExecution({
      view: executionView({ blockedReason: 'DRAWDOWN_DATE_NOT_BUSINESS_DAY' }),
    })
    expect(screen.getByRole('status')).toHaveTextContent(
      '実行日(2026年12月14日)が銀行営業日でなくなったため、実行できません。取り消すだけです。',
    )
    expect(screen.queryByRole('button', { name: '実行を確定する' })).not.toBeInTheDocument()
    expect(screen.queryByRole('form', { name: '拠出の依頼額の指定し直し' })).not.toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'ドローダウンを取り消す' }))
    await userEvent.click(
      within(screen.getByRole('group', { name: '取り消しの確定' })).getByRole('button', { name: '取り消しを確定する' }),
    )
    expect(onCancel).toHaveBeenCalledWith({ version: 3 })
  })

  it('shows that the repayment schedule cannot be made, and offers no execution (A9, BR-005)', async () => {
    await renderExecution({ view: executionView({ blockedReason: 'SCHEDULE_NOT_POSSIBLE' }) })
    expect(screen.getByRole('status')).toHaveTextContent(
      'この返済期間と年利では、最終回より前に元本の残りがなくなるため、返済予定表を作れません。実行できません。',
    )
    expect(screen.queryByRole('button', { name: '実行を確定する' })).not.toBeInTheDocument()
    expect(screen.queryByRole('form', { name: '拠出の依頼額の指定し直し' })).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'ドローダウンを取り消す' })).toBeInTheDocument()
  })

  it('tells that another operation changed the drawdown or the loan, and reads it again (A7)', async () => {
    const { onReload } = await renderExecution({
      error: new ApiError(409, 'ローンが、別の操作で変わりました。', '/problems/concurrent-change'),
    })
    expect(screen.getByRole('alert')).toHaveTextContent('ローンが、別の操作で変わりました。')
    await userEvent.click(screen.getByRole('button', { name: '最新の内容を読み直す' }))
    expect(onReload).toHaveBeenCalled()
  })

  it('shows a rule the backend refused the execution with (step 4)', async () => {
    await renderExecution({
      error: new ApiError(409, 'ローンの持分がファシリティの持分を超えるため、実行できません。', '/problems/business-rule'),
    })
    expect(screen.getByRole('alert')).toHaveTextContent('ローンの持分がファシリティの持分を超えるため、実行できません。')
  })

  it('leaves without executing and changes nothing (A8)', async () => {
    const { onExecute, onCancel } = await renderExecution()
    expect(screen.getByRole('link', { name: '実行をやめる' })).toHaveAttribute('href', '/facilities/1301/drawdown')
    expect(onExecute).not.toHaveBeenCalled()
    expect(onCancel).not.toHaveBeenCalled()
  })

  it('shows the loan’s share pie and the repayment schedule once executed (step 8)', async () => {
    await renderExecution({ view: executedView(), outcome: 'EXECUTED' })
    expect(screen.getByText('ドローダウンを実行しました。借り手と各参加金融機関にお知らせを届けました。')).toBeInTheDocument()
    const pie = within(screen.getByRole('region', { name: 'ローンのシェアパイ' }))
    expect(pie.getByText(/2026年12月14日 10:05/)).toBeInTheDocument()
    expect(pie.getByRole('row', { name: /みなと信託銀行/ })).toHaveTextContent('みなと信託銀行5,000,000 円50.00%')
    expect(pie.getByRole('row', { name: /元本の残高/ })).toHaveTextContent('元本の残高10,000,000 円')
    const schedule = within(screen.getByRole('region', { name: '返済予定表' }))
    expect(schedule.getAllByRole('row').map((row) => row.textContent)).toEqual([
      '回返済日元本利息支払額',
      '12027年1月14日3,330,003 円10,000 円3,340,003 円',
      '22027年2月15日3,333,334 円6,669 円3,340,003 円',
      '32027年3月15日3,336,663 円3,336 円3,339,999 円',
      '合計10,000,000 円20,005 円10,020,005 円',
    ])
    expect(screen.queryByRole('button', { name: '実行を確定する' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'ドローダウンを取り消す' })).not.toBeInTheDocument()
  })

  it('shows a cancelled drawdown with nothing left to do (A3, A5, A6)', async () => {
    const cancelled: DrawdownExecutionView = { ...shortView(), status: 'CANCELLED', blockedReason: 'DRAWDOWN_CANCELLED' }
    await renderExecution({ view: cancelled, outcome: 'CANCELLED' })
    expect(screen.getByText('ドローダウンを取り消しました。各参加金融機関にお知らせを届けました。')).toBeInTheDocument()
    expect(screen.getByText('ドローダウンは取り消し済みです。実行も、依頼額の指定し直しもできません。')).toBeInTheDocument()
    expect(screen.queryByRole('button')).not.toBeInTheDocument()
    expect(screen.queryByRole('form', { name: '拠出の依頼額の指定し直し' })).not.toBeInTheDocument()
  })

  it('tells that the changed participants’ answers are pending again after specifying (A2 step 4)', async () => {
    await renderExecution({ view: executionView({ blockedReason: 'UNCONFIRMED_ANSWERS' }), outcome: 'RESPECIFIED' })
    expect(
      screen.getByText(
        '拠出の依頼額を指定し直しました。依頼額を変えた参加金融機関の回答は未回答に戻り、拠出の依頼を届けました。',
      ),
    ).toBeInTheDocument()
  })

  it('tells that nothing changed when the amounts specified again are the amounts requested now (BR-011)', async () => {
    await renderExecution({ view: shortView(), outcome: 'UNCHANGED' })
    expect(screen.getByText('依頼額を変えた参加金融機関がないため、何も変えていません。')).toBeInTheDocument()
  })
})
