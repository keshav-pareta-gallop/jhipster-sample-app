import { IBudget, IBudgetUsage, NewBudget } from './budget.model';

export const sampleWithRequiredData: IBudget = {
  id: 2847,
  month: '2026-11',
  limitAmount: 400,
};

export const sampleWithPartialData: IBudget = {
  id: 9311,
  month: '2026-12',
  limitAmount: 150.5,
  label: { id: 1, label: 'Groceries' },
};

export const sampleWithFullData: IBudget = {
  id: 23011,
  month: '2027-01',
  limitAmount: 80,
  label: { id: 2, label: 'Transport' },
  user: { id: 2, login: 'user' },
};

export const sampleWithNewData: NewBudget = {
  month: '2026-11',
  limitAmount: 200,
  label: { id: 3, label: 'Leisure' },
  id: null,
};

export const sampleUsage: IBudgetUsage = {
  budgetId: 23011,
  label: { id: 2, label: 'Transport' },
  month: '2027-01',
  limit: 80,
  spent: 89.6,
  remaining: -9.6,
  percentUsed: 112,
};

Object.freeze(sampleWithNewData);
Object.freeze(sampleWithRequiredData);
Object.freeze(sampleWithPartialData);
Object.freeze(sampleWithFullData);
Object.freeze(sampleUsage);
