import { DecimalPipe } from '@angular/common';
import { HttpResponse } from '@angular/common/http';
import { Component, DestroyRef, OnInit, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';

import { FontAwesomeModule } from '@fortawesome/angular-fontawesome';
import { finalize, map } from 'rxjs';

import { IBankAccount } from 'app/entities/bank-account/bank-account.model';
import { BankAccountService } from 'app/entities/bank-account/service/bank-account.service';
import { AlertError } from 'app/shared/alert';
import { TranslateDirective } from 'app/shared/language';
import { TransferService } from './service/transfer.service';
import { ITransferResult } from './transfer.model';

/** A positive amount with at most 2 decimals. */
const AMOUNT_PATTERN = /^\d+(\.\d{1,2})?$/;

type TransferForm = FormGroup<{
  fromAccountId: FormControl<number | null>;
  toAccountId: FormControl<number | null>;
  amount: FormControl<number | null>;
  description: FormControl<string | null>;
}>;

@Component({
  selector: 'jhi-transfer',
  templateUrl: './transfer.html',
  imports: [ReactiveFormsModule, FontAwesomeModule, AlertError, TranslateDirective, DecimalPipe],
})
export class Transfer implements OnInit {
  readonly accounts = signal<IBankAccount[]>([]);
  readonly isSaving = signal(false);
  readonly result = signal<ITransferResult | null>(null);
  readonly fromAccountId = signal<number | null>(null);

  readonly fromAccount = computed(() => this.accounts().find(account => account.id === this.fromAccountId()) ?? null);
  /** What the source account can still spend: balance + overdraft limit. */
  readonly available = computed(() => {
    const account = this.fromAccount();
    return account ? (account.balance ?? 0) + (account.overdraftLimit ?? 0) : null;
  });

  readonly transferForm: TransferForm = new FormGroup({
    fromAccountId: new FormControl<number | null>(null, { validators: [Validators.required] }),
    toAccountId: new FormControl<number | null>(null, { validators: [Validators.required] }),
    amount: new FormControl<number | null>(null, {
      validators: [Validators.required, Validators.min(0.01), Validators.pattern(AMOUNT_PATTERN)],
    }),
    description: new FormControl<string | null>(null, { validators: [Validators.maxLength(255)] }),
  });

  protected readonly transferService = inject(TransferService);
  protected readonly bankAccountService = inject(BankAccountService);
  protected readonly destroyRef = inject(DestroyRef);

  ngOnInit(): void {
    this.transferForm.controls.fromAccountId.valueChanges.pipe(takeUntilDestroyed(this.destroyRef)).subscribe(fromAccountId => {
      this.fromAccountId.set(fromAccountId);
      if (fromAccountId !== null && this.transferForm.controls.toAccountId.value === fromAccountId) {
        this.transferForm.controls.toAccountId.setValue(null);
      }
    });
    this.loadAccounts();
  }

  /**
   * The selected source account cannot also be the target.
   */
  isTargetDisabled(account: IBankAccount): boolean {
    return account.id === this.fromAccountId();
  }

  accountName(id: number | null | undefined): string {
    return this.accounts().find(account => account.id === id)?.name ?? `#${id}`;
  }

  submit(): void {
    if (this.transferForm.invalid) {
      return;
    }
    const value = this.transferForm.getRawValue();
    this.isSaving.set(true);
    this.result.set(null);
    this.transferService
      .transfer({
        fromAccountId: value.fromAccountId!,
        toAccountId: value.toAccountId!,
        amount: Number(value.amount),
        description: value.description?.trim() ? value.description.trim() : null,
      })
      .pipe(finalize(() => this.isSaving.set(false)))
      .subscribe({
        next: result => {
          this.result.set(result);
          this.loadAccounts();
        },
        // jhi-alert-error shows the translated problem; the form keeps its values
        error: () => this.result.set(null),
      });
  }

  /**
   * Clears the amount and description for another transfer between the same accounts.
   */
  makeAnother(): void {
    this.result.set(null);
    this.transferForm.patchValue({ amount: null, description: null });
    this.transferForm.controls.amount.markAsPristine();
    this.transferForm.controls.amount.markAsUntouched();
  }

  protected loadAccounts(): void {
    this.bankAccountService
      .query()
      .pipe(map((res: HttpResponse<IBankAccount[]>) => res.body ?? []))
      .subscribe(accounts => this.accounts.set(accounts));
  }
}
