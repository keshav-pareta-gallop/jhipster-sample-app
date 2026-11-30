import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';

import { FaIconLibrary } from '@fortawesome/angular-fontawesome';
import {
  faArrowLeft,
  faCheck,
  faCircleCheck,
  faCircleExclamation,
  faFileImport,
  faFileInvoiceDollar,
  faMagnifyingGlass,
  faTriangleExclamation,
} from '@fortawesome/free-solid-svg-icons';
import { TranslateService, provideTranslateService } from '@ngx-translate/core';

import { CsvImport } from './csv-import';
import { IImportPreview } from './csv-import.model';

describe('CsvImport Component', () => {
  let comp: CsvImport;
  let fixture: ComponentFixture<CsvImport>;
  let httpMock: HttpTestingController;

  const previewWithInvalid: IImportPreview = {
    rows: [
      { line: 2, date: '2026-11-29', description: 'Pharmacy', amount: -18.5, labels: ['Health'], status: 'VALID', errors: [] },
      {
        line: 3,
        date: '2026-11-14',
        description: 'Lidl',
        amount: -45.75,
        labels: ['Groceries'],
        status: 'DUPLICATE',
        errors: ['Duplicate of an existing operation'],
      },
      {
        line: 4,
        date: '2026-11-27',
        description: 'Dinner',
        amount: -12.345,
        labels: ['Restaurants'],
        status: 'INVALID',
        errors: ['Amount has more than 2 decimals', 'Unknown label "Restaurants"'],
      },
    ],
    validCount: 1,
    invalidCount: 1,
    duplicateCount: 1,
    resultingBalance: 981.5,
  };

  const previewWithoutInvalid: IImportPreview = {
    ...previewWithInvalid,
    rows: previewWithInvalid.rows.filter(r => r.status !== 'INVALID'),
    invalidCount: 0,
  };

  const element = (): HTMLElement => fixture.nativeElement as HTMLElement;

  const selectFileAndPreview = (preview: IImportPreview): void => {
    httpMock
      .expectOne(req => req.url.endsWith('api/bank-accounts'))
      .flush([
        { id: 5, name: 'Current account' },
        { id: 6, name: 'Savings' },
      ]);
    const file = new File(['date;description;amount;labels\n'], 'ops.csv', { type: 'text/csv' });
    comp.onFileChange({ target: { files: [file] } } as unknown as Event);
    comp.doPreview();
    const req = httpMock.expectOne(r => r.url.endsWith('operations/import/preview'));
    expect(req.request.url).toMatch(/bank-accounts\/6\//);
    req.flush(preview);
    fixture.detectChanges();
  };

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideTranslateService(),
        provideHttpClientTesting(),
        provideRouter([]),
        { provide: ActivatedRoute, useValue: { snapshot: { queryParamMap: convertToParamMap({ account: '6' }) } } },
      ],
    });
    httpMock = TestBed.inject(HttpTestingController);
    TestBed.inject(FaIconLibrary).addIcons(
      faArrowLeft,
      faCheck,
      faCircleCheck,
      faCircleExclamation,
      faFileImport,
      faFileInvoiceDollar,
      faMagnifyingGlass,
      faTriangleExclamation,
    );
    fixture = TestBed.createComponent(CsvImport);
    comp = fixture.componentInstance;
  });

  afterEach(() => httpMock.verify());

  it('should start on step 1 with the account from the URL and preview disabled until a file is chosen', () => {
    httpMock.expectOne(req => req.url.endsWith('api/bank-accounts')).flush([{ id: 5 }, { id: 6 }]);
    fixture.detectChanges();

    expect(comp.step()).toBe(1);
    expect(comp.accountId()).toBe(6);
    const button: HTMLButtonElement = element().querySelector('[data-cy="importPreview"]')!;
    expect(button.disabled).toBe(true);
  });

  it('should render statuses, per-row errors and counters, and disable confirm while a row is INVALID', () => {
    selectFileAndPreview(previewWithInvalid);

    expect(comp.step()).toBe(2);
    const statuses = Array.from(element().querySelectorAll('[data-cy="importRowStatus"]')).map(e => e.textContent.trim());
    expect(statuses).toEqual(['VALID', 'DUPLICATE', 'INVALID']);
    const errors = Array.from(element().querySelectorAll('[data-cy="importRowErrors"]')).map(e => e.textContent.trim());
    expect(errors[1]).toBe('Duplicate of an existing operation');
    expect(errors[2]).toBe('Amount has more than 2 decimals; Unknown label "Restaurants"');
    expect(element().querySelector('[data-cy="importInvalidCount"]')?.textContent).toContain('1');
    expect(element().querySelector('[data-cy="importInvalidMessage"]')).not.toBeNull();

    const confirm: HTMLButtonElement = element().querySelector('[data-cy="importConfirm"]')!;
    expect(comp.canConfirm()).toBe(false);
    expect(confirm.disabled).toBe(true);
    comp.confirm();
    httpMock.expectNone(r => r.url.endsWith('operations/import/confirm'));
  });

  it('should include duplicates in the projected balance only when toggled', () => {
    selectFileAndPreview(previewWithoutInvalid);

    expect(comp.projectedBalance()).toBe(981.5);
    expect(comp.rowsToImport().map(r => r.line)).toEqual([2]);
    comp.includeDuplicates.set(true);
    expect(comp.projectedBalance()).toBe(935.75);
    expect(comp.rowsToImport().map(r => r.line)).toEqual([2, 3]);
  });

  it('should confirm with only the non-invalid rows and show the result', () => {
    selectFileAndPreview(previewWithoutInvalid);
    expect(comp.canConfirm()).toBe(true);

    comp.confirm();

    const req = httpMock.expectOne(r => r.url.endsWith('bank-accounts/6/operations/import/confirm'));
    expect(req.request.body).toEqual({
      rows: [
        { date: '2026-11-29', description: 'Pharmacy', amount: -18.5, labels: ['Health'] },
        { date: '2026-11-14', description: 'Lidl', amount: -45.75, labels: ['Groceries'] },
      ],
      includeDuplicates: false,
    });
    req.flush({ imported: 1, skippedDuplicates: 1, newBalance: 981.5 }, { status: 201, statusText: 'Created' });
    fixture.detectChanges();

    expect(comp.step()).toBe(3);
    expect(element().querySelector('[data-cy="importResult"]')).not.toBeNull();
    expect(comp.result()?.imported).toBe(1);

    comp.restart();
    expect(comp.step()).toBe(1);
    expect(comp.file()).toBeNull();
  });

  it('should show the translated server error when the file is rejected', () => {
    const translate = TestBed.inject(TranslateService);
    translate.setTranslation('en', { error: { csvinvalid: 'The CSV file is invalid.' } });
    translate.use('en');
    httpMock.expectOne(req => req.url.endsWith('api/bank-accounts')).flush([{ id: 6 }]);
    comp.onFileChange({ target: { files: [new File(['x'], 'bad.csv')] } } as unknown as Event);

    comp.doPreview();
    httpMock
      .expectOne(r => r.url.endsWith('operations/import/preview'))
      .flush({ message: 'error.csvinvalid', detail: 'Missing header' }, { status: 400, statusText: 'Bad Request' });

    expect(comp.step()).toBe(1);
    expect(comp.errorMessage()).toBe('The CSV file is invalid. Missing header');
  });

  it('should go back to step 1 from the preview', () => {
    selectFileAndPreview(previewWithInvalid);
    comp.back();
    expect(comp.step()).toBe(1);
  });
});
