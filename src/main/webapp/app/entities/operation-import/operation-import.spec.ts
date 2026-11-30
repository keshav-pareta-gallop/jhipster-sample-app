import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap } from '@angular/router';

import { FaIconLibrary } from '@fortawesome/angular-fontawesome';
import { faArrowLeft, faUpload } from '@fortawesome/free-solid-svg-icons';
import { provideTranslateService } from '@ngx-translate/core';

import { IImportPreview } from './operation-import.model';
import { OperationImport } from './operation-import';

const preview: IImportPreview = {
  rows: [
    { line: 2, date: '2026-11-02', description: 'Bakery', amount: '-6.40', labels: 'groceries', status: 'VALID', errors: [] },
    {
      line: 3,
      date: '2026-11-03',
      description: 'Rent',
      amount: '-950.00',
      labels: '',
      status: 'DUPLICATE',
      errors: [],
      duplicateOfOperationId: 12,
    },
    {
      line: 4,
      date: '2026-11-02',
      description: 'Bakery',
      amount: '-6.40',
      labels: '',
      status: 'DUPLICATE',
      errors: [],
      duplicateOfLine: 2,
    },
    {
      line: 5,
      date: '2026-13-01',
      description: 'Bad',
      amount: '1,5',
      labels: 'nope',
      status: 'ERROR',
      errors: [
        { field: 'date', message: 'invalid date' },
        { field: 'amount', message: "use '.' as the decimal separator" },
      ],
    },
    { line: 6, date: '2026-11-05', description: 'Refund', amount: '19.99', labels: '', status: 'VALID', errors: [] },
  ],
  validCount: 2,
  duplicateCount: 2,
  errorCount: 1,
};

