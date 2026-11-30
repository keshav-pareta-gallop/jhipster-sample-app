import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter, withComponentInputBinding } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';

import { FaIconLibrary } from '@fortawesome/angular-fontawesome';
import { faArrowLeft, faPencilAlt } from '@fortawesome/free-solid-svg-icons';
import { provideTranslateService } from '@ngx-translate/core';
import { of, throwError } from 'rxjs';

import { IBudgetUsage } from '../budget.model';
import { sampleUsage, sampleWithFullData } from '../budget.test-samples';
import { BudgetService } from '../service/budget.service';

import { BudgetDetail } from './budget-detail';

describe('Budget Management Detail Component', () => {
  let comp: BudgetDetail;
  let fixture: ComponentFixture<BudgetDetail>;
  let service: BudgetService;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideTranslateService(),
        provideRouter(
          [
            {
              path: '**',
              loadComponent: () => import('./budget-detail').then(m => m.BudgetDetail),
              resolve: { budget: () => of({ ...sampleWithFullData }) },
            },
          ],
          withComponentInputBinding(),
        ),
      ],
    });
    const library = TestBed.inject(FaIconLibrary);
    library.addIcons(faArrowLeft);
    library.addIcons(faPencilAlt);
    service = TestBed.inject(BudgetService);
  });

  beforeEach(() => {
    fixture = TestBed.createComponent(BudgetDetail);
    comp = fixture.componentInstance;
  });

  const render = async (usage: IBudgetUsage): Promise<{ instance: BudgetDetail; element: HTMLElement }> => {
    vi.spyOn(service, 'usage').mockReturnValue(of(usage));
    const harness = await RouterTestingHarness.create();
    const instance = await harness.navigateByUrl('/', BudgetDetail);
    harness.detectChanges();
    return { instance, element: harness.routeNativeElement! };
  };

  const text = (element: HTMLElement, dataCy: string): string =>
    element.querySelector(`[data-cy="${dataCy}"]`)!.textContent.replaceAll(/\s+/g, ' ').trim();

  describe('OnInit', () => {
    it('should load budget and its usage on init', async () => {
      const { instance } = await render(sampleUsage);

      // THEN
      expect(instance.budget()).toEqual(expect.objectContaining({ id: sampleWithFullData.id }));
      expect(service.usage).toHaveBeenCalledWith(sampleWithFullData.id);
      expect(instance.usage()).toEqual(sampleUsage);
    });
  });

  describe('usage summary', () => {
    it('should show an over-limit usage in red with a capped bar', async () => {
      const { element } = await render(sampleUsage);

      expect(element.querySelector('[data-cy="budgetUsageSummary"]')).not.toBeNull();
      expect(text(element, 'budgetLimit')).toBe('80.00');
      expect(text(element, 'budgetSpent')).toBe('89.60');
      expect(text(element, 'budgetRemaining')).toBe('-9.60');
      expect(element.querySelector('[data-cy="budgetRemaining"]')!.classList).toContain('text-danger');

      const bar = element.querySelector<HTMLElement>('[data-cy="budgetProgress"]')!;
      expect(bar.classList).toContain('bg-danger');
      expect(bar.style.width).toBe('100%');
      expect(text(element, 'budgetPercent')).toBe('112%');
      expect(element.querySelector('[data-cy="budgetPercent"]')!.classList).toContain('text-danger');
    });

    it('should show a usage under the limit without red', async () => {
      const { element } = await render({ ...sampleUsage, spent: 40, remaining: 40, percentUsed: 50 });

      expect(text(element, 'budgetSpent')).toBe('40.00');
      expect(text(element, 'budgetRemaining')).toBe('40.00');
      expect(element.querySelector('[data-cy="budgetRemaining"]')!.classList).not.toContain('text-danger');

      const bar = element.querySelector<HTMLElement>('[data-cy="budgetProgress"]')!;
      expect(bar.classList).toContain('bg-success');
      expect(bar.style.width).toBe('50%');
      expect(text(element, 'budgetPercent')).toBe('50%');
      expect(element.querySelector('[data-cy="budgetPercent"]')!.classList).not.toContain('text-danger');
    });

    it('should hide the usage summary when usage fails to load', async () => {
      vi.spyOn(service, 'usage').mockReturnValue(throwError(() => new Error('boom')));
      const harness = await RouterTestingHarness.create();
      const instance = await harness.navigateByUrl('/', BudgetDetail);
      harness.detectChanges();

      expect(instance.usage()).toBeNull();
      expect(harness.routeNativeElement!.querySelector('[data-cy="budgetUsageSummary"]')).toBeNull();
    });
  });

  describe('PreviousState', () => {
    it('should navigate to previous state', () => {
      vi.spyOn(globalThis.history, 'back');
      comp.previousState();
      expect(globalThis.history.back).toHaveBeenCalled();
    });
  });
});
