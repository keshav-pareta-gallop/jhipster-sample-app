import { HttpErrorResponse, HttpResponse } from '@angular/common/http';
import { Component, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { DecimalPipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, ParamMap, Router } from '@angular/router';

import { FontAwesomeModule } from '@fortawesome/angular-fontawesome';
import dayjs from 'dayjs/esm';
import { map } from 'rxjs';

import { IBankAccount } from 'app/entities/bank-account/bank-account.model';
import { BankAccountService } from 'app/entities/bank-account/service/bank-account.service';
import { AlertError } from 'app/shared/alert';
import { TranslateDirective } from 'app/shared/language';
import { IOperationSummary, currentMonth, shiftMonth } from '../banking.model';

import { ILabelTotal, IStatement } from './statement.model';
import { StatementService } from './statement.service';

const MONTH_PATTERN = /^\d{4}-(0[1-9]|1[0-2])$/;

@Component({
  selector: 'jhi-statement',
  templateUrl: './statement.html',
  imports: [FormsModule, FontAwesomeModule, TranslateDirective, AlertError, DecimalPipe],
})
export class Statement {
  readonly accounts = signal<IBankAccount[]>([]);
  readonly accountId = signal<number | null>(null);
  readonly month = signal<string>(currentMonth());
  readonly statement = signal<IStatement | null>(null);
  readonly isLoading = signal(false);
  readonly isExporting = signal(false);

  /** Label rows sorted from the biggest debit to the biggest credit, with the bar width relative to the largest |net|. */
  readonly labelRows = computed(() => {
    const totals: ILabelTotal[] = this.statement()?.labelTotals ?? [];
    const max = Math.max(1, ...totals.map(t => Math.abs(t.net)));
    return [...totals].sort((a, b) => a.net - b.net).map(t => ({ ...t, width: (Math.abs(t.net) / max) * 100 }));
  });

  readonly operations = computed(() =>
    [...(this.statement()?.operations ?? [])].sort((a, b) => (a.date ?? '').localeCompare(b.date ?? '') || a.id - b.id),
  );

  protected readonly statementService = inject(StatementService);
  protected readonly bankAccountService = inject(BankAccountService);
  protected readonly activatedRoute = inject(ActivatedRoute);
  protected readonly router = inject(Router);

  constructor() {
    this.bankAccountService
      .query({ size: 1000, sort: ['name,asc'] })
      .pipe(map((res: HttpResponse<IBankAccount[]>) => res.body ?? []))
      .subscribe(accounts => {
        this.accounts.set(accounts);
        if (this.accountId() === null && accounts.length > 0) {
          this.navigate(accounts[0].id, this.month(), true);
        }
      });
    this.activatedRoute.queryParamMap.pipe(takeUntilDestroyed()).subscribe(params => this.fromRoute(params));
  }

  selectAccount(accountId: number | null): void {
    this.navigate(accountId, this.month());
  }

  selectMonth(month: string): void {
    if (MONTH_PATTERN.test(month)) {
      this.navigate(this.accountId(), month);
    }
  }

  previousMonth(): void {
    this.navigate(this.accountId(), shiftMonth(this.month(), -1));
  }

  nextMonth(): void {
    this.navigate(this.accountId(), shiftMonth(this.month(), 1));
  }

  load(): void {
    const accountId = this.accountId();
    if (accountId === null) {
      this.statement.set(null);
      return;
    }
    this.isLoading.set(true);
    this.statementService.getStatement(accountId, this.month()).subscribe({
      next: statement => {
        this.statement.set(statement);
        this.isLoading.set(false);
      },
      error: () => {
        this.statement.set(null);
        this.isLoading.set(false);
      },
    });
  }

  exportCsv(): void {
    const accountId = this.accountId();
    if (accountId === null) {
      return;
    }
    const month = this.month();
    this.isExporting.set(true);
    this.statementService.downloadCsv(accountId, month).subscribe({
      next: response => {
        this.isExporting.set(false);
        this.saveFile(response.body ?? new Blob([], { type: 'text/csv' }), this.statementService.fileName(response, accountId, month));
      },
      error: (_: HttpErrorResponse) => this.isExporting.set(false),
    });
  }

  /** Day of the operation (`YYYY-MM-DD`, browser time zone), same format as the CSV export. */
  day(operation: IOperationSummary): string {
    return operation.date ? dayjs(operation.date).format('YYYY-MM-DD') : (operation.occurrenceDate ?? '');
  }

  source(operation: IOperationSummary): 'recurring' | 'transfer' | null {
    if (operation.recurringOperation) {
      return 'recurring';
    }
    return operation.transferRef ? 'transfer' : null;
  }

  protected saveFile(blob: Blob, fileName: string): void {
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = fileName;
    document.body.appendChild(link);
    link.click();
    link.remove();
    URL.revokeObjectURL(url);
  }

  protected fromRoute(params: ParamMap): void {
    const account = params.get('account');
    const month = params.get('month');
    this.accountId.set(account ? +account : null);
    this.month.set(month && MONTH_PATTERN.test(month) ? month : currentMonth());
    this.load();
  }

  protected navigate(accountId: number | null, month: string, replaceUrl = false): void {
    this.router.navigate([], {
      relativeTo: this.activatedRoute,
      queryParams: { account: accountId, month },
      replaceUrl,
    });
  }
}
