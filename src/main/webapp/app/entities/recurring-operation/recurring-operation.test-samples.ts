import dayjs from 'dayjs/esm';

import { IRecurringOperation, NewRecurringOperation } from './recurring-operation.model';

export const sampleWithRequiredData: IRecurringOperation = {
  id: 8264,
  amount: -950,
  frequency: 'MONTHLY',
  startDate: dayjs('2026-11-01'),
  active: true,
};

export const sampleWithPartialData: IRecurringOperation = {
  id: 2731,
  amount: 3200,
  description: 'Salary',
  frequency: 'MONTHLY',
  startDate: dayjs('2026-01-28'),
  nextRunDate: dayjs('2026-12-28'),
  active: true,
};

export const sampleWithFullData: IRecurringOperation = {
  id: 17512,
  amount: -39.9,
  description: 'Gym',
  frequency: 'WEEKLY',
  startDate: dayjs('2026-03-02'),
  endDate: dayjs('2027-03-01'),
  nextRunDate: dayjs('2026-12-07'),
  active: false,
};

export const sampleWithNewData: NewRecurringOperation = {
  amount: -5,
  frequency: 'DAILY',
  startDate: dayjs('2026-12-01'),
  active: true,
  id: null,
};

Object.freeze(sampleWithNewData);
Object.freeze(sampleWithRequiredData);
Object.freeze(sampleWithPartialData);
Object.freeze(sampleWithFullData);
