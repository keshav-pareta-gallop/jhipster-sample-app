import { HttpErrorResponse, HttpResponse } from '@angular/common/http';
import { Component, computed, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { DecimalPipe } from '@angular/common';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';

import { FontAwesomeModule } from '@fortawesome/angular-fontawesome';
import { TranslateService } from '@ngx-translate/core';
import { finalize, map, startWith } from 'rxjs';

import { IBankAccount } from 'app/entities/bank-account/bank-account.model';
import { BankAccountService } from 'app/entities/bank-account/service/bank-account.service';
import { TranslateDirective } from 'app/shared/language';
import { IProblem } from '../banking.model';

import { ITransferResult } from './transfer.model';
import { TransferService } from './transfer.service';

/** Positive amount with at most 2 decimals (mirrors server `error.invalidamount`). */
export const POSITIVE_AMOUNT_PATTERN = /^\d+(\.\d{1,2})?$/;

export interface TransferError {
  message: string;
  detail?: string;
}

export interface TransferSuccess {
  result: ITransferResult;
  amount: number;
  from: IBankAccount;
  to: IBankAccount;
}

@Component({
  selector: 'jhi-transfer',
  templateUrl: './transfer.html',
  imports: [ReactiveFormsModule, FontAwesomeModule, TranslateDirective, DecimalPipe],
})
export class Transfer {
  readonly accounts = signal<IBankAccount[]>([]);
  readonly isSaving = signal(false);
  readonly success = signal<TransferSuccess | null>(null);
  readonly error = signal<TransferError | null>(null);

  readonly form = new FormGroup({
    fromAccountId: new FormControl<number | null>(null, { validators: [Validators.required] }),
    toAccountId: new FormControl<number | null>(null, { validators: [Validators.required] }),
    amount: new FormControl<number | null>(null, {
      validators: [Validators.required, Validators.min(0.01), Validators.pattern(POSITIVE_AMOUNT_PATTERN)],
    }),
    description: new FormControl<string | null>(null, { validators: [Validators.maxLength(255)] }),
  });

  protected readonly transferService = inject(TransferService);
  protected readonly bankAccountService = inject(BankAccountService);
  protected readonly translateService = inject(TranslateService);

  // eslint-disable-next-line @typescript-eslint/member-ordering
  readonly fromAccountId = toSignal(this.form.controls.fromAccountId.valueChanges.pipe(startWith(this.form.controls.fromAccountId.value)), {
    initialValue: null,
  });
  // eslint-disable-next-line @typescript-eslint/member-ordering
  readonly fromAccount = computed(() => this.accounts().find(a => a.id === this.fromAccountId()) ?? null);
  /** The "To" list never offers the selected "From" account. */
  // eslint-disable-next-line @typescript-eslint/member-ordering
  readonly toAccounts = computed(() => this.accounts().filter(a => a.id !== this.fromAccountId()));

  constructor() {
    this.form.controls.fromAccountId.valueChanges.subscribe(fromId => {
      if (fromId !== null && this.form.controls.toAccountId.value === fromId) {
        this.form.controls.toAccountId.setValue(null);
      }
    });
    this.loadAccounts();
  }

  available(account: IBankAccount | null): number {
    return (account?.balance ?? 0) + (account?.overdraftLimit ?? 0);
  }

  loadAccounts(): void {
    this.bankAccountService
      .query({ size: 1000, sort: ['name,asc'] })
      .pipe(map((res: HttpResponse<IBankAccount[]>) => res.body ?? []))
      .subscribe(accounts => {
        this.accounts.set(accounts);
        if (this.form.controls.fromAccountId.value === null && accounts.length > 0) {
          this.form.controls.fromAccountId.setValue(accounts[0].id);
        }
      });
  }

  submit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const { fromAccountId, toAccountId, amount, description } = this.form.getRawValue();
    const from = this.accounts().find(a => a.id === fromAccountId)!;
    const to = this.accounts().find(a => a.id === toAccountId)!;
    this.isSaving.set(true);
    this.success.set(null);
    this.error.set(null);
    this.transferService
      .transfer({ fromAccountId: fromAccountId!, toAccountId: toAccountId!, amount: Number(amount), description: description ?? null })
      .pipe(finalize(() => this.isSaving.set(false)))
      .subscribe({
        next: result => {
          this.success.set({ result, amount: Number(amount), from, to });
          this.form.reset({ fromAccountId, toAccountId: null, amount: null, description: null });
          this.loadAccounts();
        },
        error: (error: HttpErrorResponse) => this.error.set(this.toTransferError(error)),
      });
  }

  /** Translated problem `message` key as the headline; the server detail (with the amounts) underneath. */
  protected toTransferError(error: HttpErrorResponse): TransferError {
    const problem = (typeof error.error === 'object' && error.error !== null ? error.error : {}) as IProblem;
    const key = problem.message;
    const translated = key ? (this.translateService.instant(key) as string) : undefined;
    if (translated && translated !== key) {
      return { message: translated, detail: problem.detail && problem.detail !== translated ? problem.detail : undefined };
    }
    return { message: problem.detail ?? problem.title ?? error.message };
  }
}
