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
import { BudgetService } from '../service/budget.service';

import { BudgetFormService } from './budget-form.service';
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

    fixture = TestBed.createComponent(BudgetUpdate);
    activatedRoute = TestBed.inject(ActivatedRoute);
    budgetFormService = TestBed.inject(BudgetFormService);
    budgetService = TestBed.inject(BudgetService);
    labelService = TestBed.inject(LabelService);
    TestBed.inject(FaIconLibrary).addIcons(faBan, faSave);

    comp = fixture.componentInstance;
  });

  describe('ngOnInit', () => {
    it('should call Label query and add missing value', () => {
      const budget: IBudget = { id: 30412 };
      const label: ILabel = { id: 7, label: 'Groceries' };
      budget.label = label;

      const labelCollection: ILabel[] = [{ id: 8, label: 'Rent' }];
      vi.spyOn(labelService, 'query').mockReturnValue(of(new HttpResponse({ body: labelCollection })));
      const additionalLabels = [label];
      const expectedCollection: ILabel[] = [...additionalLabels, ...labelCollection];
      vi.spyOn(labelService, 'addLabelToCollectionIfMissing').mockReturnValue(expectedCollection);

      activatedRoute.data = of({ budget });
      comp.ngOnInit();

      expect(labelService.query).toHaveBeenCalled();
      expect(labelService.addLabelToCollectionIfMissing).toHaveBeenCalledWith(
        labelCollection,
        ...additionalLabels.map(i => expect.objectContaining(i) as typeof i),
      );
      expect(comp.labelsSharedCollection()).toEqual(expectedCollection);
    });

    it('should update editForm', () => {
      const budget: IBudget = { id: 30412, month: '2026-11', limitAmount: 120, label: { id: 7, label: 'Groceries' } };

      activatedRoute.data = of({ budget });
      comp.ngOnInit();

      expect(comp.labelsSharedCollection()).toContainEqual(budget.label);
      expect(comp.budget).toEqual(budget);
      expect(comp.editForm.controls.month.value).toBe('2026-11');
      expect(comp.editForm.controls.limitAmount.value).toBe(120);
      expect(comp.editForm.valid).toBe(true);
    });
  });

  describe('save', () => {
    it('should call update service on save for existing entity', () => {
      // GIVEN
      const saveSubject = new Subject<IBudget>();
      const budget = { id: 24118 };
      vi.spyOn(budgetFormService, 'getBudget').mockReturnValue(budget);
      vi.spyOn(budgetService, 'update').mockReturnValue(saveSubject);
      vi.spyOn(comp, 'previousState');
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
      const budget = { id: 24118 };
      vi.spyOn(budgetFormService, 'getBudget').mockReturnValue({ id: null });
      vi.spyOn(budgetService, 'create').mockReturnValue(saveSubject);
      vi.spyOn(comp, 'previousState');
      activatedRoute.data = of({ budget: null });
      comp.ngOnInit();

      // WHEN
      comp.save();
      expect(comp.isSaving()).toEqual(true);
      saveSubject.next(budget);
      saveSubject.complete();

      // THEN
      expect(budgetFormService.getBudget).toHaveBeenCalled();
      expect(budgetService.create).toHaveBeenCalled();
      expect(comp.isSaving()).toEqual(false);
      expect(comp.previousState).toHaveBeenCalled();
    });

    it('should set isSaving to false on error, for example a duplicate budget', () => {
      // GIVEN
      const saveSubject = new Subject<IBudget>();
      const budget = { id: 24118 };
      vi.spyOn(budgetService, 'update').mockReturnValue(saveSubject);
      vi.spyOn(comp, 'previousState');
      activatedRoute.data = of({ budget });
      comp.ngOnInit();

      // WHEN
      comp.save();
      expect(comp.isSaving()).toEqual(true);
      saveSubject.error({ status: 400, error: { message: 'error.budgetexists' } });

      // THEN
      expect(budgetService.update).toHaveBeenCalled();
      expect(comp.isSaving()).toEqual(false);
      expect(comp.previousState).not.toHaveBeenCalled();
    });
  });

  describe('validation', () => {
    const groceries: ILabel = { id: 7, label: 'Groceries' };

    beforeEach(() => {
      vi.spyOn(labelService, 'query').mockReturnValue(of(new HttpResponse({ body: [groceries] })));
      activatedRoute.data = of({ budget: null });
      fixture.detectChanges();
    });

    const saveButton = (): HTMLButtonElement =>
      (fixture.nativeElement as HTMLElement).querySelector<HTMLButtonElement>('[data-cy="entityCreateSaveButton"]')!;

    const fill = (values: { label?: ILabel | null; month?: string | null; limitAmount?: number | null }): void => {
      comp.editForm.patchValue({ label: groceries, month: '2026-11', limitAmount: 100, ...values });
      comp.editForm.markAllAsTouched();
      fixture.detectChanges();
    };

    const messageKeys = (): string[] =>
      Array.from<HTMLElement>(fixture.nativeElement.querySelectorAll('small.form-text.text-danger')).map(
        el => el.getAttribute('jhiTranslate') ?? '',
      );

    it('should load the label options into the select', () => {
      expect(comp.labelsSharedCollection()).toEqual([groceries]);
      const options = Array.from<HTMLOptionElement>(fixture.nativeElement.querySelectorAll('[data-cy="label"] option'));
      expect(options.map(o => o.textContent.trim())).toEqual(['', 'Groceries']);
    });

    it('should enable Save for a valid form', () => {
      fill({});

      expect(comp.editForm.valid).toBe(true);
      expect(saveButton().disabled).toBe(false);
      expect(messageKeys()).toEqual([]);
    });

    it('should start invalid with Save disabled and no messages until touched', () => {
      expect(comp.editForm.invalid).toBe(true);
      expect(saveButton().disabled).toBe(true);
      expect(messageKeys()).toEqual([]);
    });

    it.each([
      ['a missing label', { label: null }, 'entity.validation.required'],
      ['a missing month', { month: null }, 'entity.validation.required'],
      ['a missing limit', { limitAmount: null }, 'entity.validation.required'],
      ['a malformed month', { month: '2026-13' }, 'jhipsterSampleApplicationApp.budget.validation.month'],
      ['a limit of 0', { limitAmount: 0 }, 'jhipsterSampleApplicationApp.budget.validation.limitPositive'],
      ['a negative limit', { limitAmount: -5 }, 'jhipsterSampleApplicationApp.budget.validation.limitPositive'],
    ])('should disable Save and show the message for %s', (_, values, expectedKey) => {
      fill(values);

      expect(comp.editForm.invalid).toBe(true);
      expect(saveButton().disabled).toBe(true);
      expect(messageKeys()).toEqual([expectedKey]);
    });

    it('should not render a user field', () => {
      expect(fixture.nativeElement.querySelector('[data-cy="user"]')).toBeNull();
    });
  });

  describe('Compare relationships', () => {
    describe('compareLabel', () => {
      it('should forward to labelService', () => {
        const entity = { id: 7 };
        const entity2 = { id: 8 };
        vi.spyOn(labelService, 'compareLabel');
        comp.compareLabel(entity, entity2);
        expect(labelService.compareLabel).toHaveBeenCalledWith(entity, entity2);
      });
    });
  });
});
