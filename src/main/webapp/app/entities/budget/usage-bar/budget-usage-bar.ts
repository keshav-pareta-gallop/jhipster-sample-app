import { DecimalPipe } from '@angular/common';
import { Component, computed, input } from '@angular/core';

import { TranslateDirective } from 'app/shared/language';
import { budgetUsageBarClass, budgetUsageBarWidth } from '../budget-usage.util';
import { IBudgetUsage } from '../budget.model';

/**
 * Progress bar for a budget: the bar is capped at 100% wide, its label shows the real percent.
 * Below it: "spent / limit (percent%)" and either the remaining amount or how much the budget is over.
 */
@Component({
  selector: 'jhi-budget-usage-bar',
  templateUrl: './budget-usage-bar.html',
  styleUrl: './budget-usage-bar.scss',
  imports: [DecimalPipe, TranslateDirective],
})
export class BudgetUsageBar {
  readonly usage = input.required<IBudgetUsage>();
  readonly large = input(false);
  readonly showText = input(true);

  readonly barClass = computed(() => budgetUsageBarClass(this.usage().percentUsed));
  readonly barWidth = computed(() => budgetUsageBarWidth(this.usage().percentUsed));
  readonly overspent = computed(() => this.usage().remaining < 0);
}
