import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter, withComponentInputBinding } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';

import { FaIconLibrary } from '@fortawesome/angular-fontawesome';
import { faArrowLeft, faPencilAlt } from '@fortawesome/free-solid-svg-icons';
import { provideTranslateService } from '@ngx-translate/core';
import { of } from 'rxjs';

import { IBudgetUsage } from '../budget.model';

import { BudgetDetail } from './budget-detail';

const overspent: IBudgetUsage = {
  budgetId: 24118,
  label: 'Leisure',
  month: '2026-11',
  limit: 150,
  spent: 172.9,
  remaining: -22.9,
  percentUsed: 115.27,
};

describe('Budget Management Detail Component', () => {
  let comp: BudgetDetail;
  let fixture: ComponentFixture<BudgetDetail>;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideTranslateService(),
        provideHttpClientTesting(),
        provideRouter(
          [
            {
              path: '**',
              loadComponent: () => import('./budget-detail').then(m => m.BudgetDetail),
              resolve: { budget: () => of({ id: 24118, month: '2026-11', limitAmount: 150, label: { id: 2, label: 'Leisure' } }) },
            },
          ],
          withComponentInputBinding(),
        ),
      ],
    });
    const library = TestBed.inject(FaIconLibrary);
    library.addIcons(faArrowLeft);
    library.addIcons(faPencilAlt);
    httpMock = TestBed.inject(HttpTestingController);
  });

  beforeEach(() => {
    fixture = TestBed.createComponent(BudgetDetail);
    comp = fixture.componentInstance;
  });

  afterEach(() => {
    httpMock.verify();
  });

  describe('OnInit', () => {
    it('should load budget and its usage on init', async () => {
      const harness = await RouterTestingHarness.create();
      const instance = await harness.navigateByUrl('/', BudgetDetail);
      httpMock.expectOne({ method: 'GET', url: 'api/budgets/24118/usage' }).flush(overspent);
      harness.detectChanges();

      // THEN
      expect(instance.budget()).toEqual(expect.objectContaining({ id: 24118 }));
      expect(instance.usage()).toEqual(overspent);

      const element = harness.routeNativeElement!;
      expect(element.querySelector('[data-cy="budgetUsagePanel"]')).not.toBeNull();
      expect(element.querySelector('[data-cy="budgetUsageSpent"]')!.textContent).toContain('172.90');
      const remaining = element.querySelector('[data-cy="budgetUsageRemaining"]')!;
      expect(remaining.textContent).toContain('-22.90');
      expect(remaining.classList).toContain('text-danger');
      expect(element.querySelector('[data-cy="budgetUsagePercent"]')!.textContent).toContain('115.27%');
      expect(element.querySelector('[data-cy="budgetUsageBar"]')!.classList).toContain('bg-danger');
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
