import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, convertToParamMap } from '@angular/router';

import { FaIconLibrary } from '@fortawesome/angular-fontawesome';
import { faDownload } from '@fortawesome/free-solid-svg-icons';
import { provideTranslateService } from '@ngx-translate/core';
import { BehaviorSubject } from 'rxjs';

import { IStatement } from './statement.model';
import { Statement, currentMonth, shiftMonth } from './statement';

const statement: IStatement = {
  account: { id: 1, name: 'Main checking' },
  month: '2026-11',
  openingBalance: 1412.3,
  closingBalance: 1240.5,
  totalCredits: 3200,
  totalDebits: -3371.8,
  operations: [
    {
      id: 1,
      date: '2026-11-01T00:00:00Z',
      description: 'Rent',
      amount: -950,
      labels: [{ id: 2, label: 'housing' }],
      recurringOperation: { id: 4 },
    },
    { id: 2, date: '2026-11-10T09:00:00Z', description: 'Transfer to Savings', amount: -2000, transferRef: 'ref' },
    { id: 3, date: '2026-11-28T00:00:00Z', description: 'Salary', amount: 3200, labels: [{ id: 3, label: 'salary' }] },
    { id: 4, date: '2026-11-29T00:00:00Z', description: 'Supermarket', amount: -421.8, labels: [{ id: 1, label: 'groceries' }] },
  ],
  labelTotals: [
    { labelId: 1, label: 'groceries', credits: 0, debits: -421.8, net: -421.8, count: 1 },
    { labelId: 2, label: 'housing', credits: 0, debits: -950, net: -950, count: 1 },
    { labelId: 3, label: 'salary', credits: 3200, debits: 0, net: 3200, count: 1 },
    { labelId: null, label: 'Unlabelled', credits: 0, debits: -2000, net: -2000, count: 1 },
  ],
};

describe('Statement month helpers', () => {
  it('should shift months across years', () => {
    expect(shiftMonth('2026-11', 1)).toBe('2026-12');
    expect(shiftMonth('2026-12', 1)).toBe('2027-01');
    expect(shiftMonth('2026-01', -1)).toBe('2025-12');
    expect(currentMonth()).toMatch(/^\d{4}-\d{2}$/);
  });
});

