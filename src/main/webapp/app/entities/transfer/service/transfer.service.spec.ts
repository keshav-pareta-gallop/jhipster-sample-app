import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { ITransferResult } from '../transfer.model';

import { TransferService } from './transfer.service';

describe('Transfer Service', () => {
  let service: TransferService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClientTesting()] });
    service = TestBed.inject(TransferService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('should post the transfer and return the paired operations with the new balances', () => {
    const result: ITransferResult = {
      transferRef: '6f1c2d55-1111-4444-8888-000000000001',
      debit: { id: 1, amount: -100 },
      credit: { id: 2, amount: 100 },
      fromBalance: 1140.5,
      toBalance: 8100,
    };
    let actual: ITransferResult | undefined;

    service.transfer({ fromAccountId: 1, toAccountId: 2, amount: 100, description: null }).subscribe(res => (actual = res));

    const req = httpMock.expectOne({ method: 'POST', url: 'api/transfers' });
    expect(req.request.body).toEqual({ fromAccountId: 1, toAccountId: 2, amount: 100, description: null });
    req.flush(result);
    expect(actual).toEqual(result);
  });
});
