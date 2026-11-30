import { MockInstance, afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { HttpResponse } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, convertToParamMap } from '@angular/router';

import { FaIconLibrary } from '@fortawesome/angular-fontawesome';
import { faChevronLeft, faChevronRight, faFileCsv, faFileInvoiceDollar, faRightLeft, faRotate } from '@fortawesome/free-solid-svg-icons';
import { provideTranslateService } from '@ngx-translate/core';
import { BehaviorSubject, of } from 'rxjs';

import { currentMonth, shiftMonth } from '../banking.model';

import { Statement } from './statement';
import { IStatement } from './statement.model';
import { StatementService } from './statement.service';

describe('Statement Component', () => {
  let comp: Statement;
  let fixture: ComponentFixture<Statement>;
  let httpMock: HttpTestingController;
  let queryParams: BehaviorSubject<ReturnType<typeof convertToParamMap>>;
  let navigateSpy: MockInstance;

  const statement: IStatement = {
    accountId: 3,
    accountName: 'Current account',
    month: '2026-11',
    openingBalance: -498.84,
    closingBalance: 1535.11,
    totalCredits: 3200,
    totalDebits: -1166.05,
    operations: [
      {
        id: 2,
        date: '2026-11-28T00:00:00Z',
        description: 'Salary',
        amount: 3200,
        labels: [{ id: 1, label: 'Salary' }],
        recurringOperation: { id: 9 },
      },
      { id: 1, date: '2026-11-01T00:00:00Z', description: 'Rent', amount: -950, labels: [{ id: 2, label: 'Housing' }] },
      { id: 3, date: '2026-11-10T00:00:00Z', description: 'Transfer to Savings', amount: -216.05, labels: [], transferRef: 'abc' },
    ],
    labelTotals: [
      { labelId: 2, label: 'Housing', credits: 0, debits: -950, net: -950 },
      { labelId: 1, label: 'Salary', credits: 3200, debits: 0, net: 3200 },
      { labelId: null, label: 'Unlabelled', credits: 0, debits: -216.05, net: -216.05 },
    ],
  };

  const flushAccounts = (): void => {
    httpMock
      .expectOne(req => req.url.endsWith('api/bank-accounts'))
      .flush([
        { id: 3, name: 'Current account' },
        { id: 4, name: 'Savings' },
      ]);
  };

  beforeEach(() => {
    queryParams = new BehaviorSubject(convertToParamMap({ account: '3', month: '2026-11' }));
    TestBed.configureTestingModule({
      providers: [
        provideTranslateService(),
        provideHttpClientTesting(),
        { provide: ActivatedRoute, useValue: { queryParamMap: queryParams.asObservable(), snapshot: {} } },
      ],
    });
    httpMock = TestBed.inject(HttpTestingController);
    TestBed.inject(FaIconLibrary).addIcons(faChevronLeft, faChevronRight, faFileCsv, faFileInvoiceDollar, faRightLeft, faRotate);
    navigateSpy = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    fixture = TestBed.createComponent(Statement);
    comp = fixture.componentInstance;
  });

  afterEach(() => httpMock.verify());

  it('should load the statement for the account and month of the URL', () => {
    flushAccounts();
    const req = httpMock.expectOne(r => r.url.endsWith('api/bank-accounts/3/statement'));
    expect(req.request.params.get('month')).toBe('2026-11');
    req.flush(statement);

    expect(comp.accountId()).toBe(3);
    expect(comp.month()).toBe('2026-11');
    expect(comp.statement()).toEqual(statement);
    expect(navigateSpy).not.toHaveBeenCalled();

    fixture.detectChanges();
    const element: HTMLElement = fixture.nativeElement;
    expect(element.querySelector('[data-cy="statementOpening"]')?.textContent).toContain('-498.84');
    expect(element.querySelector('[data-cy="statementClosing"]')?.textContent).toContain('1,535.11');
    expect(element.querySelectorAll('[data-cy="labelBreakdownRow"]')).toHaveLength(3);
    expect(element.querySelectorAll('[data-cy="statementOperation"]')).toHaveLength(3);
  });

  it('should sort label rows from biggest debit to biggest credit with proportional bars', () => {
    flushAccounts();
    httpMock.expectOne(r => r.url.endsWith('/statement')).flush(statement);

    const rows = comp.labelRows();
    expect(rows.map(r => r.label)).toEqual(['Housing', 'Unlabelled', 'Salary']);
    expect(rows[2].width).toBe(100);
    expect(rows[0].width).toBeCloseTo((950 / 3200) * 100);
  });

  it('should order operations by date and tag recurring/transfer sources', () => {
    flushAccounts();
    httpMock.expectOne(r => r.url.endsWith('/statement')).flush(statement);

    const ops = comp.operations();
    expect(ops.map(o => o.description)).toEqual(['Rent', 'Transfer to Savings', 'Salary']);
    expect(ops.map(o => comp.source(o))).toEqual([null, 'transfer', 'recurring']);
  });

  it('should keep account and month in the URL when navigating months', () => {
    flushAccounts();
    httpMock.expectOne(r => r.url.endsWith('/statement')).flush(statement);

    comp.previousMonth();
    expect(navigateSpy).toHaveBeenLastCalledWith([], expect.objectContaining({ queryParams: { account: 3, month: '2026-10' } }));
    comp.nextMonth();
    expect(navigateSpy).toHaveBeenLastCalledWith([], expect.objectContaining({ queryParams: { account: 3, month: '2026-12' } }));
    comp.selectMonth('2025-01');
    expect(navigateSpy).toHaveBeenLastCalledWith([], expect.objectContaining({ queryParams: { account: 3, month: '2025-01' } }));
    comp.selectAccount(4);
    expect(navigateSpy).toHaveBeenLastCalledWith([], expect.objectContaining({ queryParams: { account: 4, month: '2026-11' } }));

    // a URL change reloads the statement
    queryParams.next(convertToParamMap({ account: '4', month: '2026-10' }));
    httpMock.expectOne(r => r.url.endsWith('api/bank-accounts/4/statement') && r.params.get('month') === '2026-10').flush(statement);
  });

  it('should preselect the first account (current month) when the URL has none', () => {
    queryParams.next(convertToParamMap({}));
    flushAccounts();

    expect(comp.month()).toBe(currentMonth());
    expect(navigateSpy).toHaveBeenLastCalledWith(
      [],
      expect.objectContaining({ queryParams: { account: 3, month: currentMonth() }, replaceUrl: true }),
    );
    httpMock.expectOne(r => r.url.endsWith('api/bank-accounts/3/statement'));
  });

  it('should export the CSV with the server file name', () => {
    flushAccounts();
    httpMock.expectOne(r => r.url.endsWith('/statement')).flush(statement);
    const service = TestBed.inject(StatementService);
    const blob = new Blob(['date;description;amount;labels\n']);
    vi.spyOn(service, 'downloadCsv').mockReturnValue(of(new HttpResponse({ body: blob, headers: undefined })));
    const saveSpy = vi.spyOn(comp as unknown as { saveFile: (b: Blob, n: string) => void }, 'saveFile').mockImplementation(() => undefined);

    comp.exportCsv();

    expect(service.downloadCsv).toHaveBeenCalledWith(3, '2026-11');
    expect(saveSpy).toHaveBeenCalledWith(blob, 'statement-3-2026-11.csv');
    expect(comp.isExporting()).toBe(false);
  });
});

describe('banking month helpers', () => {
  it('should shift months across years', () => {
    expect(shiftMonth('2026-01', -1)).toBe('2025-12');
    expect(shiftMonth('2026-12', 1)).toBe('2027-01');
  });

  it('should format the current month as YYYY-MM', () => {
    expect(currentMonth(new Date(2026, 0, 31))).toBe('2026-01');
  });
});
