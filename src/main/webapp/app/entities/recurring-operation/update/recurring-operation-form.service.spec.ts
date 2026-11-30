import { beforeEach, describe, expect, it } from 'vitest';
import { TestBed } from '@angular/core/testing';

import { sampleWithNewData, sampleWithRequiredData } from '../recurring-operation.test-samples';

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
            nextRunDate: expect.any(Object),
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
            nextRunDate: expect.any(Object),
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

    describe('validators', () => {
      it('should reject a zero amount and more than 2 decimals', () => {
        const formGroup = service.createRecurringOperationFormGroup();
        formGroup.controls.amount.setValue(0);
        expect(formGroup.controls.amount.errors).toEqual({ nonZero: true });
        formGroup.controls.amount.setValue(12.345);
        expect(formGroup.controls.amount.errors).toEqual({ decimals: true });
        formGroup.controls.amount.setValue(-12.34);
        expect(formGroup.controls.amount.errors).toBeNull();
        formGroup.controls.amount.setValue(null);
        expect(formGroup.controls.amount.errors).toEqual({ required: true });
      });

      it('should reject an end date before the start date', () => {
        const formGroup = service.createRecurringOperationFormGroup();
        formGroup.controls.startDate.setValue('2026-05-10');
        formGroup.controls.endDate.setValue('2026-05-09');
        expect(formGroup.errors).toEqual({ dateRange: true });
        formGroup.controls.endDate.setValue('2026-05-10');
        expect(formGroup.errors).toBeNull();
        formGroup.controls.endDate.setValue(null);
        expect(formGroup.errors).toBeNull();
      });

      it('should require bank account, description, frequency and start date', () => {
        const formGroup = service.createRecurringOperationFormGroup();
        expect(formGroup.controls.bankAccount.errors).toEqual({ required: true });
        expect(formGroup.controls.description.errors).toEqual({ required: true });
        formGroup.controls.frequency.setValue(null);
        expect(formGroup.controls.frequency.errors).toEqual({ required: true });
        formGroup.controls.startDate.setValue(null);
        expect(formGroup.controls.startDate.errors).toEqual({ required: true });
      });

      it('should default to an active MONTHLY schedule starting today with read-only next run date', () => {
        const formGroup = service.createRecurringOperationFormGroup();
        expect(formGroup.controls.active.value).toBe(true);
        expect(formGroup.controls.frequency.value).toBe('MONTHLY');
        expect(formGroup.controls.startDate.value).toMatch(/^\d{4}-\d{2}-\d{2}$/);
        expect(formGroup.controls.nextRunDate.disabled).toBe(true);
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
