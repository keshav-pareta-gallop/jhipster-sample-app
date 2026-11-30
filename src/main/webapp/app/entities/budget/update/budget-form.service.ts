import { Service } from '@angular/core';
import { AbstractControl, FormControl, FormGroup, ValidationErrors, Validators } from '@angular/forms';

import { IBudget, NewBudget } from '../budget.model';

/** Same rule as the server: YYYY-MM with a month from 01 to 12. */
export const BUDGET_MONTH_PATTERN = /^\d{4}-(0[1-9]|1[0-2])$/;

/**
 * Fails with { positive: true } when the value is set and not greater than 0. Empty values are left to Validators.required.
 */
export function positiveValidator(control: AbstractControl): ValidationErrors | null {
  const value = control.value;
  if (value === null || value === undefined || value === '') {
    return null;
  }
  return Number(value) > 0 ? null : { positive: true };
}

/**
 * A partial Type with required key is used as form input.
 */
type PartialWithRequiredKeyOf<T extends { id: unknown }> = Partial<Omit<T, 'id'>> & { id: T['id'] };

/**
 * Type for createFormGroup and resetForm argument.
 * It accepts IBudget for edit and NewBudgetFormGroupInput for create.
 */
type BudgetFormGroupInput = IBudget | PartialWithRequiredKeyOf<NewBudget>;

type BudgetFormDefaults = Pick<NewBudget, 'id'>;

type BudgetFormGroupContent = {
  id: FormControl<IBudget['id'] | NewBudget['id']>;
  label: FormControl<IBudget['label']>;
  month: FormControl<IBudget['month']>;
  limitAmount: FormControl<IBudget['limitAmount']>;
};

export type BudgetFormGroup = FormGroup<BudgetFormGroupContent>;

/**
 * The owner is not part of the form: the server always assigns it.
 */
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
      label: new FormControl(budgetRawValue.label ?? null, {
        validators: [Validators.required],
      }),
      month: new FormControl(budgetRawValue.month ?? null, {
        validators: [Validators.required, Validators.pattern(BUDGET_MONTH_PATTERN)],
      }),
      limitAmount: new FormControl(budgetRawValue.limitAmount ?? null, {
        validators: [Validators.required, positiveValidator],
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
    };
  }
}
