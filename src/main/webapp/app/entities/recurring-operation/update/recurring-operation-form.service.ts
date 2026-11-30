import { Service } from '@angular/core';
import { AbstractControl, FormControl, FormGroup, ValidationErrors, ValidatorFn, Validators } from '@angular/forms';

import dayjs from 'dayjs/esm';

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

type RecurringOperationFormDefaults = Pick<NewRecurringOperation, 'id' | 'startDate' | 'active' | 'labels'>;

/**
 * nextRunDate is managed by the server and is not part of the form.
 */
type RecurringOperationFormGroupContent = {
  id: FormControl<IRecurringOperation['id'] | NewRecurringOperation['id']>;
  amount: FormControl<IRecurringOperation['amount']>;
  description: FormControl<IRecurringOperation['description']>;
  frequency: FormControl<IRecurringOperation['frequency']>;
  startDate: FormControl<IRecurringOperation['startDate']>;
  endDate: FormControl<IRecurringOperation['endDate']>;
  active: FormControl<IRecurringOperation['active']>;
  bankAccount: FormControl<IRecurringOperation['bankAccount']>;
  labels: FormControl<IRecurringOperation['labels']>;
};

export type RecurringOperationFormGroup = FormGroup<RecurringOperationFormGroupContent>;

/**
 * The amount of a recurring operation must not be zero.
 */
export const nonZeroValidator: ValidatorFn = (control: AbstractControl): ValidationErrors | null =>
  control.value !== null && control.value !== undefined && control.value !== '' && Number(control.value) === 0 ? { nonzero: true } : null;

/**
 * The end date, when set, must not be before the start date. The error is reported on the group as {@code daterange}.
 */
export const dateRangeValidator: ValidatorFn = (group: AbstractControl): ValidationErrors | null => {
  const startDate = group.get('startDate')?.value as dayjs.Dayjs | null | undefined;
  const endDate = group.get('endDate')?.value as dayjs.Dayjs | null | undefined;
  return startDate && endDate && dayjs.isDayjs(startDate) && dayjs.isDayjs(endDate) && endDate.isBefore(startDate, 'day')
    ? { daterange: true }
    : null;
};

@Service()
export class RecurringOperationFormService {
  createRecurringOperationFormGroup(recurringOperation?: RecurringOperationFormGroupInput): RecurringOperationFormGroup {
    const recurringOperationRawValue = {
      ...this.getFormDefaults(),
      ...(recurringOperation ?? { id: null }),
    };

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
          validators: [Validators.required, nonZeroValidator],
        }),
        description: new FormControl(recurringOperationRawValue.description, {
          validators: [Validators.maxLength(255)],
        }),
        frequency: new FormControl(recurringOperationRawValue.frequency, {
          validators: [Validators.required],
        }),
        startDate: new FormControl(recurringOperationRawValue.startDate, {
          validators: [Validators.required],
        }),
        endDate: new FormControl(recurringOperationRawValue.endDate),
        active: new FormControl(recurringOperationRawValue.active, {
          validators: [Validators.required],
        }),
        bankAccount: new FormControl(recurringOperationRawValue.bankAccount, {
          validators: [Validators.required],
        }),
        labels: new FormControl(recurringOperationRawValue.labels ?? []),
      },
      { validators: [dateRangeValidator] },
    );
  }

  getRecurringOperation(form: RecurringOperationFormGroup): IRecurringOperation | NewRecurringOperation {
    return form.getRawValue();
  }

  resetForm(form: RecurringOperationFormGroup, recurringOperation: RecurringOperationFormGroupInput): void {
    const recurringOperationRawValue = { ...this.getFormDefaults(), ...recurringOperation };
    form.reset({
      ...recurringOperationRawValue,
      id: { value: recurringOperationRawValue.id, disabled: true },
    });
  }

  /**
   * @return true when the start date is before today: the next scheduler run will post every missed period.
   */
  isStartDateInPast(form: RecurringOperationFormGroup): boolean {
    const startDate = form.controls.startDate.value;
    return !!startDate && dayjs.isDayjs(startDate) && startDate.isBefore(dayjs(), 'day');
  }

  private getFormDefaults(): RecurringOperationFormDefaults {
    return {
      id: null,
      startDate: dayjs().startOf('day'),
      active: true,
      labels: [],
    };
  }
}
