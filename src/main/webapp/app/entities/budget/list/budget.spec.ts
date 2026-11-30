import { afterEach, describe, expect, it, vi } from 'vitest';
import { HttpRequest } from '@angular/common/http';
import { HttpTestingController, TestRequest, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap } from '@angular/router';

import { FaIconLibrary } from '@fortawesome/angular-fontawesome';
import { faEye, faPencilAlt, faPlus, faSort, faSortDown, faSortUp, faSync, faTimes } from '@fortawesome/free-solid-svg-icons';
import { NgbModal } from '@ng-bootstrap/ng-bootstrap/modal';
import { provideTranslateService } from '@ngx-translate/core';
import { Subject, of } from 'rxjs';

import { AccountService } from 'app/core/auth';
import { IBudget, IBudgetUsage } from '../budget.model';
import { sampleUsage } from '../budget.test-samples';
import { BudgetService } from '../service/budget.service';

import { Budget, progressClass, progressWidth } from './budget';

vi.useFakeTimers();

const groceries: IBudget = {
  id: 1,
  month: '2026-11',
  limitAmount: 100,
  label: { id: 1, label: 'Groceries' },
  user: { id: 1, login: 'admin' },
};
const transport: IBudget = {
  id: 2,
  month: '2026-11',
  limitAmount: 80,
  label: { id: 2, label: 'Transport' },
  user: { id: 2, login: 'user' },
};
const leisure: IBudget = { id: 3, month: '2026-12', limitAmount: 50, label: { id: 3, label: 'Leisure' }, user: { id: 3, login: 'bob' } };

const usageFor = (budget: IBudget, spent: number): IBudgetUsage => {
  const limit = budget.limitAmount!;
  return {
    budgetId: budget.id,
    label: budget.label,
    month: budget.month!,
    limit,
    spent,
    remaining: limit - spent,
    percentUsed: Math.round((spent / limit) * 10000) / 100,
  };
};

const isListRequest = (req: HttpRequest<unknown>): boolean => req.method === 'GET' && /api\/budgets$/.test(req.url);
const isUsageRequest = (req: HttpRequest<unknown>): boolean => req.method === 'GET' && /api\/budgets\/\d+\/usage$/.test(req.url);
const usageId = (req: TestRequest): number => Number(/api\/budgets\/(\d+)\/usage$/.exec(req.request.url)![1]);

