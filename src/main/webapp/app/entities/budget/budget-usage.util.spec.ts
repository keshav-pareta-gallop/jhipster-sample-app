import { describe, expect, it } from 'vitest';

import { budgetUsageBarClass, budgetUsageBarWidth } from './budget-usage.util';

describe('Budget usage helpers', () => {
  describe('budgetUsageBarClass', () => {
    it.each([
      [0, 'bg-success'],
      [79.99, 'bg-success'],
      [80, 'bg-warning text-dark'],
      [99.5, 'bg-warning text-dark'],
      [100, 'bg-warning text-dark'],
      [100.01, 'bg-danger'],
      [150, 'bg-danger'],
    ])('should colour %s%% as %s', (percent, expected) => {
      expect(budgetUsageBarClass(percent)).toBe(expected);
    });

    it('should treat a missing percent as 0', () => {
      expect(budgetUsageBarClass(null)).toBe('bg-success');
      expect(budgetUsageBarClass(undefined)).toBe('bg-success');
    });
  });

  describe('budgetUsageBarWidth', () => {
    it.each([
      [0, 0],
      [42.5, 42.5],
      [100, 100],
      [100.01, 100],
      [150, 100],
      [-5, 0],
    ])('should draw %s%% as a %s%% wide bar', (percent, expected) => {
      expect(budgetUsageBarWidth(percent)).toBe(expected);
    });

    it('should treat a missing percent as 0', () => {
      expect(budgetUsageBarWidth(null)).toBe(0);
    });
  });
});
