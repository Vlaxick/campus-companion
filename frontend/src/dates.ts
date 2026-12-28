const zone = 'Europe/Kyiv';
const dayFormatter = new Intl.DateTimeFormat('en-CA', {
  timeZone: zone, year: 'numeric', month: '2-digit', day: '2-digit'
});
export const today = () => dayFormatter.format(new Date());
export function dateObject(date: string) { return new Date(date + 'T12:00:00Z'); }
export function shiftDate(date: string, amount: number) {
  const value = dateObject(date);
  value.setUTCDate(value.getUTCDate() + amount);
  return value.toISOString().slice(0,10);
}
export function formatDate(date: string, options: Intl.DateTimeFormatOptions) {
  return new Intl.DateTimeFormat('uk-UA', { ...options, timeZone: 'UTC' }).format(dateObject(date));
}
export const capital = (text: string) => text ? text[0].toUpperCase() + text.slice(1) : '';
export const shortTime = (value: string) => value.slice(0,5);
export function countLabel(n: number, forms: [string, string, string]) {
  const tenth = n % 100, unit = n % 10;
  return n + ' ' + (tenth >= 11 && tenth <= 14 ? forms[2] : unit === 1 ? forms[0] : unit >= 2 && unit <= 4 ? forms[1] : forms[2]);
}
