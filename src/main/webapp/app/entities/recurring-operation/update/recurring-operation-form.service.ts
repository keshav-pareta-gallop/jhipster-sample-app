import { Service } from '@angular/core';
import { AbstractControl, FormControl, FormGroup, ValidationErrors, ValidatorFn, Validators } from '@angular/forms';

import dayjs from 'dayjs/esm';

import { DATE_FORMAT } from 'app/config';
import { IRecurringOperation, NewRecurringOperation } from '../recurring-operation.model';

/**
 * A partial Type with required key is used as form input.
 */
type PartialWithRequiredKeyOf<T extends { id: unknown }> = Partial<Omit<T, 'id'>> & { id: T['id'] };

/**
 * Type for createFormGroup and resetForm argument.
 * It accepts IRecurringOperation for edit and NewRecurringOperationFormGroupInput for create.
 */
type RecurringOperationFormGroupInput = IRecurringOperation | PartialWithRequiredKeyOf<NewRecurringOperation>;

/**
 * Type that converts some properties for forms (dates are edited as `YYYY-MM-DD` strings with `<input type="date">`).
 */
type FormValueOf<T extends IRecurringOperation | NewRecurringOperation> = Omit<T, 'startDate' | 'endDate' | 'nextRunDate'> & {
  startDate?: string | null;
  endDate?: string | null;
  nextRunDate?: string | null;
};

type RecurringOperationFormRawValue = FormValueOf<IRecurringOperation>;

type NewRecurringOperationFormRawValue = FormValueOf<NewRecurringOperation>;

type RecurringOperationFormDefaults = Pick<NewRecurringOperation, 'id' | 'active' | 'frequency' | 'startDate' | 'labels'>;

type RecurringOperationFormGroupContent = {
  id: FormControl<RecurringOperationFormRawValue['id'] | NewRecurringOperation['id']>;
  amount: FormControl<RecurringOperationFormRawValue['amount']>;
  description: FormControl<RecurringOperationFormRawValue['description']>;
  frequency: FormControl<RecurringOperationFormRawValue['frequency']>;
  startDate: FormControl<RecurringOperationFormRawValue['startDate']>;
  endDate: FormControl<RecurringOperationFormRawValue['endDate']>;
  nextRunDate: FormControl<RecurringOperationFormRawValue['nextRunDate']>;
  active: FormControl<RecurringOperationFormRawValue['active']>;
  bankAccount: FormControl<RecurringOperationFormRawValue['bankAccount']>;
  labels: FormControl<RecurringOperationFormRawValue['labels']>;
};

export type RecurringOperationFormGroup = FormGroup<RecurringOperationFormGroupContent>;

/** Amount must be a non-zero number with at most 2 decimals (mirrors the server rule `error.nonzeroamount`). */
export const nonZeroTwoDecimalsValidator: ValidatorFn = (control: AbstractControl): ValidationErrors | null => {
  const value: unknown = control.value;
  if (value === null || value === undefined || value === '') {
    return null;
  }
  const num = Number(value);
  if (Number.isNaN(num)) {
    return { number: true };
  }
  if (num === 0) {
    return { nonZero: true };
  }
  const text = typeof value === 'string' ? value : num.toString();
  if (!/^-?\d+(\.\d{1,2})?$/.test(text)) {
    return { decimals: true };
  }
  return null;
};

/** Cross-field validator: endDate (when set) must not be before startDate. */
export const dateRangeValidator: ValidatorFn = (group: AbstractControl): ValidationErrors | null => {
  const start = group.get('startDate')?.value as string | null | undefined;
  const end = group.get('endDate')?.value as string | null | undefined;
  if (start && end && end < start) {
    return { dateRange: true };
  }
  return null;
};

