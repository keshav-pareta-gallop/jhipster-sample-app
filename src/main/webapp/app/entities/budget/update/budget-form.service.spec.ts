import { beforeEach, describe, expect, it } from 'vitest';
import { TestBed } from '@angular/core/testing';
import { FormControl } from '@angular/forms';

import { sampleWithNewData, sampleWithRequiredData } from '../budget.test-samples';

import { BudgetFormService, positiveValidator } from './budget-form.service';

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
      });

      it('should not have a user control: the server assigns the owner', () => {
        const formGroup = service.createBudgetFormGroup(sampleWithRequiredData);

        expect(Object.keys(formGroup.controls)).not.toContain('user');
      });

      it('passing IBudget should create a valid form', () => {
        const formGroup = service.createBudgetFormGroup(sampleWithRequiredData);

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

        expect(budget).toMatchObject({ id: null, label: null, month: null, limitAmount: null });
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

    describe('validators', () => {
      it('should require label, month and limit', () => {
        const formGroup = service.createBudgetFormGroup();

        expect(formGroup.controls.label.errors?.required).toBe(true);
        expect(formGroup.controls.month.errors?.required).toBe(true);
        expect(formGroup.controls.limitAmount.errors?.required).toBe(true);
        expect(formGroup.invalid).toBe(true);
      });

      it.each(['2026-13', '2026-00', '2026-1', '11-2026', '2026/11', 'abcd-ef'])('should reject month %s', month => {
        const formGroup = service.createBudgetFormGroup(sampleWithRequiredData);

        formGroup.controls.month.setValue(month);

        expect(formGroup.controls.month.errors?.pattern).toBeTruthy();
        expect(formGroup.invalid).toBe(true);
      });

      it.each(['2026-01', '2026-11', '2026-12', '1999-09'])('should accept month %s', month => {
        const formGroup = service.createBudgetFormGroup(sampleWithRequiredData);

        formGroup.controls.month.setValue(month);

        expect(formGroup.controls.month.valid).toBe(true);
      });

      it.each([0, -0.01, -10])('should reject limit %s', limit => {
        const formGroup = service.createBudgetFormGroup(sampleWithRequiredData);

        formGroup.controls.limitAmount.setValue(limit);

        expect(formGroup.controls.limitAmount.errors?.positive).toBe(true);
        expect(formGroup.invalid).toBe(true);
      });

      it.each([0.01, 1, 400])('should accept limit %s', limit => {
        const formGroup = service.createBudgetFormGroup(sampleWithRequiredData);

        formGroup.controls.limitAmount.setValue(limit);

        expect(formGroup.controls.limitAmount.valid).toBe(true);
      });
    });

    describe('positiveValidator', () => {
      it('should leave empty values to the required validator', () => {
        expect(positiveValidator(new FormControl(null))).toBeNull();
        expect(positiveValidator(new FormControl(''))).toBeNull();
      });

      it('should accept numeric strings above 0 and reject the rest', () => {
        expect(positiveValidator(new FormControl('12.50'))).toBeNull();
        expect(positiveValidator(new FormControl('0'))).toEqual({ positive: true });
        expect(positiveValidator(new FormControl('abc'))).toEqual({ positive: true });
      });
    });
  });
});
