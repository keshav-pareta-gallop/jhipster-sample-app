import { HttpResponse } from '@angular/common/http';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { ActivatedRoute } from '@angular/router';

import { FontAwesomeModule } from '@fortawesome/angular-fontawesome';
import { finalize, map } from 'rxjs';

import { IBankAccount } from 'app/entities/bank-account/bank-account.model';
import { BankAccountService } from 'app/entities/bank-account/service/bank-account.service';
import { AlertError } from 'app/shared/alert';
import { TranslateDirective } from 'app/shared/language';
import { IMPORT_TEMPLATE, IImportPreview, IImportResult, IImportRow, ImportRowStatus } from './operation-import.model';
import { OperationImportService } from './service/operation-import.service';

export type ImportStep = 1 | 2 | 3;
export type ImportFilter = 'ALL' | ImportRowStatus;

@Component({
  selector: 'jhi-operation-import',
  templateUrl: './operation-import.html',
  imports: [FontAwesomeModule, AlertError, TranslateDirective],
})
export class OperationImport implements OnInit {
  readonly accounts = signal<IBankAccount[]>([]);
  readonly accountId = signal<number | null>(null);
  readonly file = signal<File | null>(null);
  readonly step = signal<ImportStep>(1);
  readonly preview = signal<IImportPreview | null>(null);
  readonly filter = signal<ImportFilter>('ALL');
  readonly includeDuplicates = signal(false);
  readonly isLoading = signal(false);
  readonly result = signal<IImportResult | null>(null);

  readonly filteredRows = computed<IImportRow[]>(() => {
    const rows = this.preview()?.rows ?? [];
    const filter = this.filter();
    return filter === 'ALL' ? rows : rows.filter(row => row.status === filter);
  });

  /** Rows the confirmation will import: the valid ones, plus the duplicates when included. Error rows never are. */
  readonly importCount = computed(() => {
    const preview = this.preview();
    if (!preview) {
      return 0;
    }
    return preview.validCount + (this.includeDuplicates() ? preview.duplicateCount : 0);
  });

  readonly templateHref = `data:text/csv;charset=utf-8,${encodeURIComponent(IMPORT_TEMPLATE)}`;

  protected readonly operationImportService = inject(OperationImportService);
  protected readonly bankAccountService = inject(BankAccountService);
  protected readonly activatedRoute = inject(ActivatedRoute);

  ngOnInit(): void {
    const requested = Number(this.activatedRoute.snapshot.queryParamMap.get('accountId'));
    this.bankAccountService
      .query()
      .pipe(map((res: HttpResponse<IBankAccount[]>) => res.body ?? []))
      .subscribe(accounts => {
        this.accounts.set(accounts);
        const preselected = accounts.find(account => account.id === requested) ?? accounts.at(0);
        this.accountId.set(preselected?.id ?? null);
      });
  }

  selectAccount(accountId: string | number): void {
    this.accountId.set(Number(accountId));
  }

  selectFile(event: Event): void {
    const input = event.target as HTMLInputElement;
    this.file.set(input.files?.item(0) ?? null);
  }

  runPreview(): void {
    const accountId = this.accountId();
    const file = this.file();
    if (accountId === null || file === null) {
      return;
    }
    this.isLoading.set(true);
    this.operationImportService
      .preview(accountId, file)
      .pipe(finalize(() => this.isLoading.set(false)))
      .subscribe({
        next: preview => {
          this.preview.set(preview);
          this.filter.set('ALL');
          this.includeDuplicates.set(false);
          this.step.set(2);
        },
        // jhi-alert-error shows the problem; the wizard stays on the upload step
        error: () => this.step.set(1),
      });
  }

  confirm(): void {
    const accountId = this.accountId();
    const preview = this.preview();
    if (accountId === null || !preview || this.importCount() === 0) {
      return;
    }
    // error rows are never sent: the server would reject the whole import
    const rows = preview.rows
      .filter(row => row.status !== 'ERROR')
      .map(row => ({ line: row.line, date: row.date, description: row.description, amount: row.amount, labels: row.labels }));
    this.isLoading.set(true);
    this.operationImportService
      .confirm(accountId, { rows, includeDuplicates: this.includeDuplicates() })
      .pipe(finalize(() => this.isLoading.set(false)))
      .subscribe({
        next: result => {
          this.result.set(result);
          this.step.set(3);
        },
        // jhi-alert-error shows the problem (e.g. the row that breaches the overdraft); nothing was imported
        error: () => this.step.set(2),
      });
  }

  back(): void {
    this.step.set(1);
  }

  restart(): void {
    this.preview.set(null);
    this.result.set(null);
    this.file.set(null);
    this.step.set(1);
  }

  statusBadge(status: ImportRowStatus): string {
    switch (status) {
      case 'VALID':
        return 'bg-success';
      case 'DUPLICATE':
        return 'bg-warning text-dark';
      default:
        return 'bg-danger';
    }
  }

  /**
   * The field errors of a row, e.g. "date: required · amount: use '.' as the decimal separator".
   */
  errorText(row: IImportRow): string {
    return row.errors.map(error => `${error.field}: ${error.message}`).join(' · ');
  }

  amountValue(row: IImportRow): number {
    return Number(row.amount);
  }
}
