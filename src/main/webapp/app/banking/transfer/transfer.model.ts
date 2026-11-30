import { IOperationSummary } from '../banking.model';

export interface ITransferRequest {
  fromAccountId: number;
  toAccountId: number;
  amount: number;
  description?: string | null;
}

export interface ITransferResult {
  transferRef: string;
  debitOperation: IOperationSummary;
  creditOperation: IOperationSummary;
  fromBalance: number;
  toBalance: number;
}
