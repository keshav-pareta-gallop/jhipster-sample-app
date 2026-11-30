import { DecimalPipe } from '@angular/common';
import { HttpResponse } from '@angular/common/http';
import { Component, DestroyRef, OnInit, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router } from '@angular/router';

import { FontAwesomeModule } from '@fortawesome/angular-fontawesome';
import { combineLatest, finalize, map } from 'rxjs';

import { IBankAccount } from 'app/entities/bank-account/bank-account.model';
import { BankAccountService } from 'app/entities/bank-account/service/bank-account.service';
import { AlertError } from 'app/shared/alert';
import { TranslateDirective } from 'app/shared/language';
import { StatementService } from './service/statement.service';
import { ILabelTotal, IStatement, IStatementOperation } from './statement.model';

const MONTH_PATTERN = /^\d{4}-(0[1-9]|1[0-2])$/;

/**
 * The current month in UTC, YYYY-MM (statements are cut in UTC).
 */
export const currentMonth = (): string => new Date().toISOString().slice(0, 7);

/**
 * The month {@code delta} months after {@code month} (YYYY-MM).
 */
export const shiftMonth = (month: string, delta: number): string => {
  const [year, monthNumber] = month.split('-').map(Number);
  return new Date(Date.UTC(year, monthNumber - 1 + delta, 1)).toISOString().slice(0, 7);
};

export interface StatementRow {
  operation: IStatementOperation;
  balance: number;
}

@Component({
  selector: 'jhi-statement',
  templateUrl: './statement.html',
  imports: [FontAwesomeModule, AlertError, TranslateDirective, DecimalPipe],
})
export class Statement implements OnInit {
  readonly accounts = signal<IBankAccount[]>([]);
  readonly accountsLoaded = signal(false);
  readonly accountId = signal<number | null>(null);
  readonly month = signal(currentMonth());
  readonly statement = signal<IStatement | null>(null);
  readonly isLoading = signal(false);
  readonly isExporting = signal(false);

  /** The month's operations with the balance after each of them, starting from the opening balance. */
  readonly rows = computed<StatementRow[]>(() => {
    const statement = this.statement();
    if (!statement) {
      return [];
    }
    let balance = statement.openingBalance;
    return statement.operations.map(operation => {
      balance = Math.round((balance + operation.amount) * 100) / 100;
      return { operation, balance };
    });
  });

  protected readonly statementService = inject(StatementService);
  protected readonly bankAccountService = inject(BankAccountService);
  protected readonly activatedRoute = inject(ActivatedRoute);
  protected readonly router = inject(Router);
  protected readonly destroyRef = inject(DestroyRef);

  ngOnInit(): void {
    combineLatest([this.activatedRoute.paramMap, this.activatedRoute.queryParamMap])
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(([params, queryParams]) => {
        const id = params.get('id');
        const month = queryParams.get('month');
        this.accountId.set(id ? Number(id) : null);
        this.month.set(month && MONTH_PATTERN.test(month) ? month : currentMonth());
        this.load();
      });

    this.bankAccountService
      .query()
      .pipe(map((res: HttpResponse<IBankAccount[]>) => res.body ?? []))
      .subscribe(accounts => {
        this.accounts.set(accounts);
        this.accountsLoaded.set(true);
        if (this.accountId() === null && accounts.length > 0) {
          // /statement without an account: show the first one
          this.selectAccount(accounts[0].id, true);
        }
      });
  }

  selectAccount(accountId: number | string, replaceUrl = false): void {
    this.router.navigate(['/bank-account', Number(accountId), 'statement'], { queryParams: { month: this.month() }, replaceUrl });
  }

  changeMonth(month: string): void {
    if (MONTH_PATTERN.test(month)) {
      this.navigateToMonth(month);
    }
  }

  previousMonth(): void {
    this.navigateToMonth(shiftMonth(this.month(), -1));
  }

  nextMonth(): void {
    this.navigateToMonth(shiftMonth(this.month(), 1));
  }

  /**
   * Share of the month's debits taken by a label, in percent (0 for labels without debits).
   */
  debitShare(total: ILabelTotal): number {
    const totalDebits = Math.abs(this.statement()?.totalDebits ?? 0);
    return totalDebits > 0 ? Math.round((Math.abs(total.debits) / totalDebits) * 100) : 0;
  }

  /**
   * The UTC day of an operation, YYYY-MM-DD.
   */
  day(operation: IStatementOperation): string {
    return operation.date.slice(0, 10);
  }

  labelNames(operation: IStatementOperation): string {
    return (operation.labels ?? []).map(label => label.label).join(', ');
  }

  exportCsv(): void {
    const accountId = this.accountId();
    if (accountId === null) {
      return;
    }
    this.isExporting.set(true);
    this.statementService
      .export(accountId, this.month())
      .pipe(finalize(() => this.isExporting.set(false)))
      .subscribe(response => {
        const filename = this.filenameOf(response) ?? `statement-${accountId}-${this.month()}.csv`;
        const url = URL.createObjectURL(response.body!);
        const link = document.createElement('a');
        link.href = url;
        link.download = filename;
        link.click();
        URL.revokeObjectURL(url);
      });
  }

  protected load(): void {
    const accountId = this.accountId();
    if (accountId === null) {
      this.statement.set(null);
      return;
    }
    this.isLoading.set(true);
    this.statementService
      .find(accountId, this.month())
      .pipe(finalize(() => this.isLoading.set(false)))
      .subscribe({
        next: statement => this.statement.set(statement),
        error: () => this.statement.set(null),
      });
  }

  protected navigateToMonth(month: string): void {
    this.router.navigate([], { relativeTo: this.activatedRoute, queryParams: { month }, queryParamsHandling: 'merge' });
  }

  private filenameOf(response: HttpResponse<Blob>): string | null {
    const disposition = response.headers.get('Content-Disposition') ?? '';
    const match = /filename="?([^";]+)"?/.exec(disposition);
    return match ? match[1] : null;
  }
}
