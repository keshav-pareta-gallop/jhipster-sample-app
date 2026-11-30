import dayjs from 'dayjs/esm';

import { IRecurringOperation, NewRecurringOperation } from './recurring-operation.model';

export const sampleWithRequiredData: IRecurringOperation = {
  id: 6430,
  amount: -950.5,
  description: 'Rent',
  frequency: 'MONTHLY',
  startDate: dayjs('2026-01-31'),
  nextRunDate: dayjs('2026-02-28'),
  active: true,
};

export const sampleWithPartialData: IRecurringOperation = {
  id: 1069,
  amount: 50,
  description: 'Weekly savings',
  frequency: 'WEEKLY',
  startDate: dayjs('2026-03-02'),
  endDate: dayjs('2026-12-28'),
  nextRunDate: dayjs('2026-03-09'),
  active: true,
};

export const sampleWithFullData: IRecurringOperation = {
  id: 13289,
  amount: -39.9,
  description: 'Gym membership',
  frequency: 'DAILY',
  startDate: dayjs('2025-01-15'),
  endDate: dayjs('2026-06-15'),
  nextRunDate: dayjs('2026-06-16'),
  active: false,
};

export const sampleWithNewData: NewRecurringOperation = {
  amount: 3200,
  description: 'Salary',
  frequency: 'MONTHLY',
  startDate: dayjs('2025-06-28'),
  active: true,
  id: null,
};

Object.freeze(sampleWithNewData);
Object.freeze(sampleWithRequiredData);
Object.freeze(sampleWithPartialData);
Object.freeze(sampleWithFullData);
