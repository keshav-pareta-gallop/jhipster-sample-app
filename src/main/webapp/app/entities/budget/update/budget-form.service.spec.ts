import { beforeEach, describe, expect, it } from 'vitest';
import { TestBed } from '@angular/core/testing';

import { sampleWithFullData, sampleWithNewData, sampleWithRequiredData } from '../budget.test-samples';

import { BudgetFormGroup, BudgetFormService, currentMonth } from './budget-form.service';

describe('Budget Form Service', () => {
  let service: BudgetFormService;

  beforeEach(() => {
    service = TestBed.inject(BudgetFormService);
  });

  describe('Service methods', () => {
    describe('createBudgetFormGroup', () => {
      it('should create a new form with FormControl', () => {
        const formGroup = service.createBudgetFormGroup();

        expect(formGroup.controls).toEqual(
          expect.objectContaining({
            id: expect.any(Object),
            label: expect.any(Object),
            month: expect.any(Object),
            limitAmount: expect.any(Object),
          }),
        );
        // No owner field: the server sets it.
        expect(Object.keys(formGroup.controls)).not.toContain('user');
      });

      it('passing IBudget should create a new form with FormGroup', () => {
        const formGroup = service.createBudgetFormGroup(sampleWithRequiredData);

        expect(formGroup.controls).toEqual(
          expect.objectContaining({
            id: expect.any(Object),
            label: expect.any(Object),
            month: expect.any(Object),
            limitAmount: expect.any(Object),
          }),
        );
      });

      it('should default the month to the current UTC month on create', () => {
        const formGroup = service.createBudgetFormGroup();

        expect(formGroup.controls.month.value).toBe(currentMonth());
        expect(formGroup.controls.month.value).toMatch(/^\d{4}-(0[1-9]|1[0-2])$/);
      });
    });

    describe('currentMonth', () => {
      it('should use the UTC month', () => {
        expect(currentMonth(new Date('2026-11-30T23:30:00Z'))).toBe('2026-11');
        expect(currentMonth(new Date('2026-12-01T00:00:00Z'))).toBe('2026-12');
      });
    });

    describe('validation', () => {
      let formGroup: BudgetFormGroup;

      beforeEach(() => {
        formGroup = service.createBudgetFormGroup(sampleWithFullData);
      });

      it('should be valid with a full budget', () => {
        expect(formGroup.valid).toBe(true);
      });

      it('should require label, month and limitAmount', () => {
        formGroup.controls.label.setValue(null);
        formGroup.controls.month.setValue(null);
        formGroup.controls.limitAmount.setValue(null);

        expect(formGroup.controls.label.hasError('required')).toBe(true);
        expect(formGroup.controls.month.hasError('required')).toBe(true);
        expect(formGroup.controls.limitAmount.hasError('required')).toBe(true);
        expect(formGroup.invalid).toBe(true);
      });

      it.each(['2026-13', '2026-00', '2026/11', '26-11', '2026-1'])('should reject month %s', month => {
        formGroup.controls.month.setValue(month);

        expect(formGroup.controls.month.hasError('pattern')).toBe(true);
        expect(formGroup.invalid).toBe(true);
      });

      it.each(['2026-11', '2026-01', '2027-12'])('should accept month %s', month => {
        formGroup.controls.month.setValue(month);

        expect(formGroup.controls.month.valid).toBe(true);
      });

      it.each([0, -1])('should reject limitAmount %s with a min error', limit => {
        formGroup.controls.limitAmount.setValue(limit);

        expect(formGroup.controls.limitAmount.hasError('min')).toBe(true);
        expect(formGroup.invalid).toBe(true);
      });

      it.each([0.01, 100])('should accept limitAmount %s', limit => {
        formGroup.controls.limitAmount.setValue(limit);

        expect(formGroup.controls.limitAmount.valid).toBe(true);
        expect(formGroup.valid).toBe(true);
      });
    });

    describe('getBudget', () => {
      it('should return NewBudget for default Budget initial value', () => {
        const formGroup = service.createBudgetFormGroup(sampleWithNewData);

        const budget = service.getBudget(formGroup);

        expect(budget).toMatchObject(sampleWithNewData);
      });

      it('should return NewBudget for empty Budget initial value', () => {
        const formGroup = service.createBudgetFormGroup();

        const budget = service.getBudget(formGroup);

        expect(budget).toMatchObject({ id: null, month: currentMonth() });
      });

      it('should return IBudget', () => {
        const formGroup = service.createBudgetFormGroup(sampleWithRequiredData);

        const budget = service.getBudget(formGroup);

        expect(budget).toMatchObject(sampleWithRequiredData);
      });
    });

    describe('resetForm', () => {
      it('passing IBudget should not enable id FormControl', () => {
        const formGroup = service.createBudgetFormGroup();
        expect(formGroup.controls.id.disabled).toBe(true);

        service.resetForm(formGroup, sampleWithRequiredData);

        expect(formGroup.controls.id.disabled).toBe(true);
        expect(formGroup.controls.month.value).toBe(sampleWithRequiredData.month);
      });

      it('passing NewBudget should disable id FormControl', () => {
        const formGroup = service.createBudgetFormGroup(sampleWithRequiredData);
        expect(formGroup.controls.id.disabled).toBe(true);

        service.resetForm(formGroup, { id: null });

        expect(formGroup.controls.id.disabled).toBe(true);
      });
    });
  });
});
