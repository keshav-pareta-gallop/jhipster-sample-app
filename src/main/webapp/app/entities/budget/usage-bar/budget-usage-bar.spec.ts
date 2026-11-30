import { beforeEach, describe, expect, it } from 'vitest';
import { ComponentFixture, TestBed } from '@angular/core/testing';

import { provideTranslateService } from '@ngx-translate/core';

import { IBudgetUsage } from '../budget.model';

import { BudgetUsageBar } from './budget-usage-bar';

const usageAt = (spent: number, limit: number, percentUsed: number): IBudgetUsage => ({
  budgetId: 1,
  label: 'Groceries',
  month: '2026-11',
  limit,
  spent,
  remaining: limit - spent,
  percentUsed,
});

describe('BudgetUsageBar Component', () => {
  let fixture: ComponentFixture<BudgetUsageBar>;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideTranslateService()],
    });
    fixture = TestBed.createComponent(BudgetUsageBar);
  });

  const render = (usage: IBudgetUsage, showText = true): HTMLElement => {
    fixture.componentRef.setInput('usage', usage);
    fixture.componentRef.setInput('showText', showText);
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  };

  it.each([
    [0, 'bg-success'],
    [79.99, 'bg-success'],
    [80, 'bg-warning'],
    [100, 'bg-warning'],
    [100.01, 'bg-danger'],
    [150, 'bg-danger'],
  ])('should render %s%% with %s', (percent, expectedClass) => {
    const element = render(usageAt(percent, 100, percent));

    const bar = element.querySelector<HTMLElement>('[data-cy="budgetUsageBar"]')!;
    expect(bar.classList).toContain('progress-bar');
    expect(bar.classList).toContain(expectedClass);
    for (const other of ['bg-success', 'bg-warning', 'bg-danger'].filter(c => c !== expectedClass)) {
      expect(bar.classList).not.toContain(other);
    }
  });

  it('should expose the real percent for accessibility', () => {
    const element = render(usageAt(85, 100, 85));

    const progress = element.querySelector<HTMLElement>('[data-cy="budgetUsage"]')!;
    expect(progress.getAttribute('role')).toBe('progressbar');
    expect(progress.getAttribute('aria-valuenow')).toBe('85');
    expect(progress.getAttribute('aria-valuemin')).toBe('0');
    expect(progress.getAttribute('aria-valuemax')).toBe('100');
  });

  it('should cap the bar width at 100% but show the real percent', () => {
    const element = render(usageAt(150, 100, 150));

    const bar = element.querySelector<HTMLElement>('[data-cy="budgetUsageBar"]')!;
    expect(bar.style.width).toBe('100%');
    expect(bar.textContent.trim()).toBe('150%');
  });

  it('should size the bar to the percent below 100%', () => {
    const element = render(usageAt(42.5, 100, 42.5));

    const bar = element.querySelector<HTMLElement>('[data-cy="budgetUsageBar"]')!;
    expect(bar.style.width).toBe('42.5%');
    expect(bar.textContent.trim()).toBe('42.5%');
  });

  it('should show spent, limit and what is left', () => {
    const element = render(usageAt(85, 100, 85));

    const text = element.querySelector<HTMLElement>('[data-cy="budgetUsageText"]')!.textContent;
    expect(text).toContain('85.00 / 100.00 (85%)');
    expect(element.querySelector('[data-cy="budgetRemaining"]')!.textContent).toContain('15.00');
    expect(element.querySelector('[data-cy="budgetOverBy"]')).toBeNull();
  });

  it('should show how much an overspent budget is over by', () => {
    const element = render(usageAt(172.9, 150, 115.27));

    const overBy = element.querySelector<HTMLElement>('[data-cy="budgetOverBy"]')!;
    expect(overBy.classList).toContain('text-danger');
    expect(overBy.textContent).toContain('22.90');
    expect(element.querySelector('[data-cy="budgetRemaining"]')).toBeNull();
  });

  it('should hide the text when asked to', () => {
    const element = render(usageAt(85, 100, 85), false);

    expect(element.querySelector('[data-cy="budgetUsage"]')).not.toBeNull();
    expect(element.querySelector('[data-cy="budgetUsageText"]')).toBeNull();
  });
});