describe('Statement Component', () => {
  let fixture: ComponentFixture<Statement>;
  let comp: Statement;
  let httpMock: HttpTestingController;
  let router: Router;
  let paramMap: BehaviorSubject<ReturnType<typeof convertToParamMap>>;
  let queryParamMap: BehaviorSubject<ReturnType<typeof convertToParamMap>>;

  const element = (dataCy: string): HTMLElement | null =>
    (fixture.nativeElement as HTMLElement).querySelector<HTMLElement>(`[data-cy="${dataCy}"]`);

  const start = (params: Record<string, string>, queryParams: Record<string, string>): void => {
    paramMap = new BehaviorSubject(convertToParamMap(params));
    queryParamMap = new BehaviorSubject(convertToParamMap(queryParams));
    TestBed.configureTestingModule({
      providers: [
        provideTranslateService(),
        provideHttpClientTesting(),
        { provide: ActivatedRoute, useValue: { paramMap, queryParamMap } },
      ],
    });
    TestBed.inject(FaIconLibrary).addIcons(faDownload);
    httpMock = TestBed.inject(HttpTestingController);
    router = TestBed.inject(Router);
    vi.spyOn(router, 'navigate').mockResolvedValue(true);
    fixture = TestBed.createComponent(Statement);
    comp = fixture.componentInstance;
    fixture.detectChanges();
  };

  const flushAccounts = (): void => {
    httpMock.expectOne({ method: 'GET', url: 'api/bank-accounts' }).flush([
      { id: 1, name: 'Main checking', balance: 1240.5 },
      { id: 2, name: 'Savings', balance: 8000 },
    ]);
  };

  const flushStatement = (accountId: number, month: string, body: IStatement = statement): void => {
    const req = httpMock.expectOne(r => r.url === `api/bank-accounts/${accountId}/statement`);
    expect(req.request.params.get('month')).toBe(month);
    req.flush(body);
    fixture.detectChanges();
  };

  afterEach(() => {
    httpMock.verify();
  });

  describe('with an account and a month in the URL', () => {
    beforeEach(() => start({ id: '1' }, { month: '2026-11' }));

    it('should load the statement and show the four summary cards', () => {
      flushStatement(1, '2026-11');
      flushAccounts();
      fixture.detectChanges();

      expect(comp.month()).toBe('2026-11');
      expect(element('statementOpening')!.textContent).toContain('1,412.30');
      expect(element('statementCredits')!.textContent).toContain('3,200.00');
      expect(element('statementDebits')!.textContent).toContain('-3,371.80');
      expect(element('statementClosing')!.textContent).toContain('1,240.50');
    });

    it('should show a running balance from the opening balance', () => {
      flushStatement(1, '2026-11');
      flushAccounts();
      fixture.detectChanges();

      expect(comp.rows().map(row => row.balance)).toEqual([462.3, -1537.7, 1662.3, 1240.5]);
      const balances = Array.from(fixture.nativeElement.querySelectorAll('[data-cy="statementRunningBalance"]')).map(cell =>
        (cell as HTMLElement).textContent.trim(),
      );
      expect(balances).toEqual(['462.30', '-1,537.70', '1,662.30', '1,240.50']);
    });

    it('should show the per-label breakdown with the share of debits', () => {
      flushStatement(1, '2026-11');
      flushAccounts();
      fixture.detectChanges();

      const rows = fixture.nativeElement.querySelectorAll('[data-cy="statementLabelTotal"]');
      expect(rows).toHaveLength(4);
      expect(comp.debitShare(statement.labelTotals[1])).toBe(28);
      expect(comp.debitShare(statement.labelTotals[2])).toBe(0);
      // salary has no debits: no bar
      expect(fixture.nativeElement.querySelectorAll('[data-cy="statementDebitShare"]')).toHaveLength(3);
    });

    it('should keep the month in the query param when navigating months', () => {
      flushStatement(1, '2026-11');
      flushAccounts();

      comp.previousMonth();
      expect(router.navigate).toHaveBeenLastCalledWith([], expect.objectContaining({ queryParams: { month: '2026-10' } }));
      comp.nextMonth();
      expect(router.navigate).toHaveBeenLastCalledWith([], expect.objectContaining({ queryParams: { month: '2026-12' } }));
      comp.changeMonth('2027-02');
      expect(router.navigate).toHaveBeenLastCalledWith([], expect.objectContaining({ queryParams: { month: '2027-02' } }));
      vi.mocked(router.navigate).mockClear();
      comp.changeMonth('2027-13');
      expect(router.navigate).not.toHaveBeenCalled();

      // the route drives the load
      queryParamMap.next(convertToParamMap({ month: '2026-10' }));
      flushStatement(1, '2026-10', { ...statement, month: '2026-10', operations: [], labelTotals: [] });
      expect(element('statementEmpty')).not.toBeNull();
    });

    it('should switch account through the URL', () => {
      flushStatement(1, '2026-11');
      flushAccounts();

      comp.selectAccount('2');

      expect(router.navigate).toHaveBeenCalledWith(['/bank-account', 2, 'statement'], {
        queryParams: { month: '2026-11' },
        replaceUrl: false,
      });
    });

    it('should download the CSV export', () => {
      flushStatement(1, '2026-11');
      flushAccounts();
      const createObjectURL = vi.fn().mockReturnValue('blob:statement');
      const revokeObjectURL = vi.fn();
      URL.createObjectURL = createObjectURL;
      URL.revokeObjectURL = revokeObjectURL;
      const click = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => undefined);

      comp.exportCsv();
      const req = httpMock.expectOne(r => r.url === 'api/bank-accounts/1/statement/export');
      req.flush(new Blob(['date,description'], { type: 'text/csv' }), {
        headers: { 'Content-Disposition': 'attachment; filename="statement-1-2026-11.csv"' },
      });

      expect(createObjectURL).toHaveBeenCalled();
      expect(click).toHaveBeenCalled();
      expect(revokeObjectURL).toHaveBeenCalledWith('blob:statement');
      expect(comp.isExporting()).toBe(false);
    });
  });

  describe('on /statement without an account', () => {
    beforeEach(() => start({}, {}));

    it('should default to the current month and open the first account', () => {
      flushAccounts();

      expect(comp.month()).toBe(currentMonth());
      expect(router.navigate).toHaveBeenCalledWith(['/bank-account', 1, 'statement'], {
        queryParams: { month: currentMonth() },
        replaceUrl: true,
      });
    });
  });
});
