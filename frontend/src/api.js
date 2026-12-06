export class ApiError extends Error {
  constructor(message, fields = {}) { super(message); this.fields = fields; }
}
export async function request(path, options = {}) {
  let response;
  try { response = await fetch(`/api/v1${path}`, options); }
  catch (error) {
    if (error.name === 'AbortError') throw error;
    throw new ApiError('Cannot reach SpendSense. Check that the backend is running, then retry.');
  }
  if (response.status === 204) return null;
  const text = await response.text();
  let data;
  try {
    // Keep PostgreSQL NUMERIC money exact, including values beyond Number's safe precision.
    data = JSON.parse(text.replace(/("(?:amount|balance)"\s*:\s*)(-?\d+(?:\.\d+)?)(?=\s*[,}])/g, '$1"$2"'));
  } catch { throw new ApiError('The server returned an unexpected response. Please retry.'); }
  if (!response.ok) { const error = new ApiError(data.message || `Request failed (${response.status}).`, data.fieldErrors); error.status = response.status; throw error; }
  return data;
}
export function transactionBody(values) {
  // Validated decimal text is emitted as a JSON number without floating point conversion.
  if (!validAmount(values.amount)) throw new ApiError('Enter a positive amount with up to two decimal places.');
  const amount = values.amount.replace(/^0+(?=\d)/, '');
  return JSON.stringify({ ...values, amount, categoryId: values.categoryId || null })
    .replace(/"amount":"[\d.]+"/, `"amount":${amount}`);
}
export function validAmount(value) {
  return /^\d{1,16}(\.\d{1,2})?$/.test(value) && /[1-9]/.test(value);
}
export function money(value, currency = 'INR') {
  const text = String(value);
  const negative = text.startsWith('-');
  const [whole, fraction = ''] = (negative ? text.slice(1) : text).split('.');
  return `${negative ? '-' : ''}${currency === 'INR' ? '₹' : currency + ' '}${new Intl.NumberFormat('en-IN').format(BigInt(whole))}.${fraction.padEnd(2, '0')}`;
}
export function dateLabel(value) {
  return new Intl.DateTimeFormat('en-IN', { day: 'numeric', month: 'short', year: 'numeric' })
    .format(new Date(`${value}T12:00:00`));
}
export function today() {
  return new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Kolkata', year: 'numeric', month: '2-digit', day: '2-digit' }).format(new Date());
}
