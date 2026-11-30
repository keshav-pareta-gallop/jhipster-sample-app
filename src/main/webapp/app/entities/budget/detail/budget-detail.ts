import { DecimalPipe } from '@angular/common';
import { Component, effect, inject, input, signal } from '@angular/core';
import { RouterLink } from '@angular/router';

import { FontAwesomeModule } from '@fortawesome/angular-fontawesome';

import { Alert, AlertError } from 'app/shared/alert';
import { TranslateDirective } from 'app/shared/language';
import { IBudget, IBudgetUsage, progressClass, progressWidth } from '../budget.model';
import { BudgetService } from '../service/budget.service';

@Component({
  selector: 'jhi-budget-detail',
  templateUrl: './budget-detail.html',
  imports: [FontAwesomeModule, Alert, AlertError, TranslateDirective, RouterLink, DecimalPipe],
})
export class BudgetDetail {
  readonly budget = input<IBudget | null>(null);
  readonly usage = signal<IBudgetUsage | null>(null);

  readonly progressClass = progressClass;
  readonly progressWidth = progressWidth;

  protected readonly budgetService = inject(BudgetService);

  constructor() {
    effect(onCleanup => {
      const budget = this.budget();
      this.usage.set(null);
      if (budget?.id) {
        const subscription = this.budgetService.usage(budget.id).subscribe({
          next: usage => this.usage.set(usage),
          error: () => this.usage.set(null),
        });
        onCleanup(() => subscription.unsubscribe());
      }
    });
  }

  previousState(): void {
    globalThis.history.back();
  }
}
