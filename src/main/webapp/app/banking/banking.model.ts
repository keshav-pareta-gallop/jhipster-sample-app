/** Read-only operation view returned by the transfer and statement endpoints (server `OperationSummaryDTO`). */
export interface IOperationSummary {
  id: number;
  date?: string | null;
  description?: string | null;
  amount: number;
  bankAccountId?: number | null;
  labels?: { id: number; label?: string | null }[] | null;
  recurringOperation?: { id: number; description?: string | null } | null;
  occurrenceDate?: string | null;
  transferRef?: string | null;
}

/** RFC 7807 problem body produced by the server `ExceptionTranslator`. */
export interface IProblem {
  message?: string;
  detail?: string;
  title?: string;
  status?: number;
  available?: number;
}

/** Current month as `YYYY-MM` in the browser time zone. */
export const currentMonth = (now: Date = new Date()): string => `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}`;

/** Shifts a `YYYY-MM` month by `delta` months. */
export const shiftMonth = (month: string, delta: number): string => {
  const [year, mon] = month.split('-').map(Number);
  const date = new Date(year, mon - 1 + delta, 1);
  return currentMonth(date);
};
