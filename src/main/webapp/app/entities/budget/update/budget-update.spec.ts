import { beforeEach, describe, expect, it, vi } from 'vitest';
import { HttpResponse } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute } from '@angular/router';

import { FaIconLibrary } from '@fortawesome/angular-fontawesome';
import { faBan, faSave } from '@fortawesome/free-solid-svg-icons';
import { provideTranslateService } from '@ngx-translate/core';
import { Subject, from, of } from 'rxjs';

import { ILabel } from 'app/entities/label/label.model';
import { LabelService } from 'app/entities/label/service/label.service';
import { IBudget } from '../budget.model';
import { sampleWithFullData } from '../budget.test-samples';
import { BudgetService } from '../service/budget.service';

import { BudgetFormService, currentMonth } from './budget-form.service';
import { BudgetUpdate } from './budget-update';

describe('Budget Management Update Component', () => {
  let comp: BudgetUpdate;
  let fixture: ComponentFixture<BudgetUpdate>;
  let activatedRoute: ActivatedRoute;
  let budgetFormService: BudgetFormService;
  let budgetService: BudgetService;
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

    TestBed.inject(FaIconLibrary).addIcons(faBan, faSave);
    fixture = TestBed.createComponent(BudgetUpdate);
    activatedRoute = TestBed.inject(ActivatedRoute);
    budgetFormService = TestBed.inject(BudgetFormService);
    budgetService = TestBed.inject(BudgetService);
    labelService = TestBed.inject(LabelService);

    comp = fixture.componentInstance;
  });

  describe('ngOnInit', () => {
    it('should load labels from LabelService mapped to {id, label}', () => {
      const labelCollection: ILabel[] = [
        { id: 1, label: 'Groceries', operations: [{ id: 7 }] },
        { id: 3, label: 'Leisure', operations: null },
      ];
      vi.spyOn(labelService, 'query').mockReturnValue(of(new HttpResponse({ body: labelCollection })));

      activatedRoute.data = of({ budget: null });
      comp.ngOnInit();

      expect(labelService.query).toHaveBeenCalled();
      expect(comp.labelsSharedCollection()).toEqual([
        { id: 1, label: 'Groceries' },
        { id: 3, label: 'Leisure' },
      ]);
    });

    it('should add the label of the edited budget when it is missing from the query result', () => {
      const budget: IBudget = { ...sampleWithFullData };
      const labelCollection: ILabel[] = [{ id: 1, label: 'Groceries' }];
      vi.spyOn(labelService, 'query').mockReturnValue(of(new HttpResponse({ body: labelCollection })));
      vi.spyOn(labelService, 'addLabelToCollectionIfMissing');

      activatedRoute.data = of({ budget });
      comp.ngOnInit();

      expect(labelService.addLabelToCollectionIfMissing).toHaveBeenCalledWith([{ id: 1, label: 'Groceries' }], budget.label);
      expect(comp.labelsSharedCollection()).toEqual([budget.label, { id: 1, label: 'Groceries' }]);
    });

    it('should update editForm', () => {
      const budget: IBudget = { ...sampleWithFullData };
      vi.spyOn(labelService, 'query').mockReturnValue(of(new HttpResponse({ body: [] })));

      activatedRoute.data = of({ budget });
      comp.ngOnInit();

      expect(comp.budget).toEqual(budget);
      expect(comp.labelsSharedCollection()).toContainEqual(budget.label);
      expect(comp.editForm.getRawValue()).toEqual({
        id: budget.id,
        label: budget.label,
        month: budget.month,
        limitAmount: budget.limitAmount,
      });
    });

    it('should default the month to the current UTC month on create', () => {
      vi.spyOn(labelService, 'query').mockReturnValue(of(new HttpResponse({ body: [] })));

      activatedRoute.data = of({ budget: null });
      comp.ngOnInit();

      expect(comp.editForm.controls.month.value).toBe(currentMonth());
      expect(comp.editForm.controls.id.value).toBeNull();
    });
  });

  describe('template', () => {
    const saveButton = (): HTMLButtonElement =>
      (fixture.nativeElement as HTMLElement).querySelector<HTMLButtonElement>('[data-cy="entityCreateSaveButton"]')!;

    beforeEach(() => {
      vi.spyOn(labelService, 'query').mockReturnValue(of(new HttpResponse({ body: [{ id: 2, label: 'Transport' }] })));
      activatedRoute.data = of({ budget: null });
    });

    it('should disable Save while the form is invalid and enable it once valid', async () => {
      fixture.detectChanges();
      await fixture.whenStable();

      // New budget: month defaults, but label and limit are empty.
      expect(comp.editForm.invalid).toBe(true);
      expect(saveButton().disabled).toBe(true);

      comp.editForm.patchValue({ label: { id: 2, label: 'Transport' }, limitAmount: 0 });
      fixture.detectChanges();
      expect(saveButton().disabled).toBe(true);

      comp.editForm.patchValue({ limitAmount: 100 });
      fixture.detectChanges();
      expect(comp.editForm.valid).toBe(true);
      expect(saveButton().disabled).toBe(false);
    });

    it('should show the limit and month validation messages', async () => {
      fixture.detectChanges();
      await fixture.whenStable();

      comp.editForm.controls.limitAmount.setValue(0);
      comp.editForm.controls.limitAmount.markAsDirty();
      comp.editForm.controls.month.setValue('2026-13');
      comp.editForm.controls.month.markAsDirty();
      fixture.detectChanges();

      const element: HTMLElement = fixture.nativeElement;
      expect(element.querySelector('[jhiTranslate="jhipsterSampleApplicationApp.budget.validation.limitPositive"]')).not.toBeNull();
      expect(element.querySelector('[jhiTranslate="jhipsterSampleApplicationApp.budget.validation.monthFormat"]')).not.toBeNull();
    });

    it('should have no owner field', async () => {
      fixture.detectChanges();
      await fixture.whenStable();

      const element: HTMLElement = fixture.nativeElement;
      expect(element.querySelector('[data-cy="label"]')).not.toBeNull();
      expect(element.querySelector('[data-cy="month"]')).not.toBeNull();
      expect(element.querySelector('[data-cy="limitAmount"]')).not.toBeNull();
      expect(element.querySelector('[data-cy="user"]')).toBeNull();
    });
  });

  describe('save', () => {
    beforeEach(() => {
      vi.spyOn(labelService, 'query').mockReturnValue(of(new HttpResponse({ body: [] })));
    });

    it('should call update service on save for existing entity', () => {
      // GIVEN
      const saveSubject = new Subject<IBudget>();
      const budget = { ...sampleWithFullData };
      vi.spyOn(budgetFormService, 'getBudget').mockReturnValue(budget);
      vi.spyOn(budgetService, 'update').mockReturnValue(saveSubject);
      vi.spyOn(comp, 'previousState').mockImplementation(() => undefined);
      activatedRoute.data = of({ budget });
      comp.ngOnInit();

      // WHEN
      comp.save();
      expect(comp.isSaving()).toEqual(true);
      saveSubject.next(budget);
      saveSubject.complete();

      // THEN
      expect(budgetFormService.getBudget).toHaveBeenCalled();
      expect(comp.previousState).toHaveBeenCalled();
      expect(budgetService.update).toHaveBeenCalledWith(expect.objectContaining(budget));
      expect(comp.isSaving()).toEqual(false);
    });

    it('should call create service on save for new entity', () => {
      // GIVEN
      const saveSubject = new Subject<IBudget>();
      const newBudget = { id: null, label: { id: 2, label: 'Transport' }, month: '2026-11', limitAmount: 100 };
      vi.spyOn(budgetFormService, 'getBudget').mockReturnValue(newBudget);
      vi.spyOn(budgetService, 'create').mockReturnValue(saveSubject);
      vi.spyOn(comp, 'previousState').mockImplementation(() => undefined);
      activatedRoute.data = of({ budget: null });
      comp.ngOnInit();

      // WHEN
      comp.save();
      expect(comp.isSaving()).toEqual(true);
      saveSubject.next({ ...newBudget, id: 123 });
      saveSubject.complete();

      // THEN
      expect(budgetFormService.getBudget).toHaveBeenCalled();
      expect(budgetService.create).toHaveBeenCalledWith(newBudget);
      expect(comp.isSaving()).toEqual(false);
      expect(comp.previousState).toHaveBeenCalled();
    });

    it('should set isSaving to false on error', () => {
      // GIVEN
      const saveSubject = new Subject<IBudget>();
      const budget = { ...sampleWithFullData };
      vi.spyOn(budgetService, 'update').mockReturnValue(saveSubject);
      vi.spyOn(comp, 'previousState').mockImplementation(() => undefined);
      activatedRoute.data = of({ budget });
      comp.ngOnInit();

      // WHEN
      comp.save();
      expect(comp.isSaving()).toEqual(true);
      saveSubject.error('This is an error!');

      // THEN
      expect(budgetService.update).toHaveBeenCalled();
      expect(comp.isSaving()).toEqual(false);
      expect(comp.previousState).not.toHaveBeenCalled();
    });
  });

  describe('Compare relationships', () => {
    describe('compareLabel', () => {
      it('should forward to labelService', () => {
        const entity = { id: 1 };
        const entity2 = { id: 2 };
        vi.spyOn(labelService, 'compareLabel');
        comp.compareLabel(entity, entity2);
        expect(labelService.compareLabel).toHaveBeenCalledWith(entity, entity2);
      });
    });
  });
});
