import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { HttpResponse } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { IStatement } from './statement.model';
import { StatementService } from './statement.service';

describe('Statement Service', () => {
  let service: StatementService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClientTesting()] });
    service = TestBed.inject(StatementService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => httpMock.verify());

  it('should GET the statement of an account for a month', () => {
    const statement: IStatement = {
      accountId: 3,
      accountName: 'Current',
      month: '2026-11',
      openingBalance: 100,
      closingBalance: 150,
      totalCredits: 80,
      totalDebits: -30,
      operations: [],
      labelTotals: [],
    };
    let result: IStatement | undefined;

    service.getStatement(3, '2026-11').subscribe(r => (result = r));

    const req = httpMock.expectOne({ method: 'GET' });
    expect(req.request.url).toMatch(/api\/bank-accounts\/3\/statement$/);
    expect(req.request.params.get('month')).toBe('2026-11');
    req.flush(statement);
    expect(result).toEqual(statement);
  });

  it('should download the CSV as a blob', () => {
    let response: HttpResponse<Blob> | undefined;

    service.downloadCsv(3, '2026-11').subscribe(r => (response = r));

    const req = httpMock.expectOne({ method: 'GET' });
    expect(req.request.url).toMatch(/api\/bank-accounts\/3\/statement\.csv$/);
    expect(req.request.params.get('month')).toBe('2026-11');
    expect(req.request.responseType).toBe('blob');
    req.flush(new Blob(['date;description;amount;labels\n'], { type: 'text/csv' }), {
      headers: { 'Content-Disposition': 'attachment; filename="statement-3-2026-11.csv"' },
    });
    expect(response?.body).toBeInstanceOf(Blob);
    expect(service.fileName(response!, 3, '2026-11')).toBe('statement-3-2026-11.csv');
  });

  it('should fall back to statement-{accountId}-{month}.csv without Content-Disposition', () => {
    expect(service.fileName(new HttpResponse<Blob>({ body: null }), 7, '2026-01')).toBe('statement-7-2026-01.csv');
  });
});
