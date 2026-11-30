import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { IImportPreview, IImportResult, IImportRow } from './csv-import.model';
import { OperationImportService } from './operation-import.service';

describe('OperationImport Service', () => {
  let service: OperationImportService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClientTesting()] });
    service = TestBed.inject(OperationImportService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => httpMock.verify());

  it('should upload the file as multipart part "file" for preview', () => {
    const file = new File(['date;description;amount;labels\n'], 'ops.csv', { type: 'text/csv' });
    let result: IImportPreview | undefined;

    service.preview(5, file, true).subscribe(r => (result = r));

    const req = httpMock.expectOne({ method: 'POST' });
    expect(req.request.url).toMatch(/api\/bank-accounts\/5\/operations\/import\/preview$/);
    expect(req.request.params.get('includeDuplicates')).toBe('true');
    expect(req.request.body).toBeInstanceOf(FormData);
    const part = (req.request.body as FormData).get('file') as File;
    expect(part.name).toBe('ops.csv');
    const preview: IImportPreview = { rows: [], validCount: 0, invalidCount: 0, duplicateCount: 0, resultingBalance: 10 };
    req.flush(preview);
    expect(result).toEqual(preview);
  });

  it('should POST the confirm request as JSON', () => {
    let result: IImportResult | undefined;
    const request = { rows: [{ date: '2026-11-01', description: 'Rent', amount: -950, labels: ['Housing'] }], includeDuplicates: false };

    service.confirm(5, request).subscribe(r => (result = r));

    const req = httpMock.expectOne({ method: 'POST' });
    expect(req.request.url).toMatch(/api\/bank-accounts\/5\/operations\/import\/confirm$/);
    expect(req.request.body).toEqual(request);
    req.flush({ imported: 1, skippedDuplicates: 0, newBalance: 50 }, { status: 201, statusText: 'Created' });
    expect(result).toEqual({ imported: 1, skippedDuplicates: 0, newBalance: 50 });
  });

  it('should send back only VALID and DUPLICATE rows, never INVALID ones', () => {
    const rows: IImportRow[] = [
      { line: 2, date: '2026-11-01', description: 'Rent', amount: -950, labels: ['Housing'], status: 'VALID', errors: [] },
      { line: 3, date: '2026-11-31', description: 'Bakery', amount: -6.2, labels: [], status: 'INVALID', errors: ['bad date'] },
      {
        line: 4,
        date: '2026-11-01',
        description: 'Rent',
        amount: -950,
        labels: null,
        status: 'DUPLICATE',
        errors: ['Duplicate of line 2'],
      },
    ];

    expect(service.toConfirmRequest(rows, true)).toEqual({
      rows: [
        { date: '2026-11-01', description: 'Rent', amount: -950, labels: ['Housing'] },
        { date: '2026-11-01', description: 'Rent', amount: -950, labels: [] },
      ],
      includeDuplicates: true,
    });
  });
});
