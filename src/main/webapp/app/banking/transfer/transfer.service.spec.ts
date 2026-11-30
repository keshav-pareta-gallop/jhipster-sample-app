import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { ITransferResult } from './transfer.model';
import { TransferService } from './transfer.service';

describe('Transfer Service', () => {
  let service: TransferService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClientTesting()] });
    service = TestBed.inject(TransferService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => httpMock.verify());

  it('should POST the transfer request to api/transfers and return the result', () => {
    const response: ITransferResult = {
      transferRef: '7f3c-1234',
      debitOperation: { id: 1, amount: -50 },
      creditOperation: { id: 2, amount: 50 },
      fromBalance: 50,
      toBalance: 150,
    };
    let result: ITransferResult | undefined;

    service.transfer({ fromAccountId: 1, toAccountId: 2, amount: 50, description: 'Savings' }).subscribe(r => (result = r));

    const req = httpMock.expectOne({ method: 'POST' });
    expect(req.request.url).toMatch(/api\/transfers$/);
    expect(req.request.body).toEqual({ fromAccountId: 1, toAccountId: 2, amount: 50, description: 'Savings' });
    req.flush(response, { status: 201, statusText: 'Created' });
    expect(result).toEqual(response);
  });
});