@Service()
export class RecurringOperationFormService {
  createRecurringOperationFormGroup(recurringOperation?: RecurringOperationFormGroupInput): RecurringOperationFormGroup {
    const recurringOperationRawValue = this.convertRecurringOperationToRecurringOperationRawValue({
      ...this.getFormDefaults(),
      ...(recurringOperation ?? { id: null }),
    });

    return new FormGroup<RecurringOperationFormGroupContent>(
      {
        id: new FormControl(
          { value: recurringOperationRawValue.id, disabled: true },
          {
            nonNullable: true,
            validators: [Validators.required],
          },
        ),
        amount: new FormControl(recurringOperationRawValue.amount, {
          validators: [Validators.required, nonZeroTwoDecimalsValidator],
        }),
        description: new FormControl(recurringOperationRawValue.description, {
          validators: [Validators.required, Validators.minLength(1), Validators.maxLength(255)],
        }),
        frequency: new FormControl(recurringOperationRawValue.frequency, {
          validators: [Validators.required],
        }),
        startDate: new FormControl(recurringOperationRawValue.startDate, {
          validators: [Validators.required],
        }),
        endDate: new FormControl(recurringOperationRawValue.endDate),
        nextRunDate: new FormControl({ value: recurringOperationRawValue.nextRunDate, disabled: true }),
        active: new FormControl(recurringOperationRawValue.active),
        bankAccount: new FormControl(recurringOperationRawValue.bankAccount, {
          validators: [Validators.required],
        }),
        labels: new FormControl(recurringOperationRawValue.labels ?? []),
      },
      { validators: [dateRangeValidator] },
    );
  }

  getRecurringOperation(form: RecurringOperationFormGroup): IRecurringOperation | NewRecurringOperation {
    return this.convertRecurringOperationRawValueToRecurringOperation(form.getRawValue());
  }

  resetForm(form: RecurringOperationFormGroup, recurringOperation: RecurringOperationFormGroupInput): void {
    const recurringOperationRawValue = this.convertRecurringOperationToRecurringOperationRawValue({
      ...this.getFormDefaults(),
      ...recurringOperation,
    });
    form.reset({
      ...recurringOperationRawValue,
      id: { value: recurringOperationRawValue.id, disabled: true },
      nextRunDate: { value: recurringOperationRawValue.nextRunDate, disabled: true },
    });
  }

  private getFormDefaults(): RecurringOperationFormDefaults {
    return {
      id: null,
      active: true,
      frequency: 'MONTHLY',
      startDate: dayjs().startOf('day'),
      labels: [],
    };
  }

  private convertRecurringOperationRawValueToRecurringOperation(
    rawRecurringOperation: RecurringOperationFormRawValue | NewRecurringOperationFormRawValue,
  ): IRecurringOperation | NewRecurringOperation {
    return {
      ...rawRecurringOperation,
      startDate: rawRecurringOperation.startDate ? dayjs(rawRecurringOperation.startDate, DATE_FORMAT) : null,
      endDate: rawRecurringOperation.endDate ? dayjs(rawRecurringOperation.endDate, DATE_FORMAT) : null,
      nextRunDate: rawRecurringOperation.nextRunDate ? dayjs(rawRecurringOperation.nextRunDate, DATE_FORMAT) : null,
    };
  }

  private convertRecurringOperationToRecurringOperationRawValue(
    recurringOperation: IRecurringOperation | (Partial<NewRecurringOperation> & RecurringOperationFormDefaults),
  ): RecurringOperationFormRawValue | PartialWithRequiredKeyOf<NewRecurringOperationFormRawValue> {
    return {
      ...recurringOperation,
      startDate: recurringOperation.startDate ? recurringOperation.startDate.format(DATE_FORMAT) : undefined,
      endDate: recurringOperation.endDate ? recurringOperation.endDate.format(DATE_FORMAT) : undefined,
      nextRunDate: recurringOperation.nextRunDate ? recurringOperation.nextRunDate.format(DATE_FORMAT) : undefined,
      labels: recurringOperation.labels ?? [],
    };
  }
}
