/** Usage at or above this percent turns the bar amber. */
export const BUDGET_WARNING_PERCENT = 80;

/** Usage above this percent turns the bar red. */
export const BUDGET_LIMIT_PERCENT = 100;

/**
 * Bootstrap classes for a usage bar: green below 80%, amber from 80% to 100% inclusive, red above 100%.
 */
export function budgetUsageBarClass(percentUsed: number | null | undefined): string {
  const percent = percentUsed ?? 0;
  if (percent > BUDGET_LIMIT_PERCENT) {
    return 'bg-danger';
  }
  if (percent >= BUDGET_WARNING_PERCENT) {
    return 'bg-warning text-dark';
  }
  return 'bg-success';
}

/**
 * Width of a usage bar in percent: the real percent, kept between 0 and 100.
 */
export function budgetUsageBarWidth(percentUsed: number | null | undefined): number {
  return Math.min(Math.max(percentUsed ?? 0, 0), BUDGET_LIMIT_PERCENT);
}
