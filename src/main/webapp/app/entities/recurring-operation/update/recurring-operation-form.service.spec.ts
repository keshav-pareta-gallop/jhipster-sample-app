import { beforeEach, describe, expect, it } from 'vitest';
import { TestBed } from '@angular/core/testing';

import dayjs from 'dayjs/esm';

import { sampleWithNewData, sampleWithPartialData, sampleWithRequiredData } from '../recurring-operation.test-samples';

import { RecurringOperationFormService } from './recurring-operation-form.service';

describe('RecurringOperation Form Service', () => {
  let service: RecurringOperationFormService;

  beforeEach(() => {
    service = TestBed.inject(RecurringOperationFormService);
  });

  describe('Service methods', () => {
    describe('createRecurringOperationFormGroup', () => {
      it('should create a new form with FormControl', () => {
        const formGroup = service.createRecurringOperationFormGroup();

        expect(formGroup.controls).toEqual(
          expect.objectContaining({
            id: expect.any(Object),
            amount: expect.any(Object),
            description: expect.any(Object),
            frequency: expect.any(Object),
            startDate: expect.any(Object),
            endDate: expect.any(Object),
            active: expect.any(Object),
            bankAccount: expect.any(Object),
            labels: expect.any(Object),
          }),
        );
      });

      it('passing IRecurringOperation should create a new form with FormGroup', () => {
        const formGroup = service.createRecurringOperationFormGroup(sampleWithRequiredData);

        expect(formGroup.controls).toEqual(
          expect.objectContaining({
            id: expect.any(Object),
            amount: expect.any(Object),
            description: expect.any(Object),
            frequency: expect.any(Object),
            startDate: expect.any(Object),
            endDate: expect.any(Object),
            active: expect.any(Object),
            bankAccount: expect.any(Object),
            labels: expect.any(Object),
          }),
        );
      });
    });

    describe('getRecurringOperation', () => {
      it('should return NewRecurringOperation for default RecurringOperation initial value', () => {
        const formGroup = service.createRecurringOperationFormGroup(sampleWithNewData);

        const recurringOperation = service.getRecurringOperation(formGroup);

        expect(recurringOperation).toMatchObject(sampleWithNewData);
      });

      it('should return NewRecurringOperation for empty RecurringOperation initial value', () => {
        const formGroup = service.createRecurringOperationFormGroup();

        const recurringOperation = service.getRecurringOperation(formGroup);

        expect(recurringOperation).toMatchObject({});
      });

      it('should return IRecurringOperation', () => {
        const formGroup = service.createRecurringOperationFormGroup(sampleWithRequiredData);

        const recurringOperation = service.getRecurringOperation(formGroup);

        expect(recurringOperation).toMatchObject(sampleWithRequiredData);
      });
    });

    describe('validation', () => {
      it('should not expose nextRunDate, which the server manages', () => {
        const formGroup = service.createRecurringOperationFormGroup(sampleWithPartialData);

        expect(Object.keys(formGroup.controls)).not.toContain('nextRunDate');
      });

      it('should reject a zero amount', () => {
        const formGroup = service.createRecurringOperationFormGroup(sampleWithRequiredData);

        formGroup.controls.amount.setValue(0);
        expect(formGroup.controls.amount.errors).toEqual({ nonzero: true });

        formGroup.controls.amount.setValue(-0.01);
        expect(formGroup.controls.amount.errors).toBeNull();
      });

      it('should reject an end date before the start date', () => {
        const formGroup = service.createRecurringOperationFormGroup(sampleWithRequiredData);

        formGroup.controls.endDate.setValue(dayjs('2026-10-31'));
        expect(formGroup.errors).toEqual({ daterange: true });
        expect(formGroup.invalid).toBe(true);

        formGroup.controls.endDate.setValue(dayjs('2026-11-01'));
        expect(formGroup.errors).toBeNull();
      });

      it('should tell when the start date is in the past', () => {
        const formGroup = service.createRecurringOperationFormGroup();
        expect(service.isStartDateInPast(formGroup)).toBe(false);

        formGroup.controls.startDate.setValue(dayjs().subtract(3, 'day'));
        expect(service.isStartDateInPast(formGroup)).toBe(true);
      });

      it('should default to an active schedule starting today', () => {
        const formGroup = service.createRecurringOperationFormGroup();

        expect(formGroup.controls.active.value).toBe(true);
        expect(formGroup.controls.startDate.value?.isSame(dayjs(), 'day')).toBe(true);
      });
    });

    describe('resetForm', () => {
      it('passing IRecurringOperation should not enable id FormControl', () => {
        const formGroup = service.createRecurringOperationFormGroup();
        expect(formGroup.controls.id.disabled).toBe(true);

        service.resetForm(formGroup, sampleWithRequiredData);

        expect(formGroup.controls.id.disabled).toBe(true);
      });

      it('passing NewRecurringOperation should disable id FormControl', () => {
        const formGroup = service.createRecurringOperationFormGroup(sampleWithRequiredData);
        expect(formGroup.controls.id.disabled).toBe(true);

        service.resetForm(formGroup, { id: null });

        expect(formGroup.controls.id.disabled).toBe(true);
      });
    });
  });
});
