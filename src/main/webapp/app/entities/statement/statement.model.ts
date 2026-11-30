import { ILabel } from 'app/entities/label/label.model';

export interface IStatementOperation {
  id: number;
  /** ISO instant, UTC. */
  date: string;
  description?: string | null;
  amount: number;
  labels?: Pick<ILabel, 'id' | 'label'>[] | null;
  recurringOperation?: { id: number } | null;
  transferRef?: string | null;
}

/**
 * Totals of one label; an operation with several labels counts toward each of them. Debits are zero or negative.
 */
export interface ILabelTotal {
  labelId: number | null;
  label: string;
  credits: number;
  debits: number;
  net: number;
  count: number;
}

/**
 * Monthly statement (months are cut in UTC). Debits are zero or negative.
 */
export interface IStatement {
  account: { id: number; name: string };
  month: string;
  openingBalance: number;
  closingBalance: number;
  totalCredits: number;
  totalDebits: number;
  operations: IStatementOperation[];
  labelTotals: ILabelTotal[];
}
