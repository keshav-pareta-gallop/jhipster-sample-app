import { HttpResponse } from '@angular/common/http';
import { Component, DestroyRef, OnInit, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ReactiveFormsModule } from '@angular/forms';
import { ActivatedRoute } from '@angular/router';

import { FontAwesomeModule } from '@fortawesome/angular-fontawesome';
import { NgbInputDatepicker } from '@ng-bootstrap/ng-bootstrap/datepicker';
import { TranslatePipe } from '@ngx-translate/core';
import { Observable, finalize, map } from 'rxjs';

import { IBankAccount } from 'app/entities/bank-account/bank-account.model';
import { BankAccountService } from 'app/entities/bank-account/service/bank-account.service';
import { Frequency } from 'app/entities/enumerations/frequency.model';
import { ILabel } from 'app/entities/label/label.model';
import { LabelService } from 'app/entities/label/service/label.service';
import { AlertError } from 'app/shared/alert';
import { FormatMediumDatePipe } from 'app/shared/date';
import { TranslateDirective } from 'app/shared/language';
import { IRecurringOperation } from '../recurring-operation.model';
import { RecurringOperationService } from '../service/recurring-operation.service';

import { RecurringOperationFormGroup, RecurringOperationFormService } from './recurring-operation-form.service';

@Component({
  selector: 'jhi-recurring-operation-update',
  templateUrl: './recurring-operation-update.html',
  imports: [
    TranslateDirective,
    TranslatePipe,
    FontAwesomeModule,
    AlertError,
    ReactiveFormsModule,
    NgbInputDatepicker,
    FormatMediumDatePipe,
  ],
})
export class RecurringOperationUpdate implements OnInit {
  readonly isSaving = signal(false);
  recurringOperation: IRecurringOperation | null = null;
  frequencyValues = Object.keys(Frequency);
  /** True when the start date is before today: the next scheduler run will post every missed period. */
  readonly startDateInPast = signal(false);

  bankAccountsSharedCollection = signal<IBankAccount[]>([]);
  labelsSharedCollection = signal<ILabel[]>([]);

  protected recurringOperationService = inject(RecurringOperationService);
  protected recurringOperationFormService = inject(RecurringOperationFormService);
  protected bankAccountService = inject(BankAccountService);
  protected labelService = inject(LabelService);
  protected activatedRoute = inject(ActivatedRoute);
  protected destroyRef = inject(DestroyRef);

  // eslint-disable-next-line @typescript-eslint/member-ordering
  editForm: RecurringOperationFormGroup = this.recurringOperationFormService.createRecurringOperationFormGroup();

  compareBankAccount = (o1: IBankAccount | null, o2: IBankAccount | null): boolean => this.bankAccountService.compareBankAccount(o1, o2);

  compareLabel = (o1: ILabel | null, o2: ILabel | null): boolean => this.labelService.compareLabel(o1, o2);

  ngOnInit(): void {
    this.editForm.controls.startDate.valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => this.startDateInPast.set(this.isStartDateInPast()));
    this.activatedRoute.data.subscribe(({ recurringOperation }) => {
      this.recurringOperation = recurringOperation;
      if (recurringOperation) {
        this.updateForm(recurringOperation);
      }

      this.loadRelationshipsOptions();
    });
  }

  /**
   * A start date in the past makes the next scheduler run post every missed period: the form warns about it.
   */
  isStartDateInPast(): boolean {
    return this.recurringOperationFormService.isStartDateInPast(this.editForm);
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
