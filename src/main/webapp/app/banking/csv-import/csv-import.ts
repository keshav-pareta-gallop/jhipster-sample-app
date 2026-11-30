import { HttpErrorResponse, HttpResponse } from '@angular/common/http';
import { Component, computed, inject, signal } from '@angular/core';
import { DecimalPipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';

import { FontAwesomeModule } from '@fortawesome/angular-fontawesome';
import { TranslateService } from '@ngx-translate/core';
import { finalize, map } from 'rxjs';

import { IBankAccount } from 'app/entities/bank-account/bank-account.model';
import { BankAccountService } from 'app/entities/bank-account/service/bank-account.service';
import { TranslateDirective } from 'app/shared/language';
import { IProblem, currentMonth } from '../banking.model';

import { IImportPreview, IImportResult, IImportRow, ImportRowStatus, SAMPLE_CSV } from './csv-import.model';
import { OperationImportService } from './operation-import.service';

export const MAX_FILE_SIZE = 1024 * 1024;

@Component({
  selector: 'jhi-csv-import',
  templateUrl: './csv-import.html',
  imports: [FormsModule, FontAwesomeModule, TranslateDirective, DecimalPipe, RouterLink],
})
export class CsvImport {
  readonly accounts = signal<IBankAccount[]>([]);
  readonly accountId = signal<number | null>(null);
  readonly file = signal<File | null>(null);
  readonly preview = signal<IImportPreview | null>(null);
  readonly result = signal<IImportResult | null>(null);
  readonly includeDuplicates = signal(false);
  readonly isLoading = signal(false);
  readonly errorMessage = signal<string | null>(null);

  readonly step = computed<1 | 2 | 3>(() => {
    if (this.result()) {
      return 3;
    }
    return this.preview() ? 2 : 1;
  });

  readonly rows = computed<IImportRow[]>(() => this.preview()?.rows ?? []);
  readonly hasInvalidRows = computed(() => this.rows().some(row => row.status === 'INVALID'));
  /** Rows that will actually be saved on confirm. */
  readonly rowsToImport = computed(() =>
    this.rows().filter(row => row.status === 'VALID' || (this.includeDuplicates() && row.status === 'DUPLICATE')),
  );
  readonly canConfirm = computed(() => !this.hasInvalidRows() && this.rowsToImport().length > 0 && !this.isLoading());
  /** Server balance for "duplicates excluded", plus the duplicates when the user chooses to include them. */
  readonly projectedBalance = computed(() => {
    const preview = this.preview();
    if (!preview) {
      return null;
    }
    const duplicates = this.includeDuplicates()
      ? this.rows()
          .filter(row => row.status === 'DUPLICATE')
          .reduce((sum, row) => sum + (row.amount ?? 0), 0)
      : 0;
    return Math.round((preview.resultingBalance + duplicates) * 100) / 100;
  });

  readonly accountName = computed(() => this.accounts().find(a => a.id === this.accountId())?.name ?? '');
  readonly statementMonth = currentMonth();
  readonly maxFileSize = MAX_FILE_SIZE;

  protected readonly importService = inject(OperationImportService);
  protected readonly bankAccountService = inject(BankAccountService);
  protected readonly translateService = inject(TranslateService);
  protected readonly activatedRoute = inject(ActivatedRoute);

  constructor() {
    const preselected = this.activatedRoute.snapshot.queryParamMap.get('account');
    if (preselected) {
      this.accountId.set(+preselected);
    }
    this.bankAccountService
      .query({ size: 1000, sort: ['name,asc'] })
      .pipe(map((res: HttpResponse<IBankAccount[]>) => res.body ?? []))
      .subscribe(accounts => {
        this.accounts.set(accounts);
        if (this.accountId() === null && accounts.length > 0) {
          this.accountId.set(accounts[0].id);
        }
      });
  }

  onFileChange(event: Event): void {
    const input = event.target as HTMLInputElement;
    this.file.set(input.files?.[0] ?? null);
    this.errorMessage.set(null);
  }

  badgeClass(status: ImportRowStatus): string {
    switch (status) {
      case 'VALID':
        return 'bg-success';
      case 'DUPLICATE':
        return 'bg-warning text-dark';
      default:
        return 'bg-danger';
    }
  }

  doPreview(): void {
    const accountId = this.accountId();
    const file = this.file();
    if (accountId === null || !file) {
      return;
    }
    if (file.size > MAX_FILE_SIZE) {
      this.errorMessage.set(this.translateService.instant('banking.import.tooLarge') as string);
      return;
    }
    this.isLoading.set(true);
    this.errorMessage.set(null);
    this.importService
      .preview(accountId, file, false)
      .pipe(finalize(() => this.isLoading.set(false)))
      .subscribe({
        next: preview => {
          this.includeDuplicates.set(false);
          this.preview.set(preview);
        },
        error: (error: HttpErrorResponse) => this.errorMessage.set(this.problemMessage(error)),
      });
  }

  confirm(): void {
    const accountId = this.accountId();
    if (accountId === null || !this.canConfirm()) {
      return;
    }
    this.isLoading.set(true);
    this.errorMessage.set(null);
    this.importService
      .confirm(accountId, this.importService.toConfirmRequest(this.rows(), this.includeDuplicates()))
      .pipe(finalize(() => this.isLoading.set(false)))
      .subscribe({
        next: result => this.result.set(result),
        error: (error: HttpErrorResponse) => this.errorMessage.set(this.problemMessage(error)),
      });
  }

  back(): void {
    this.preview.set(null);
    this.errorMessage.set(null);
  }

  restart(): void {
    this.preview.set(null);
    this.result.set(null);
    this.file.set(null);
    this.includeDuplicates.set(false);
    this.errorMessage.set(null);
  }

  downloadSample(): void {
    const url = URL.createObjectURL(new Blob([SAMPLE_CSV], { type: 'text/csv;charset=utf-8' }));
    const link = document.createElement('a');
    link.href = url;
    link.download = 'operations-sample.csv';
    document.body.appendChild(link);
    link.click();
    link.remove();
    URL.revokeObjectURL(url);
  }

  /** Translated problem `message` key plus the server detail (e.g. "Row 3: …"). */
  protected problemMessage(error: HttpErrorResponse): string {
    if (error.status === 413) {
      return this.translateService.instant('banking.import.tooLarge') as string;
    }
    const problem = (typeof error.error === 'object' && error.error !== null ? error.error : {}) as IProblem;
    const key = problem.message;
    const translated = key ? (this.translateService.instant(key) as string) : undefined;
    const base = translated && translated !== key ? translated : undefined;
    if (base && problem.detail && problem.detail !== base) {
      return `${base} ${problem.detail}`;
    }
    return base ?? problem.detail ?? problem.title ?? error.message;
  }
}
