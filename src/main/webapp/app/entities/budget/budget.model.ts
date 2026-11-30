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
 * How much of a budget the owner's operations have used, as returned by GET api/budgets/{id}/usage.
 * remaining is negative and percentUsed above 100 when the budget is overspent.
 */
export interface IBudgetUsage {
  budgetId: number;
  label: string;
  month: string;
  limit: number;
  spent: number;
  remaining: number;
  percentUsed: number;
}
