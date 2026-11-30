import { ILabel } from 'app/entities/label/label.model';
import { IUser } from 'app/entities/user/user.model';

export interface IBudget {
  id: number;
  month?: string | null;
  limitAmount?: number | null;
  label?: Pick<ILabel, 'id' | 'label'> | null;
  user?: Pick<IUser, 'id' | 'login'> | null;
}

export type NewBudget = Omit<IBudget, 'id'> & { id: null };

/**
 * Usage of a budget as returned by GET /api/budgets/{id}/usage.
 * Amounts are computed by the server; percentUsed is not capped at 100.
 */
export interface IBudgetUsage {
  budgetId: number;
  label?: Pick<ILabel, 'id' | 'label'> | null;
  month: string;
  limit: number;
  spent: number;
  remaining: number;
  percentUsed: number;
}

/** Bootstrap background class of the usage progress bar: green under 80%, amber from 80% to 100%, red over 100%. */
export const progressClass = (percent: number | null | undefined): 'bg-success' | 'bg-warning' | 'bg-danger' => {
  const value = percent ?? 0;
  if (value > 100) {
    return 'bg-danger';
  }
  if (value >= 80) {
    return 'bg-warning';
  }
  return 'bg-success';
};

/** Width of the usage progress bar in percent, capped to [0, 100] so it stays on screen. */
export const progressWidth = (percent: number | null | undefined): number => Math.max(0, Math.min(percent ?? 0, 100));
