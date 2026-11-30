import { IBudget, IBudgetUsage, NewBudget } from './budget.model';

export const sampleWithRequiredData: IBudget = {
  id: 24118,
  month: '2026-11',
  limitAmount: 400,
  label: { id: 1, label: 'Groceries' },
};

export const sampleWithPartialData: IBudget = {
  id: 30412,
  month: '2026-10',
  limitAmount: 150,
  label: { id: 2, label: 'Leisure' },
};

export const sampleWithFullData: IBudget = {
  id: 9157,
  month: '2026-12',
  limitAmount: 120,
  label: { id: 3, label: 'Transport' },
  user: { id: 2, login: 'user' },
};

export const sampleWithNewData: NewBudget = {
  month: '2026-11',
  limitAmount: 250,
  label: { id: 1, label: 'Groceries' },
  id: null,
};

export const sampleUsage: IBudgetUsage = {
  budgetId: 24118,
  label: 'Groceries',
  month: '2026-11',
  limit: 400,
  spent: 310.4,
  remaining: 89.6,
  percentUsed: 77.6,
};

Object.freeze(sampleWithNewData);
Object.freeze(sampleWithRequiredData);
Object.freeze(sampleWithPartialData);
Object.freeze(sampleWithFullData);
Object.freeze(sampleUsage);
