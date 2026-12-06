import { approvalRequestIdOf, requestValueLabel, routeStepLabel, subjectTypeLabel } from './approval'
import { formatDateTime } from './format'

describe('approval labels', () => {
  it('reads the approval request a notice is about (UC-031 A5)', () => {
    expect(approvalRequestIdOf('approval-request:12')).toBe(12)
    expect(approvalRequestIdOf('deal:12')).toBeUndefined()
    expect(approvalRequestIdOf(null)).toBeUndefined()
  })

  it('names a step by its kind, order and position', () => {
    expect(routeStepLabel({ kind: 'MAIN', order: 2, positionName: '部長' })).toBe('承認 2 段目(部長)')
    expect(routeStepLabel({ kind: 'CONSULTATION', order: null, positionName: null })).toBe('合議先')
  })

  it('formats a local date-time', () => {
    expect(formatDateTime('2026-12-01T09:05:30')).toBe('2026年12月1日 9:05')
  })
})

describe('requestValueLabel', () => {
  it('labels the values the facility module sends', () => {
    expect(requestValueLabel('amount', 1800000000)).toEqual({ label: '金額', text: '1,800,000,000 円' })
    expect(requestValueLabel('end_date', '2028-03-31')).toEqual({ label: '引き出せる期間の終了', text: '2028年3月31日' })
    expect(requestValueLabel('shares', '1001=300000000;1002=1000000000')).toEqual({
      label: '持分',
      text: '組織 1001: 300,000,000 円 / 組織 1002: 1,000,000,000 円',
    })
  })

  it('labels the values the loan module sends for a contribution answer (UC-017 BR-004)', () => {
    expect(requestValueLabel('requested_amount', '6000000')).toEqual({ label: '依頼額', text: '6,000,000 円' })
    expect(requestValueLabel('answer', 'INCREASED')).toEqual({ label: '回答', text: '増額' })
    expect(requestValueLabel('contribution_amount', '7000000')).toEqual({ label: '拠出額', text: '7,000,000 円' })
    expect(subjectTypeLabel('DRAWDOWN_CONTRIBUTION')).toBe('ドローダウンへの拠出の回答')
  })

  it('shows any other value as it is', () => {
    expect(requestValueLabel('grade', 'A')).toEqual({ label: 'grade', text: 'A' })
  })
})
