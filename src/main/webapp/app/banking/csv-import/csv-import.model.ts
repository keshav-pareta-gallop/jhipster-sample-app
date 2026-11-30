export type ImportRowStatus = 'VALID' | 'INVALID' | 'DUPLICATE';

export interface IImportRow {
  /** File line number (the header is line 1, so the first data row is 2). */
  line: number;
  date?: string | null;
  description?: string | null;
  amount?: number | null;
  labels?: string[] | null;
  status: ImportRowStatus;
  errors?: string[] | null;
}

export interface IImportPreview {
  rows: IImportRow[];
  validCount: number;
  invalidCount: number;
  duplicateCount: number;
  resultingBalance: number;
}

export interface IImportConfirmRow {
  date: string;
  description: string;
  amount: number;
  labels: string[];
}

export interface IImportConfirmRequest {
  rows: IImportConfirmRow[];
  includeDuplicates: boolean;
}

export interface IImportResult {
  imported: number;
  skippedDuplicates: number;
  newBalance: number;
}

export const SAMPLE_CSV = 'date;description;amount;labels\n2026-01-15;Groceries;-45.75;\n2026-01-28;Salary;3200.00;\n';
