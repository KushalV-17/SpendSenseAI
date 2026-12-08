import { ApiError } from '../../../shared/api/client';
export function transactionBody<T extends { amount: string; categoryId?: string }>(values: T) {
  // Validated decimal text is emitted as a JSON number without floating point conversion.
  if (!validAmount(values.amount))
    throw new ApiError('Enter a positive amount with up to two decimal places.');
  const amount = values.amount.replace(/^0+(?=\d)/, '');
  return JSON.stringify({ ...values, amount, categoryId: values.categoryId || null }).replace(
    /"amount":"[\d.]+"/,
    `"amount":${amount}`,
  );
}
export function validAmount(value: string) {
  return /^\d{1,16}(\.\d{1,2})?$/.test(value) && /[1-9]/.test(value);
}
