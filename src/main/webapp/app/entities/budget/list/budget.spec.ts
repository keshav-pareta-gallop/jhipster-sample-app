import { MockInstance, afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { HttpTestingController, TestRequest, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap } from '@angular/router';

import { FaIconLibrary } from '@fortawesome/angular-fontawesome';
import { faEye, faPencilAlt, faPlus, faSort, faSortDown, faSortUp, faSync, faTimes } from '@fortawesome/free-solid-svg-icons';
import { NgbModal } from '@ng-bootstrap/ng-bootstrap/modal';
import { provideTranslateService } from '@ngx-translate/core';
import { Subject, of } from 'rxjs';

import { AccountService } from 'app/core/auth';
import { Authority } from 'app/shared/jhipster/constants';
import { IBudget, IBudgetUsage } from '../budget.model';
import { sampleWithRequiredData } from '../budget.test-samples';
import { BudgetService } from '../service/budget.service';

import { Budget } from './budget';

vi.useFakeTimers();

const budgetAt = (id: number): IBudget => ({ id, month: '2026-11', limitAmount: 100, label: { id, label: `label${id}` } });

const usageAt = (budgetId: number, percentUsed: number): IBudgetUsage => ({
  budgetId,
  label: `label${budgetId}`,
  month: '2026-11',
  limit: 100,
  spent: percentUsed,
  remaining: 100 - percentUsed,
  percentUsed,
});

const isBudgetList = (req: { method: string; url: string }): boolean => req.method === 'GET' && req.url.endsWith('api/budgets');

describe('Budget Management Component', () => {
  let httpMock: HttpTestingController;
  let comp: Budget;
  let fixture: ComponentFixture<Budget>;
  let service: BudgetService;
  let routerNavigateSpy: MockInstance;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideTranslateService(),
        provideHttpClientTesting(),
        {
          provide: ActivatedRoute,
          useValue: {
            data: of({
              defaultSort: 'id,asc',
            }),
            queryParamMap: of(
              convertToParamMap({
                sort: 'id,asc',
              }),
            ),
            snapshot: {
              queryParams: {},
              queryParamMap: convertToParamMap({
                sort: 'id,asc',
              }),
            },
          },
        },
      ],
    });

    fixture = TestBed.createComponent(Budget);
    comp = fixture.componentInstance;
    service = TestBed.inject(BudgetService);
    routerNavigateSpy = vi.spyOn(comp.router, 'navigate');

    const library = TestBed.inject(FaIconLibrary);
    library.addIcons(faEye, faPencilAlt, faPlus, faSort, faSortDown, faSortUp, faSync, faTimes);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    TestBed.resetTestingModule();
    httpMock.verify();
  });

  /** Answers GET api/budgets, then each usage request, and renders. */
  const loadList = async (budgets: IBudget[], usages: IBudgetUsage[]): Promise<HTMLElement> => {
    TestBed.tick();
    httpMock.expectOne(isBudgetList).flush(budgets);
    await vi.runAllTimersAsync();
    TestBed.tick();
    for (const usage of usages) {
      httpMock.expectOne({ method: 'GET', url: `api/budgets/${usage.budgetId}/usage` }).flush(usage);
    }
    await vi.runAllTimersAsync();
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  };

  it('should call load all on init', async () => {
    // WHEN
    await loadList([{ id: 24118 }], [usageAt(24118, 10)]);

    // THEN
    expect(comp.isLoading()).toEqual(false);
    expect(comp.budgets()[0]).toEqual(expect.objectContaining({ id: 24118 }));
  });

  it('should request the usage of every budget and render one bar per budget', async () => {
    const element = await loadList([budgetAt(1), budgetAt(2), budgetAt(3)], [usageAt(1, 10), usageAt(2, 85), usageAt(3, 120)]);

    expect(comp.usages()).toEqual({ 1: usageAt(1, 10), 2: usageAt(2, 85), 3: usageAt(3, 120) });
    expect(element.querySelectorAll('[data-cy="entityTable"]')).toHaveLength(3);
    expect(element.querySelectorAll('[data-cy="budgetUsage"]')).toHaveLength(3);
  });

  it('should colour each bar by its percent and cap the width at 100%', async () => {
    const percents = [0, 79.99, 80, 100, 100.01, 150];
    const budgets = percents.map((_, i) => budgetAt(i + 1));
    const usages = percents.map((percent, i) => usageAt(i + 1, percent));

    const element = await loadList(budgets, usages);

    const bars = Array.from(element.querySelectorAll<HTMLElement>('[data-cy="budgetUsageBar"]'));
    expect(bars.map(bar => ['bg-success', 'bg-warning', 'bg-danger'].find(c => bar.classList.contains(c)))).toEqual([
      'bg-success',
      'bg-success',
      'bg-warning',
      'bg-warning',
      'bg-danger',
      'bg-danger',
    ]);
    expect(bars.map(bar => bar.style.width)).toEqual(['0%', '79.99%', '80%', '100%', '100%', '100%']);
    expect(bars.map(bar => bar.textContent.trim())).toEqual(['0%', '79.99%', '80%', '100%', '100.01%', '150%']);
  });

  it('should still list a budget whose usage failed to load', async () => {
    TestBed.tick();
    httpMock.expectOne(isBudgetList).flush([budgetAt(1), budgetAt(2)]);
    await vi.runAllTimersAsync();
    TestBed.tick();
    httpMock.expectOne('api/budgets/1/usage').flush(usageAt(1, 50));
    httpMock.expectOne('api/budgets/2/usage').flush(null, { status: 500, statusText: 'Server Error' });
    await vi.runAllTimersAsync();
    fixture.detectChanges();
    const element = fixture.nativeElement as HTMLElement;

    expect(element.querySelectorAll('[data-cy="entityTable"]')).toHaveLength(2);
    expect(element.querySelectorAll('[data-cy="budgetUsage"]')).toHaveLength(1);
    expect(comp.usages()).toEqual({ 1: usageAt(1, 50) });
  });

  it('should show the empty state when there are no budgets', async () => {
    const element = await loadList([], []);

    const noResult = element.querySelector('#no-result');
    expect(noResult).not.toBeNull();
    expect(noResult!.classList).toContain('alert-warning');
    expect(noResult!.querySelector('[jhiTranslate="jhipsterSampleApplicationApp.budget.home.notFound"]')).not.toBeNull();
    expect(element.querySelector('[data-cy="budgetUsage"]')).toBeNull();
    httpMock.expectNone((req: TestRequest['request']) => req.url.endsWith('/usage'));
  });

  it('should show the User column to admins only', async () => {
    TestBed.inject(AccountService).authenticate({
      activated: true,
      authorities: [Authority.ADMIN],
      email: 'admin@localhost',
      firstName: 'Admin',
      langKey: 'en',
      lastName: 'Administrator',
      login: 'admin',
      imageUrl: '',
    });
    const element = await loadList([{ ...budgetAt(1), user: { id: 2, login: 'user' } }], [usageAt(1, 10)]);

    expect(comp.isAdmin()).toBe(true);
    expect(element.querySelector('[jhiSortBy="user.login"]')).not.toBeNull();
    expect(element.querySelector('[data-cy="entityTable"]')!.textContent).toContain('user');
  });

  it('should hide the User column from other users', async () => {
    const element = await loadList([budgetAt(1)], [usageAt(1, 10)]);

    expect(comp.isAdmin()).toBe(false);
    expect(element.querySelector('[jhiSortBy="user.login"]')).toBeNull();
  });

  describe('trackId', () => {
    it('should forward to budgetService', () => {
      const entity = { id: 24118 };
      vi.spyOn(service, 'getBudgetIdentifier');
      const id = comp.trackId(entity);
      expect(service.getBudgetIdentifier).toHaveBeenCalledWith(entity);
      expect(id).toBe(entity.id);
    });
  });

  it('should calculate the sort attribute for a non-id attribute', () => {
    // WHEN
    comp.navigateToWithComponentValues({ predicate: 'month', order: 'desc' });

    // THEN
    expect(routerNavigateSpy).toHaveBeenLastCalledWith(
      expect.anything(),
      expect.objectContaining({
        queryParams: expect.objectContaining({
          sort: ['month,desc'],
        }),
      }),
    );
  });

  it('should calculate the sort attribute for an id', () => {
    // WHEN
    TestBed.tick();
    httpMock.expectOne(isBudgetList);

    // THEN
    expect(service.budgetsParams()).toMatchObject({ sort: ['id,asc'] });
  });

  describe('delete', () => {
    let ngbModal: NgbModal;
    let deleteModalMock: any;

    beforeEach(() => {
      deleteModalMock = { componentInstance: {}, closed: new Subject() };
      // NgbModal is not a singleton using TestBed.inject.
      ngbModal = (comp as unknown as { modalService: NgbModal }).modalService;
      vi.spyOn(ngbModal, 'open').mockReturnValue(deleteModalMock);
    });

    it('on confirm should call load', () => {
      // GIVEN
      vi.spyOn(comp, 'load');

      // WHEN
      comp.delete(sampleWithRequiredData);
      deleteModalMock.closed.next('deleted');

      // THEN
      expect(ngbModal.open).toHaveBeenCalled();
      expect(deleteModalMock.componentInstance.budget).toEqual(sampleWithRequiredData);
      expect(comp.load).toHaveBeenCalled();
    });

    it('on dismiss should not call load', () => {
      // GIVEN
      vi.spyOn(comp, 'load');

      // WHEN
      comp.delete(sampleWithRequiredData);
      deleteModalMock.closed.next();

      // THEN
      expect(ngbModal.open).toHaveBeenCalled();
      expect(comp.load).not.toHaveBeenCalled();
    });
  });
});