describe('Budget Management Component', () => {
  let httpMock: HttpTestingController;
  let comp: Budget;
  let fixture: ComponentFixture<Budget>;
  let service: BudgetService;
  let hasAnyAuthority: ReturnType<typeof vi.fn>;

  const createComponent = ({ sort = 'id,asc', admin = false }: { sort?: string; admin?: boolean } = {}): void => {
    hasAnyAuthority = vi.fn((authorities: string[] | string) => admin && [authorities].flat().includes('ROLE_ADMIN'));
    TestBed.configureTestingModule({
      providers: [
        provideTranslateService(),
        provideHttpClientTesting(),
        { provide: AccountService, useValue: { hasAnyAuthority } },
        {
          provide: ActivatedRoute,
          useValue: {
            data: of({ defaultSort: 'id,asc' }),
            queryParamMap: of(convertToParamMap({ sort })),
            snapshot: { queryParams: {}, queryParamMap: convertToParamMap({ sort }) },
          },
        },
      ],
    });

    fixture = TestBed.createComponent(Budget);
    comp = fixture.componentInstance;
    service = TestBed.inject(BudgetService);
    vi.spyOn(comp.router, 'navigate');

    TestBed.inject(FaIconLibrary).addIcons(faEye, faPencilAlt, faPlus, faSort, faSortDown, faSortUp, faSync, faTimes);
    httpMock = TestBed.inject(HttpTestingController);
  };

  /** Answers the list request, then lets the budgets effect start the usage requests. */
  const flushBudgets = async (rows: IBudget[]): Promise<void> => {
    TestBed.tick();
    httpMock.expectOne(isListRequest).flush(rows);
    await vi.runAllTimersAsync();
    TestBed.tick();
  };

  const flushUsages = (spentById: Record<number, number>, rows: IBudget[]): void => {
    for (const req of httpMock.match(isUsageRequest)) {
      const budget = rows.find(row => row.id === usageId(req))!;
      req.flush(usageFor(budget, spentById[budget.id] ?? 0));
    }
  };

  const cells = (dataCy: string): HTMLElement[] => Array.from(fixture.nativeElement.querySelectorAll(`[data-cy="${dataCy}"]`));
  const texts = (dataCy: string): string[] => cells(dataCy).map(cell => cell.textContent.replaceAll(/\s+/g, ' ').trim());
  const rowLabels = (): string[] =>
    Array.from<HTMLElement>(fixture.nativeElement.querySelectorAll('[data-cy="entityTable"] td:first-child')).map(cell =>
      cell.textContent.trim(),
    );

  afterEach(() => {
    httpMock.verify();
    TestBed.resetTestingModule();
  });

  describe('loading', () => {
    it('should load budgets, then the usage of every row', async () => {
      createComponent();

      await flushBudgets([groceries, transport]);
      const usageRequests = httpMock.match(isUsageRequest);
      expect(usageRequests.map(usageId).sort()).toEqual([1, 2]);

      usageRequests.find(req => usageId(req) === 1)!.flush(usageFor(groceries, 85));
      usageRequests.find(req => usageId(req) === 2)!.flush(usageFor(transport, 10));

      expect(comp.isLoading()).toEqual(false);
      expect(comp.budgets().map(budget => budget.id)).toEqual([1, 2]);
      expect(comp.usageOf(groceries)).toEqual(usageFor(groceries, 85));
      expect(comp.usageOf(transport)).toEqual(usageFor(transport, 10));
    });

    it('should ask the server for eager-loaded budgets', async () => {
      createComponent();

      TestBed.tick();
      const req = httpMock.expectOne(isListRequest);
      expect(req.request.params.get('eagerload')).toBe('true');
      req.flush([]);
      await vi.runAllTimersAsync();
    });

    it('should keep the usage cells empty until every row has its usage', async () => {
      createComponent();

      await flushBudgets([groceries, transport]);
      const usageRequests = httpMock.match(isUsageRequest);
      usageRequests.find(req => usageId(req) === 1)!.flush(usageFor(groceries, 85));
      fixture.detectChanges();

      // forkJoin only emits once all rows have responded.
      expect(comp.usages()).toEqual({});
      expect(texts('budgetSpent')).toEqual(['', '']);
      expect(cells('budgetProgress')).toHaveLength(0);

      usageRequests.find(req => usageId(req) === 2)!.flush(usageFor(transport, 10));
      fixture.detectChanges();

      expect(texts('budgetSpent')).toEqual(['85.00', '10.00']);
      expect(cells('budgetProgress')).toHaveLength(2);
    });

    it('should leave a row blank when its usage fails, and still show the others', async () => {
      createComponent();

      await flushBudgets([groceries, transport]);
      const usageRequests = httpMock.match(isUsageRequest);
      usageRequests.find(req => usageId(req) === 1)!.flush(usageFor(groceries, 85));
      usageRequests.find(req => usageId(req) === 2)!.flush(null, { status: 500, statusText: 'Server Error' });
      fixture.detectChanges();

      expect(comp.usageOf(transport)).toBeUndefined();
      expect(texts('budgetSpent')).toEqual(['85.00', '']);
    });

    it('should skip the usage requests and show the empty state when there are no budgets', async () => {
      createComponent();

      await flushBudgets([]);
      fixture.detectChanges();

      expect(httpMock.match(isUsageRequest)).toHaveLength(0);
      expect(comp.usages()).toEqual({});
      expect(fixture.nativeElement.querySelector('#no-result')).not.toBeNull();
      expect(cells('entityTable')).toHaveLength(0);
    });

    it('should reload budgets and usage on refresh', async () => {
      createComponent();
      await flushBudgets([groceries]);
      flushUsages({ 1: 10 }, [groceries]);

      comp.load();
      await flushBudgets([groceries]);
      flushUsages({ 1: 90 }, [groceries]);
      fixture.detectChanges();

      expect(texts('budgetSpent')).toEqual(['90.00']);
    });
  });

  describe('progressClass and progressWidth', () => {
    it.each([
      [0, 'bg-success'],
      [79.99, 'bg-success'],
      [80, 'bg-warning'],
      [100, 'bg-warning'],
      [100.01, 'bg-danger'],
      [112, 'bg-danger'],
    ])('should give %s percent the class %s', (percent, expected) => {
      expect(progressClass(percent)).toBe(expected);
    });

    it('should treat a missing percent as 0', () => {
      expect(progressClass(null)).toBe('bg-success');
      expect(progressWidth(undefined)).toBe(0);
    });

    it.each([
      [0, 0],
      [55.5, 55.5],
      [100, 100],
      [112, 100],
      [-5, 0],
    ])('should cap the width of %s percent to %s', (percent, expected) => {
      expect(progressWidth(percent)).toBe(expected);
    });
  });

  describe('usage cells', () => {
    it('should colour each bar by its threshold and cap its width while showing the real percent', async () => {
      createComponent();
      const under = { ...groceries, id: 1, limitAmount: 100 };
      const amber = { ...transport, id: 2, limitAmount: 100 };
      const over = { ...leisure, id: 3, limitAmount: 100 };
      const rows = [under, amber, over];

      await flushBudgets(rows);
      flushUsages({ 1: 40, 2: 80, 3: 112 }, rows);
      fixture.detectChanges();

      const bars = cells('budgetProgress');
      expect(bars[0].classList).toContain('bg-success');
      expect(bars[1].classList).toContain('bg-warning');
      expect(bars[2].classList).toContain('bg-danger');
      expect(bars.every(bar => bar.classList.contains('progress-bar'))).toBe(true);
      expect(bars.map(bar => bar.style.width)).toEqual(['40%', '80%', '100%']);

      expect(texts('budgetPercent')).toEqual(['40%', '80%', '112%']);
      const percents = cells('budgetPercent');
      expect(percents[0].classList).not.toContain('text-danger');
      expect(percents[1].classList).not.toContain('text-danger');
      expect(percents[2].classList).toContain('text-danger');

      const progress = fixture.nativeElement.querySelectorAll('[role="progressbar"]');
      expect(progress[2].getAttribute('aria-valuenow')).toBe('112');
    });

    it('should show a negative remaining amount in red', async () => {
      createComponent();
      await flushBudgets([transport]);
      httpMock.expectOne(isUsageRequest).flush({ ...sampleUsage, budgetId: transport.id });
      fixture.detectChanges();

      expect(texts('budgetSpent')).toEqual(['89.60']);
      expect(texts('budgetRemaining')).toEqual(['-9.60']);
      expect(cells('budgetRemaining')[0].classList).toContain('text-danger');
      expect(texts('budgetPercent')).toEqual(['112%']);
      expect(cells('budgetPercent')[0].classList).toContain('text-danger');
    });

    it('should not show a positive remaining amount in red', async () => {
      createComponent();
      await flushBudgets([groceries]);
      flushUsages({ 1: 30 }, [groceries]);
      fixture.detectChanges();

      expect(texts('budgetRemaining')).toEqual(['70.00']);
      expect(cells('budgetRemaining')[0].classList).not.toContain('text-danger');
    });
  });

  describe('owner column', () => {
    it('should be hidden for a non-admin user', async () => {
      createComponent({ admin: false });
      await flushBudgets([groceries]);
      flushUsages({}, [groceries]);
      fixture.detectChanges();

      expect(hasAnyAuthority).toHaveBeenCalledWith('ROLE_ADMIN');
      expect(fixture.nativeElement.querySelector('[data-cy="budgetOwnerHeader"]')).toBeNull();
      expect(cells('budgetOwner')).toHaveLength(0);
    });

    it('should be shown to an admin', async () => {
      createComponent({ admin: true });
      await flushBudgets([groceries, transport]);
      flushUsages({}, [groceries, transport]);
      fixture.detectChanges();

      expect(fixture.nativeElement.querySelector('[data-cy="budgetOwnerHeader"]')).not.toBeNull();
      expect(texts('budgetOwner')).toEqual(['admin', 'user']);
    });
  });

  describe('sorting', () => {
    const rows = [groceries, transport, leisure];

    it('should order rows by label.label', async () => {
      createComponent({ sort: 'label.label,asc' });
      await flushBudgets(rows);
      flushUsages({}, rows);
      fixture.detectChanges();

      expect(rowLabels()).toEqual(['Groceries', 'Leisure', 'Transport']);
    });

    it('should order rows by label.label descending', async () => {
      createComponent({ sort: 'label.label,desc' });
      await flushBudgets(rows);
      flushUsages({}, rows);
      fixture.detectChanges();

      expect(rowLabels()).toEqual(['Transport', 'Leisure', 'Groceries']);
    });

    it('should order rows by user.login', async () => {
      createComponent({ sort: 'user.login,desc', admin: true });
      await flushBudgets(rows);
      flushUsages({}, rows);
      fixture.detectChanges();

      expect(texts('budgetOwner')).toEqual(['user', 'bob', 'admin']);
      expect(rowLabels()).toEqual(['Transport', 'Leisure', 'Groceries']);
    });

    it('should send the sort to the router when a column is sorted', () => {
      createComponent();

      comp.navigateToWithComponentValues({ predicate: 'month', order: 'asc' });

      expect(comp.router.navigate).toHaveBeenLastCalledWith(
        expect.anything(),
        expect.objectContaining({ queryParams: expect.objectContaining({ sort: ['month,asc'] }) }),
      );
      TestBed.tick();
      httpMock.match(isListRequest);
    });
  });

  describe('trackId', () => {
    it('should forward to budgetService', () => {
      createComponent();
      const entity = { id: 2847 };
      vi.spyOn(service, 'getBudgetIdentifier');
      const id = comp.trackId(entity);
      expect(service.getBudgetIdentifier).toHaveBeenCalledWith(entity);
      expect(id).toBe(entity.id);
    });
  });

  describe('delete', () => {
    let ngbModal: NgbModal;
    let deleteModalMock: any;

    const openDelete = (): void => {
      deleteModalMock = { componentInstance: {}, closed: new Subject() };
      // NgbModal is not a singleton using TestBed.inject.
      ngbModal = (comp as unknown as { modalService: NgbModal }).modalService;
      vi.spyOn(ngbModal, 'open').mockReturnValue(deleteModalMock);
    };

    it('on confirm should reload the list and its usage', async () => {
      createComponent();
      await flushBudgets([groceries, transport]);
      flushUsages({}, [groceries, transport]);
      openDelete();

      // WHEN
      comp.delete(groceries);
      expect(deleteModalMock.componentInstance.budget).toEqual(groceries);
      deleteModalMock.closed.next('deleted');

      // THEN
      expect(ngbModal.open).toHaveBeenCalled();
      await flushBudgets([transport]);
      const usageRequests = httpMock.match(isUsageRequest);
      expect(usageRequests.map(usageId)).toEqual([2]);
      usageRequests[0].flush(usageFor(transport, 20));
      fixture.detectChanges();

      expect(rowLabels()).toEqual(['Transport']);
      expect(texts('budgetSpent')).toEqual(['20.00']);
    });

    it('on dismiss should not reload', async () => {
      createComponent();
      await flushBudgets([groceries]);
      flushUsages({}, [groceries]);
      openDelete();
      vi.spyOn(comp, 'load');

      // WHEN
      comp.delete(groceries);
      deleteModalMock.closed.next();
      TestBed.tick();

      // THEN
      expect(ngbModal.open).toHaveBeenCalled();
      expect(comp.load).not.toHaveBeenCalled();
      expect(httpMock.match(isListRequest)).toHaveLength(0);
    });
  });
});
