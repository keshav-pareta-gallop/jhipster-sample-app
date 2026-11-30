import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { HttpResponse } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { IStatement } from '../statement.model';

import { StatementService } from './statement.service';

describe('Statement Service', () => {
  let service: StatementService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClientTesting()] });
    service = TestBed.inject(StatementService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('should get the statement of an account for a month', () => {
    let actual: IStatement | undefined;

    service.find(7, '2026-11').subscribe(res => (actual = res));

    const req = httpMock.expectOne(r => r.method === 'GET' && r.url === 'api/bank-accounts/7/statement');
    expect(req.request.params.get('month')).toBe('2026-11');
    req.flush({ month: '2026-11', openingBalance: 10 });
    expect(actual?.openingBalance).toBe(10);
  });

  it('should download the CSV export as a blob', () => {
    let actual: HttpResponse<Blob> | undefined;

    service.export(7, '2026-11').subscribe(res => (actual = res));

    const req = httpMock.expectOne(r => r.method === 'GET' && r.url === 'api/bank-accounts/7/statement/export');
    expect(req.request.params.get('month')).toBe('2026-11');
    expect(req.request.responseType).toBe('blob');
    req.flush(new Blob(['date,description,amount,labels,balance'], { type: 'text/csv' }));
    expect(actual?.body).toBeInstanceOf(Blob);
  });
});
