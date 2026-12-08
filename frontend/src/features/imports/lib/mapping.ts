import type { CsvMapping } from '../types';
const bankHeaders = [
  'sno',
  'valuedate',
  'transactiondate',
  'chequenumber',
  'transactionremarks',
  'withdrawalamountinr',
  'depositamountinr',
  'balanceinr',
];
export function suggestBankMapping(
  headers: string[],
  samples: string[][],
): Partial<CsvMapping> | null {
  if (
    headers.length !== bankHeaders.length ||
    !headers.every(
      (value, index) => value.toLowerCase().replace(/[\s.()]/g, '') === bankHeaders[index],
    )
  )
    return null;
  const dates = samples.map((row) => row[2]).filter(Boolean);
  return {
    dateColumn: headers[2],
    descriptionColumn: headers[4],
    debitColumn: headers[5],
    creditColumn: headers[6],
    amountColumn: '',
    balanceColumn: headers[7],
    referenceColumn: '',
    dateFormat:
      dates.length > 0 && dates.every((date) => /^\d{4}-\d{2}-\d{2}$/.test(date))
        ? 'yyyy-MM-dd'
        : 'dd/MM/yyyy',
  };
}
