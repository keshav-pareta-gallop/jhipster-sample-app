import { DecimalPipe } from '@angular/common';
import { Component, effect, inject, input, signal, untracked } from '@angular/core';
import { RouterLink } from '@angular/router';

import { FontAwesomeModule } from '@fortawesome/angular-fontawesome';

import { Alert, AlertError } from 'app/shared/alert';
import { TranslateDirective } from 'app/shared/language';
import { IBudget, IBudgetUsage } from '../budget.model';
import { BudgetService } from '../service/budget.service';
import { BudgetUsageBar } from '../usage-bar/budget-usage-bar';

@Component({
  selector: 'jhi-budget-detail',
  templateUrl: './budget-detail.html',
  imports: [FontAwesomeModule, Alert, AlertError, TranslateDirective, RouterLink, DecimalPipe, BudgetUsageBar],
})
export class BudgetDetail {
  readonly budget = input<IBudget | null>(null);
  readonly usage = signal<IBudgetUsage | null>(null);

  protected readonly budgetService = inject(BudgetService);

  constructor() {
    effect(() => {
      const budget = this.budget();
      untracked(() => {
        this.usage.set(null);
        if (budget) {
          this.budgetService.getUsage(budget.id).subscribe(usage => this.usage.set(usage));
        }
      });
    });
  }

  previousState(): void {
    globalThis.history.back();
  }
}
