import { HttpResponse } from '@angular/common/http';
import { Component, OnInit, inject, signal } from '@angular/core';
import { ReactiveFormsModule } from '@angular/forms';
import { ActivatedRoute } from '@angular/router';

import { FontAwesomeModule } from '@fortawesome/angular-fontawesome';
import { Observable, finalize, map } from 'rxjs';

import { ILabel } from 'app/entities/label/label.model';
import { LabelService } from 'app/entities/label/service/label.service';
import { AlertError } from 'app/shared/alert';
import { TranslateDirective } from 'app/shared/language';
import { IBudget } from '../budget.model';
import { BudgetService } from '../service/budget.service';

import { BUDGET_LIMIT_MIN, BudgetFormGroup, BudgetFormService } from './budget-form.service';

@Component({
  selector: 'jhi-budget-update',
  templateUrl: './budget-update.html',
  imports: [TranslateDirective, FontAwesomeModule, AlertError, ReactiveFormsModule],
})
export class BudgetUpdate implements OnInit {
  readonly isSaving = signal(false);
  readonly limitMin = BUDGET_LIMIT_MIN;
  budget: IBudget | null = null;

  labelsSharedCollection = signal<Pick<ILabel, 'id' | 'label'>[]>([]);

  protected budgetService = inject(BudgetService);
  protected budgetFormService = inject(BudgetFormService);
  protected labelService = inject(LabelService);
  protected activatedRoute = inject(ActivatedRoute);

  // eslint-disable-next-line @typescript-eslint/member-ordering
  editForm: BudgetFormGroup = this.budgetFormService.createBudgetFormGroup();

  compareLabel = (o1: Pick<ILabel, 'id'> | null, o2: Pick<ILabel, 'id'> | null): boolean => this.labelService.compareLabel(o1, o2);

  ngOnInit(): void {
    this.activatedRoute.data.subscribe(({ budget }) => {
      this.budget = budget;
      if (budget) {
        this.updateForm(budget);
      }

      this.loadRelationshipsOptions();
    });
  }

  previousState(): void {
    globalThis.history.back();
  }

  save(): void {
    this.isSaving.set(true);
    const budget = this.budgetFormService.getBudget(this.editForm);
    if (budget.id === null) {
      this.subscribeToSaveResponse(this.budgetService.create(budget));
    } else {
      this.subscribeToSaveResponse(this.budgetService.update(budget));
    }
  }

  protected subscribeToSaveResponse(result: Observable<IBudget | null>): void {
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

  protected updateForm(budget: IBudget): void {
    this.budget = budget;
    this.budgetFormService.resetForm(this.editForm, budget);

    this.labelsSharedCollection.update(labels => this.labelService.addLabelToCollectionIfMissing(labels, budget.label));
  }

  protected loadRelationshipsOptions(): void {
    this.labelService
      .query()
      .pipe(map((res: HttpResponse<ILabel[]>) => (res.body ?? []).map(({ id, label }) => ({ id, label }))))
      .pipe(map((labels: Pick<ILabel, 'id' | 'label'>[]) => this.labelService.addLabelToCollectionIfMissing(labels, this.budget?.label)))
      .subscribe((labels: Pick<ILabel, 'id' | 'label'>[]) => this.labelsSharedCollection.set(labels));
  }
}
