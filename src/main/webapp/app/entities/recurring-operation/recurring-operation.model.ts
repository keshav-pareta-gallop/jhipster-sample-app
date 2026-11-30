import dayjs from 'dayjs/esm';

import { IBankAccount } from 'app/entities/bank-account/bank-account.model';
import { Frequency } from 'app/entities/enumerations/frequency.model';
import { ILabel } from 'app/entities/label/label.model';

export interface IRecurringOperation {
  id: number;
  amount?: number | null;
  description?: string | null;
  frequency?: keyof typeof Frequency | null;
  startDate?: dayjs.Dayjs | null;
  endDate?: dayjs.Dayjs | null;
  /** Managed by the server: the next period the scheduler will post. */
  nextRunDate?: dayjs.Dayjs | null;
  active?: boolean | null;
  bankAccount?: IBankAccount | null;
  labels?: ILabel[] | null;
}

export type NewRecurringOperation = Omit<IRecurringOperation, 'id'> & { id: null };
