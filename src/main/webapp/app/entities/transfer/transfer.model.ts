import { IOperation } from 'app/entities/operation/operation.model';

/**
 * Body of POST /api/transfers.
 */
export interface ITransferRequest {
  fromAccountId: number;
  toAccountId: number;
  amount: number;
  description?: string | null;
}

/**
 * The paired debit and credit of a transfer, with both new balances.
 */
export interface ITransferResult {
  transferRef: string;
  debit: IOperation;
  credit: IOperation;
  fromBalance: number;
  toBalance: number;
}
