const yen = new Intl.NumberFormat('ja-JP')

/** An amount in whole yen (C-013), e.g. "1,200,000,000 円". */
export function formatYen(amount: number): string {
  return `${yen.format(amount)} 円`
}

/** An ISO date (YYYY-MM-DD) as "2027年4月1日". */
export function formatDate(isoDate: string): string {
  const [year, month, day] = isoDate.split('-').map(Number)
  return `${year}年${month}月${day}日`
}

/** An ISO local date-time (YYYY-MM-DDTHH:mm:ss) as "2026年12月1日 9:05". */
export function formatDateTime(isoDateTime: string): string {
  const [date = '', time = '00:00'] = isoDateTime.split('T')
  const [hour = '0', minute = '00'] = time.split(':')
  return `${formatDate(date)} ${Number(hour)}:${minute}`
}

const percent = new Intl.NumberFormat('ja-JP', { maximumFractionDigits: 6 })

/** A rate in percent per year, e.g. "1.25%". */
export function formatPercent(rate: number): string {
  return `${percent.format(rate)}%`
}
