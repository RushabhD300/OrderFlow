const currency = new Intl.NumberFormat('en-US', { style: 'currency', currency: 'USD' })
const dateTime = new Intl.DateTimeFormat('en-US', { dateStyle: 'medium', timeStyle: 'short' })

export const formatMoney = (amount: number) => currency.format(amount)

// The API sends server-local LocalDateTime values without an offset
export const formatDateTime = (iso: string) => dateTime.format(new Date(iso))

export const titleCase = (value: string) => value.charAt(0) + value.slice(1).toLowerCase()
