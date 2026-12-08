import { it, expect } from 'vitest';
import { suggestBankMapping } from './mapping';
const headers = [
  'S No.',
  'Value Date',
  'Transaction Date',
  'Cheque Number',
  'Transaction Remarks',
  'Withdrawal Amount(INR)',
  'Deposit Amount(INR)',
  'Balance(INR)',
];
it('suggests visible bank columns without treating cheque numbers as unique references', () => {
  expect(suggestBankMapping(headers, [['1', '01/11/2026', '01/11/2026']])).toMatchObject({
    dateColumn: 'Transaction Date',
    descriptionColumn: 'Transaction Remarks',
    debitColumn: 'Withdrawal Amount(INR)',
    creditColumn: 'Deposit Amount(INR)',
    balanceColumn: 'Balance(INR)',
    referenceColumn: '',
    dateFormat: 'dd/MM/yyyy',
  });
  expect(suggestBankMapping(headers, [['1', '2026-11-01', '2026-11-01']])?.dateFormat).toBe(
    'yyyy-MM-dd',
  );
});
it('leaves unknown statement layouts for explicit mapping', () => {
  expect(suggestBankMapping(['Date', 'Narration', 'Amount'], [])).toBeNull();
});
