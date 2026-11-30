import { beforeEach, describe, expect, it, vi } from 'vitest';
import { HttpResponse } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute } from '@angular/router';

import dayjs from 'dayjs/esm';
import { provideTranslateService } from '@ngx-translate/core';
import { Subject, from, of } from 'rxjs';

import { IBankAccount } from 'app/entities/bank-account/bank-account.model';
import { BankAccountService } from 'app/entities/bank-account/service/bank-account.service';
import { ILabel } from 'app/entities/label/label.model';
import { LabelService } from 'app/entities/label/service/label.service';
import { IRecurringOperation } from '../recurring-operation.model';
import { RecurringOperationService } from '../service/recurring-operation.service';

import { RecurringOperationFormService } from './recurring-operation-form.service';
import { RecurringOperationUpdate, countPastOccurrences } from './recurring-operation-update';

describe('RecurringOperation Management Update Component', () => {
  let comp: RecurringOperationUpdate;
  let fixture: ComponentFixture<RecurringOperationUpdate>;
  let activatedRoute: ActivatedRoute;
  let recurringOperationFormService: RecurringOperationFormService;
  let recurringOperationService: RecurringOperationService;
  let bankAccountService: BankAccountService;
  let labelService: LabelService;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideTranslateService(),
        provideHttpClientTesting(),
        {
          provide: ActivatedRoute,
          useValue: {
            params: from([{}]),
          },
        },
      ],
    });

    fixture = TestBed.createComponent(RecurringOperationUpdate);
    activatedRoute = TestBed.inject(ActivatedRoute);
    recurringOperationFormService = TestBed.inject(RecurringOperationFormService);
    recurringOperationService = TestBed.inject(RecurringOperationService);
    bankAccountService = TestBed.inject(BankAccountService);
    labelService = TestBed.inject(LabelService);

    comp = fixture.componentInstance;
  });

  describe('ngOnInit', () => {
    it('should call BankAccount query and add missing value', () => {
      const recurringOperation: IRecurringOperation = { id: 5986 };
      const bankAccount: IBankAccount = { id: 22720 };
      recurringOperation.bankAccount = bankAccount;

      const bankAccountCollection: IBankAccount[] = [{ id: 22720 }];
      vi.spyOn(bankAccountService, 'query').mockReturnValue(of(new HttpResponse({ body: bankAccountCollection })));
      const additionalBankAccounts = [bankAccount];
      const expectedCollection: IBankAccount[] = [...additionalBankAccounts, ...bankAccountCollection];
      vi.spyOn(bankAccountService, 'addBankAccountToCollectionIfMissing').mockReturnValue(expectedCollection);

      activatedRoute.data = of({ recurringOperation });
      comp.ngOnInit();

      expect(bankAccountService.query).toHaveBeenCalled();
      expect(bankAccountService.addBankAccountToCollectionIfMissing).toHaveBeenCalledWith(
        bankAccountCollection,
        ...additionalBankAccounts.map(i => expect.objectContaining(i) as typeof i),
      );
      expect(comp.bankAccountsSharedCollection()).toEqual(expectedCollection);
    });

    it('should call Label query and add missing value', () => {
      const recurringOperation: IRecurringOperation = { id: 5986 };
      const labels: ILabel[] = [{ id: 4199 }];
      recurringOperation.labels = labels;

      const labelCollection: ILabel[] = [{ id: 4199 }];
      vi.spyOn(labelService, 'query').mockReturnValue(of(new HttpResponse({ body: labelCollection })));
      const additionalLabels = [...labels];
      const expectedCollection: ILabel[] = [...additionalLabels, ...labelCollection];
      vi.spyOn(labelService, 'addLabelToCollectionIfMissing').mockReturnValue(expectedCollection);

      activatedRoute.data = of({ recurringOperation });
      comp.ngOnInit();

      expect(labelService.query).toHaveBeenCalled();
      expect(labelService.addLabelToCollectionIfMissing).toHaveBeenCalledWith(
        labelCollection,
        ...additionalLabels.map(i => expect.objectContaining(i) as typeof i),
      );
      expect(comp.labelsSharedCollection()).toEqual(expectedCollection);
    });

    it('should update editForm', () => {
      const recurringOperation: IRecurringOperation = { id: 5986 };
      const bankAccount: IBankAccount = { id: 22720 };
      recurringOperation.bankAccount = bankAccount;
      const label: ILabel = { id: 4199 };
      recurringOperation.labels = [label];

      activatedRoute.data = of({ recurringOperation });
      comp.ngOnInit();

      expect(comp.bankAccountsSharedCollection()).toContainEqual(bankAccount);
      expect(comp.labelsSharedCollection()).toContainEqual(label);
      expect(comp.recurringOperation).toEqual(recurringOperation);
    });
  });

  describe('save', () => {
    it('should call update service on save for existing entity', () => {
      // GIVEN
      const saveSubject = new Subject<IRecurringOperation>();
      const recurringOperation = { id: 13822 };
      vi.spyOn(recurringOperationFormService, 'getRecurringOperation').mockReturnValue(recurringOperation);
      vi.spyOn(recurringOperationService, 'update').mockReturnValue(saveSubject);
      vi.spyOn(comp, 'previousState');
      activatedRoute.data = of({ recurringOperation });
      comp.ngOnInit();

      // WHEN
      comp.save();
      expect(comp.isSaving()).toEqual(true);
      saveSubject.next(recurringOperation);
      saveSubject.complete();

      // THEN
      expect(recurringOperationFormService.getRecurringOperation).toHaveBeenCalled();
      expect(comp.previousState).toHaveBeenCalled();
      expect(recurringOperationService.update).toHaveBeenCalledWith(expect.objectContaining(recurringOperation));
      expect(comp.isSaving()).toEqual(false);
    });

    it('should call create service on save for new entity', () => {
      // GIVEN
      const saveSubject = new Subject<IRecurringOperation>();
      const recurringOperation = { id: 13822 };
      vi.spyOn(recurringOperationFormService, 'getRecurringOperation').mockReturnValue({ id: null });
      vi.spyOn(recurringOperationService, 'create').mockReturnValue(saveSubject);
      vi.spyOn(comp, 'previousState');
      activatedRoute.data = of({ recurringOperation: null });
      comp.ngOnInit();

      // WHEN
      comp.save();
      expect(comp.isSaving()).toEqual(true);
      saveSubject.next(recurringOperation);
      saveSubject.complete();

      // THEN
      expect(recurringOperationFormService.getRecurringOperation).toHaveBeenCalled();
      expect(recurringOperationService.create).toHaveBeenCalled();
      expect(comp.isSaving()).toEqual(false);
      expect(comp.previousState).toHaveBeenCalled();
    });

    it('should set isSaving to false on error', () => {
      // GIVEN
      const saveSubject = new Subject<IRecurringOperation>();
      const recurringOperation = { id: 13822 };
      vi.spyOn(recurringOperationService, 'update').mockReturnValue(saveSubject);
      vi.spyOn(comp, 'previousState');
      activatedRoute.data = of({ recurringOperation });
      comp.ngOnInit();

      // WHEN
      comp.save();
      expect(comp.isSaving()).toEqual(true);
      saveSubject.error('This is an error!');

      // THEN
      expect(recurringOperationService.update).toHaveBeenCalled();
      expect(comp.isSaving()).toEqual(false);
      expect(comp.previousState).not.toHaveBeenCalled();
    });
  });

  describe('Compare relationships', () => {
    describe('compareBankAccount', () => {
      it('should forward to bankAccountService', () => {
        const entity = { id: 22720 };
        const entity2 = { id: 22583 };
        vi.spyOn(bankAccountService, 'compareBankAccount');
        comp.compareBankAccount(entity, entity2);
        expect(bankAccountService.compareBankAccount).toHaveBeenCalledWith(entity, entity2);
      });
    });

    describe('compareLabel', () => {
      it('should forward to labelService', () => {
        const entity = { id: 4199 };
        const entity2 = { id: 7351 };
        vi.spyOn(labelService, 'compareLabel');
        comp.compareLabel(entity, entity2);
        expect(labelService.compareLabel).toHaveBeenCalledWith(entity, entity2);
      });
    });
  });

  describe('past occurrences warning', () => {
    const today = dayjs('2026-11-30');

    it('should count DAILY, WEEKLY and MONTHLY occurrences up to today inclusive', () => {
      expect(countPastOccurrences('2026-11-28', 'DAILY', null, today)).toBe(3);
      expect(countPastOccurrences('2026-11-16', 'WEEKLY', null, today)).toBe(3);
      expect(countPastOccurrences('2026-09-01', 'MONTHLY', null, today)).toBe(3);
    });

    it('should clamp MONTHLY to month end and respect the end date', () => {
      expect(countPastOccurrences('2026-01-31', 'MONTHLY', null, dayjs('2026-03-30'))).toBe(2);
      expect(countPastOccurrences('2026-01-31', 'MONTHLY', null, dayjs('2026-03-31'))).toBe(3);
      expect(countPastOccurrences('2026-11-01', 'DAILY', '2026-11-05', today)).toBe(5);
    });

    it('should be 0 for a future start or missing values', () => {
      expect(countPastOccurrences('2026-12-01', 'DAILY', null, today)).toBe(0);
      expect(countPastOccurrences(null, 'DAILY', null, today)).toBe(0);
      expect(countPastOccurrences(today.format('YYYY-MM-DD'), 'MONTHLY', null, today)).toBe(0);
      expect(countPastOccurrences('2026-11-01', null, null, today)).toBe(0);
    });

    it('should expose the warning count only when creating', () => {
      activatedRoute.data = of({ recurringOperation: null });
      comp.ngOnInit();
      comp.editForm.patchValue({ startDate: dayjs().subtract(2, 'day').format('YYYY-MM-DD'), frequency: 'DAILY' });
      expect(comp.pastOccurrences()).toBe(3);

      activatedRoute.data = of({ recurringOperation: { id: 5, startDate: dayjs().subtract(2, 'day'), frequency: 'DAILY' } });
      comp.ngOnInit();
      expect(comp.pastOccurrences()).toBe(0);
    });
  });
});