describe('OperationImport Component', () => {
  let fixture: ComponentFixture<OperationImport>;
  let comp: OperationImport;
  let httpMock: HttpTestingController;

  const element = (dataCy: string): HTMLElement | null =>
    (fixture.nativeElement as HTMLElement).querySelector<HTMLElement>(`[data-cy="${dataCy}"]`);
  const elements = (dataCy: string): HTMLElement[] => Array.from(fixture.nativeElement.querySelectorAll(`[data-cy="${dataCy}"]`));

  const start = (queryParams: Record<string, string>): void => {
    TestBed.configureTestingModule({
      providers: [
        provideTranslateService(),
        provideHttpClientTesting(),
        { provide: ActivatedRoute, useValue: { snapshot: { queryParamMap: convertToParamMap(queryParams) } } },
      ],
    });
    TestBed.inject(FaIconLibrary).addIcons(faUpload, faArrowLeft);
    httpMock = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(OperationImport);
    comp = fixture.componentInstance;
    fixture.detectChanges();
    httpMock.expectOne({ method: 'GET', url: 'api/bank-accounts' }).flush([
      { id: 1, name: 'Main checking' },
      { id: 2, name: 'Savings' },
    ]);
    fixture.detectChanges();
  };

  const toPreview = (): void => {
    comp.file.set(new File(['date,description,amount,labels\n'], 'ops.csv', { type: 'text/csv' }));
    comp.runPreview();
    httpMock.expectOne({ method: 'POST', url: `api/bank-accounts/${comp.accountId()}/operations/import/preview` }).flush(preview);
    fixture.detectChanges();
  };

  afterEach(() => {
    httpMock.verify();
  });

  it('should preselect the account of the query param', () => {
    start({ accountId: '2' });

    expect(comp.accountId()).toBe(2);
  });

  it('should default to the first account and disable Preview until a file is chosen', () => {
    start({});

    expect(comp.accountId()).toBe(1);
    expect((element('importPreview') as HTMLButtonElement).disabled).toBe(true);
    comp.file.set(new File(['x'], 'ops.csv'));
    fixture.detectChanges();
    expect((element('importPreview') as HTMLButtonElement).disabled).toBe(false);
    expect(element('importTemplate')!.getAttribute('href')).toContain(encodeURIComponent('date,description,amount,labels'));
  });

  it('should show the preview with status badges, counts and field errors', () => {
    start({ accountId: '1' });
    toPreview();

    expect(comp.step()).toBe(2);
    expect(elements('importRow')).toHaveLength(5);
    const badges = elements('importRowStatus');
    expect(badges[0].className).toContain('bg-success');
    expect(badges[1].className).toContain('bg-warning');
    expect(badges[3].className).toContain('bg-danger');
    expect(element('importValidCount')!.textContent).toBe('2');
    expect(element('importDuplicateCount')!.textContent).toBe('2');
    expect(element('importErrorCount')!.textContent).toBe('1');
    expect(elements('importRowIssues')[3].textContent).toContain('date: invalid date');
    expect(elements('importRowIssues')[3].textContent).toContain("amount: use '.' as the decimal separator");
  });

  it('should filter rows by status', () => {
    start({ accountId: '1' });
    toPreview();

    element('importFilterDuplicates')!.click();
    fixture.detectChanges();
    expect(elements('importRow').map(row => row.getAttribute('data-status'))).toEqual(['DUPLICATE', 'DUPLICATE']);

    element('importFilterErrors')!.click();
    fixture.detectChanges();
    expect(elements('importRow')).toHaveLength(1);

    element('importFilterAll')!.click();
    fixture.detectChanges();
    expect(elements('importRow')).toHaveLength(5);
  });

  it('should count duplicates only when they are included', () => {
    start({ accountId: '1' });
    toPreview();

    expect(comp.importCount()).toBe(2);
    const toggle = element('importIncludeDuplicates') as HTMLInputElement;
    toggle.checked = true;
    toggle.dispatchEvent(new Event('change'));
    fixture.detectChanges();

    expect(comp.importCount()).toBe(4);
    expect(comp.includeDuplicates()).toBe(true);
  });

  it('should disable Confirm when no row would be imported', () => {
    start({ accountId: '1' });
    comp.file.set(new File(['x'], 'ops.csv'));
    comp.runPreview();
    httpMock
      .expectOne(r => r.url.endsWith('/import/preview'))
      .flush({
        rows: [preview.rows[1], preview.rows[3]],
        validCount: 0,
        duplicateCount: 1,
        errorCount: 1,
      });
    fixture.detectChanges();

    const confirm = element('importConfirm') as HTMLButtonElement;
    expect(confirm.disabled).toBe(true);
    comp.confirm();
    httpMock.expectNone(r => r.url.endsWith('/import/confirm'));

    comp.includeDuplicates.set(true);
    fixture.detectChanges();
    expect(confirm.disabled).toBe(false);
  });

  it('should confirm the non-error rows and show the Done step', () => {
    start({ accountId: '1' });
    toPreview();

    comp.confirm();
    const req = httpMock.expectOne({ method: 'POST', url: 'api/bank-accounts/1/operations/import/confirm' });
    expect(req.request.body.includeDuplicates).toBe(false);
    expect(req.request.body.rows.map((row: { line: number }) => row.line)).toEqual([2, 3, 4, 6]);
    expect(req.request.body.rows[0]).toEqual({ line: 2, date: '2026-11-02', description: 'Bakery', amount: '-6.40', labels: 'groceries' });
    req.flush({ imported: 2, skipped: 2 }, { status: 201, statusText: 'Created' });
    fixture.detectChanges();

    expect(comp.step()).toBe(3);
    expect(element('importImportedCount')!.textContent).toBe('2');

    element('importAgain')!.click();
    fixture.detectChanges();
    expect(comp.step()).toBe(1);
    expect(comp.preview()).toBeNull();
  });

  it('should stay on the preview step when the confirmation fails', () => {
    start({ accountId: '1' });
    toPreview();

    comp.confirm();
    httpMock
      .expectOne(r => r.url.endsWith('/import/confirm'))
      .flush({ message: 'error.insufficientfunds' }, { status: 400, statusText: 'Bad Request' });
    fixture.detectChanges();

    expect(comp.step()).toBe(2);
    expect(comp.isLoading()).toBe(false);
  });
});
