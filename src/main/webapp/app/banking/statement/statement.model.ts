import { IOperationSummary } from '../banking.model';

export interface ILabelTotal {
  labelId: number | null;
  label: string;
  credits: number;
  debits: number;
  net: number;
}

export interface IStatement {
  accountId: number;
  accountName?: string | null;
  month: string;
  openingBalance: number;
  closingBalance: number;
  totalCredits: number;
  totalDebits: number;
  operations: IOperationSummary[];
  labelTotals: ILabelTotal[];
}
