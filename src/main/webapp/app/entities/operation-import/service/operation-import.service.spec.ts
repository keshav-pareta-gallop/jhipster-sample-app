import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { IImportPreview, IImportResult } from '../operation-import.model';

import { OperationImportService } from './operation-import.service';

describe('OperationImport Service', () => {
  let service: OperationImportService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClientTesting()] });
    service = TestBed.inject(OperationImportService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('should post the file as multipart to the preview endpoint', () => {
    const file = new File(['date,description,amount,labels\n'], 'ops.csv', { type: 'text/csv' });
    let actual: IImportPreview | undefined;

    service.preview(3, file).subscribe(res => (actual = res));

    const req = httpMock.expectOne({ method: 'POST', url: 'api/bank-accounts/3/operations/import/preview' });
    expect(req.request.body).toBeInstanceOf(FormData);
    expect((req.request.body as FormData).get('file')).toBeInstanceOf(File);
    req.flush({ rows: [], validCount: 0, duplicateCount: 0, errorCount: 0 });
    expect(actual?.validCount).toBe(0);
  });

  it('should post the rows to the confirm endpoint', () => {
    const request = {
      rows: [{ line: 2, date: '2026-11-02', description: 'Bakery', amount: '-6.40', labels: '' }],
      includeDuplicates: true,
    };
    let actual: IImportResult | undefined;

    service.confirm(3, request).subscribe(res => (actual = res));

    const req = httpMock.expectOne({ method: 'POST', url: 'api/bank-accounts/3/operations/import/confirm' });
    expect(req.request.body).toEqual(request);
    req.flush({ imported: 1, skipped: 0 }, { status: 201, statusText: 'Created' });
    expect(actual).toEqual({ imported: 1, skipped: 0 });
  });
});
