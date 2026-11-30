import { Service } from '@angular/core';
import { FormControl, FormGroup, Validators } from '@angular/forms';

import { IBudget, NewBudget } from '../budget.model';

/** Month in YYYY-MM format, same rule as Budget.MONTH_REGEX on the server. */
export const BUDGET_MONTH_PATTERN = /^\d{4}-(0[1-9]|1[0-2])$/;

/** Smallest accepted limit: the server requires a limit strictly greater than 0 with 2 decimals. */
export const BUDGET_LIMIT_MIN = 0.01;

/** Current month (UTC) as YYYY-MM, the same time zone the server uses for the usage window. */
export const currentMonth = (now: Date = new Date()): string => now.toISOString().slice(0, 7);

/**
 * A partial Type with required key is used as form input.
 */
type PartialWithRequiredKeyOf<T extends { id: unknown }> = Partial<Omit<T, 'id'>> & { id: T['id'] };

/**
 * Type for createFormGroup and resetForm argument.
 * It accepts IBudget for edit and NewBudgetFormGroupInput for create.
 */
type BudgetFormGroupInput = IBudget | PartialWithRequiredKeyOf<NewBudget>;

type BudgetFormDefaults = Pick<NewBudget, 'id' | 'month'>;

type BudgetFormGroupContent = {
  id: FormControl<IBudget['id'] | NewBudget['id']>;
  label: FormControl<IBudget['label']>;
  month: FormControl<IBudget['month']>;
  limitAmount: FormControl<IBudget['limitAmount']>;
};

export type BudgetFormGroup = FormGroup<BudgetFormGroupContent>;

@Service()
export class BudgetFormService {
  createBudgetFormGroup(budget?: BudgetFormGroupInput): BudgetFormGroup {
    const budgetRawValue = {
      ...this.getFormDefaults(),
      ...(budget ?? { id: null }),
    };

    return new FormGroup<BudgetFormGroupContent>({
      id: new FormControl(
        { value: budgetRawValue.id, disabled: true },
        {
          nonNullable: true,
          validators: [Validators.required],
        },
      ),
      label: new FormControl(budgetRawValue.label, {
        validators: [Validators.required],
      }),
      month: new FormControl(budgetRawValue.month, {
        validators: [Validators.required, Validators.pattern(BUDGET_MONTH_PATTERN)],
      }),
      limitAmount: new FormControl(budgetRawValue.limitAmount, {
        validators: [Validators.required, Validators.min(BUDGET_LIMIT_MIN)],
      }),
    });
  }

  getBudget(form: BudgetFormGroup): IBudget | NewBudget {
    return form.getRawValue();
  }

  resetForm(form: BudgetFormGroup, budget: BudgetFormGroupInput): void {
    const budgetRawValue = { ...this.getFormDefaults(), ...budget };
    form.reset({
      ...budgetRawValue,
      id: { value: budgetRawValue.id, disabled: true },
    });
  }

  private getFormDefaults(): BudgetFormDefaults {
    return {
      id: null,
      month: currentMonth(),
    };
  }
}
