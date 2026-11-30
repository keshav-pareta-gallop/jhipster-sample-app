import { HttpResponse } from '@angular/common/http';
import { Component, OnInit, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { ReactiveFormsModule } from '@angular/forms';
import { ActivatedRoute } from '@angular/router';

import { FontAwesomeModule } from '@fortawesome/angular-fontawesome';
import { TranslatePipe } from '@ngx-translate/core';
import dayjs from 'dayjs/esm';
import { Observable, finalize, map, startWith } from 'rxjs';

import { IBankAccount } from 'app/entities/bank-account/bank-account.model';
import { BankAccountService } from 'app/entities/bank-account/service/bank-account.service';
import { Frequency } from 'app/entities/enumerations/frequency.model';
import { ILabel } from 'app/entities/label/label.model';
import { LabelService } from 'app/entities/label/service/label.service';
import { AlertError } from 'app/shared/alert';
import { TranslateDirective } from 'app/shared/language';
import { IRecurringOperation } from '../recurring-operation.model';
import { RecurringOperationService } from '../service/recurring-operation.service';

import { RecurringOperationFormGroup, RecurringOperationFormService } from './recurring-operation-form.service';

@Component({
  selector: 'jhi-recurring-operation-update',
  templateUrl: './recurring-operation-update.html',
  imports: [TranslateDirective, TranslatePipe, FontAwesomeModule, AlertError, ReactiveFormsModule],
})
export class RecurringOperationUpdate implements OnInit {
  readonly isSaving = signal(false);
  readonly frequencyValues = Object.keys(Frequency);
  recurringOperation: IRecurringOperation | null = null;

  bankAccountsSharedCollection = signal<IBankAccount[]>([]);
  labelsSharedCollection = signal<ILabel[]>([]);

  protected recurringOperationService = inject(RecurringOperationService);
  protected recurringOperationFormService = inject(RecurringOperationFormService);
  protected bankAccountService = inject(BankAccountService);
  protected labelService = inject(LabelService);
  protected activatedRoute = inject(ActivatedRoute);

  // eslint-disable-next-line @typescript-eslint/member-ordering
  editForm: RecurringOperationFormGroup = this.recurringOperationFormService.createRecurringOperationFormGroup();

  /** Live form value, used to compute the "past occurrences will be posted" warning. */
  // eslint-disable-next-line @typescript-eslint/member-ordering
  readonly formValue = toSignal(this.editForm.valueChanges.pipe(startWith(this.editForm.value)), { initialValue: this.editForm.value });

  compareBankAccount = (o1: IBankAccount | null, o2: IBankAccount | null): boolean => this.bankAccountService.compareBankAccount(o1, o2);

  compareLabel = (o1: ILabel | null, o2: ILabel | null): boolean => this.labelService.compareLabel(o1, o2);

  ngOnInit(): void {
    this.activatedRoute.data.subscribe(({ recurringOperation }) => {
      this.recurringOperation = recurringOperation;
      if (recurringOperation) {
        this.updateForm(recurringOperation);
      }

      this.loadRelationshipsOptions();
    });
  }

  pastOccurrences(): number {
    // Only relevant when creating: on edit the server keeps nextRunDate and does not back-fill.
    if (this.recurringOperation?.id) {
      return 0;
    }
    const value = this.formValue();
    return countPastOccurrences(value.startDate, value.frequency, value.endDate, dayjs());
  }

  previousState(): void {
    globalThis.history.back();
  }

  save(): void {
    this.isSaving.set(true);
    const recurringOperation = this.recurringOperationFormService.getRecurringOperation(this.editForm);
    if (recurringOperation.id === null) {
      this.subscribeToSaveResponse(this.recurringOperationService.create(recurringOperation));
    } else {
      this.subscribeToSaveResponse(this.recurringOperationService.update(recurringOperation));
    }
  }

  protected subscribeToSaveResponse(result: Observable<IRecurringOperation | null>): void {
    result.pipe(finalize(() => this.onSaveFinalize())).subscribe({
      next: () => this.onSaveSuccess(),
      error: () => this.onSaveError(),
    });
  }

  protected onSaveSuccess(): void {
    this.previousState();
  }

  protected onSaveError(): void {
    // Api for inheritance.
  }

  protected onSaveFinalize(): void {
    this.isSaving.set(false);
  }

  protected updateForm(recurringOperation: IRecurringOperation): void {
    this.recurringOperation = recurringOperation;
    this.recurringOperationFormService.resetForm(this.editForm, recurringOperation);

    this.bankAccountsSharedCollection.update(bankAccounts =>
      this.bankAccountService.addBankAccountToCollectionIfMissing<IBankAccount>(bankAccounts, recurringOperation.bankAccount),
    );
    this.labelsSharedCollection.update(labels =>
      this.labelService.addLabelToCollectionIfMissing<ILabel>(labels, ...(recurringOperation.labels ?? [])),
    );
  }

  protected loadRelationshipsOptions(): void {
    this.bankAccountService
      .query()
      .pipe(map((res: HttpResponse<IBankAccount[]>) => res.body ?? []))
      .pipe(
        map((bankAccounts: IBankAccount[]) =>
          this.bankAccountService.addBankAccountToCollectionIfMissing<IBankAccount>(bankAccounts, this.recurringOperation?.bankAccount),
        ),
      )
      .subscribe((bankAccounts: IBankAccount[]) => this.bankAccountsSharedCollection.set(bankAccounts));

    this.labelService
      .query()
      .pipe(map((res: HttpResponse<ILabel[]>) => res.body ?? []))
      .pipe(
        map((labels: ILabel[]) =>
          this.labelService.addLabelToCollectionIfMissing<ILabel>(labels, ...(this.recurringOperation?.labels ?? [])),
        ),
      )
      .subscribe((labels: ILabel[]) => this.labelsSharedCollection.set(labels));
  }
}

/**
 * Counts the occurrences of a schedule that fall on or before `today` (capped by an optional end date).
 * MONTHLY is anchored on the start day and clamped to the month end (Jan 31 -> Feb 28 -> Mar 31), like the server.
 */
export function countPastOccurrences(
  startDate: string | null | undefined,
  frequency: string | null | undefined,
  endDate: string | null | undefined,
  today: dayjs.Dayjs,
): number {
  if (!startDate || !frequency) {
    return 0;
  }
  const start = dayjs(startDate);
  if (!start.isValid()) {
    return 0;
  }
  let limit = today.startOf('day');
  // The warning is about a start date in the past; a schedule starting today or later back-fills nothing.
  if (!start.isBefore(limit)) {
    return 0;
  }
  if (endDate) {
    const end = dayjs(endDate);
    if (end.isValid() && end.isBefore(limit)) {
      limit = end;
    }
  }
  if (start.isAfter(limit)) {
    return 0;
  }
  if (frequency === 'DAILY') {
    return limit.diff(start, 'day') + 1;
  }
  if (frequency === 'WEEKLY') {
    return Math.floor(limit.diff(start, 'day') / 7) + 1;
  }
  let count = 0;
  for (let i = 0; ; i++) {
    const base = start.startOf('month').add(i, 'month');
    const occurrence = base.date(Math.min(start.date(), base.daysInMonth()));
    if (occurrence.isAfter(limit)) {
      return count;
    }
    count++;
  }
}
