import { beforeEach, describe, expect, it, vi } from 'vitest';
import { HttpResponse } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute } from '@angular/router';

import { FaIconLibrary } from '@fortawesome/angular-fontawesome';
import { faBan, faCalendarAlt, faSave } from '@fortawesome/free-solid-svg-icons';
import { provideTranslateService } from '@ngx-translate/core';
import dayjs from 'dayjs/esm';
import { Subject, from, of } from 'rxjs';

import { IBankAccount } from 'app/entities/bank-account/bank-account.model';
import { BankAccountService } from 'app/entities/bank-account/service/bank-account.service';
import { ILabel } from 'app/entities/label/label.model';
import { LabelService } from 'app/entities/label/service/label.service';
import { IRecurringOperation } from '../recurring-operation.model';
import { RecurringOperationService } from '../service/recurring-operation.service';

import { RecurringOperationFormService } from './recurring-operation-form.service';
import { RecurringOperationUpdate } from './recurring-operation-update';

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

  describe('form hints', () => {
    beforeEach(() => {
      TestBed.inject(FaIconLibrary).addIcons(faBan, faCalendarAlt, faSave);
      activatedRoute.data = of({ recurringOperation: null });
      vi.spyOn(bankAccountService, 'query').mockReturnValue(of(new HttpResponse({ body: [] })));
      vi.spyOn(labelService, 'query').mockReturnValue(of(new HttpResponse({ body: [] })));
    });

    it('should warn when the start date is in the past', () => {
      fixture.detectChanges();
      expect(fixture.nativeElement.querySelector('[data-cy="pastStartWarning"]')).toBeNull();

      comp.editForm.controls.startDate.setValue(dayjs().subtract(5, 'day'));
      fixture.detectChanges();

      expect(comp.isStartDateInPast()).toBe(true);
      expect(comp.startDateInPast()).toBe(true);
      expect(fixture.nativeElement.querySelector('[data-cy="pastStartWarning"]')).not.toBeNull();
    });

    it('should show the date range error and block saving', () => {
      comp.editForm.controls.startDate.setValue(dayjs('2026-12-01'));
      comp.editForm.controls.endDate.setValue(dayjs('2026-11-01'));
      fixture.detectChanges();

      expect(fixture.nativeElement.querySelector('[data-cy="dateRangeError"]')).not.toBeNull();
      expect(comp.editForm.invalid).toBe(true);
    });

    it('should offer every frequency', () => {
      expect(comp.frequencyValues).toEqual(['DAILY', 'WEEKLY', 'MONTHLY']);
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
});
