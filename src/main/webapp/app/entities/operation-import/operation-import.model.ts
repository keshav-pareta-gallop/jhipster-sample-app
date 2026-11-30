export type ImportRowStatus = 'VALID' | 'DUPLICATE' | 'ERROR';

export interface IImportFieldError {
  field: string;
  message: string;
}

/**
 * A previewed CSV row: the raw values of the file, its status and its errors.
 */
export interface IImportRow {
  line: number;
  date?: string | null;
  description?: string | null;
  amount?: string | null;
  labels?: string | null;
  status: ImportRowStatus;
  errors: IImportFieldError[];
  duplicateOfOperationId?: number | null;
  duplicateOfLine?: number | null;
}

export interface IImportPreview {
  rows: IImportRow[];
  validCount: number;
  duplicateCount: number;
  errorCount: number;
}

export type IImportRowInput = Pick<IImportRow, 'line' | 'date' | 'description' | 'amount' | 'labels'>;

export interface IImportConfirmRequest {
  rows: IImportRowInput[];
  includeDuplicates: boolean;
}

export interface IImportResult {
  imported: number;
  skipped: number;
}

/**
 * The header of an importable file (and of the downloadable template).
 */
export const IMPORT_TEMPLATE = 'date,description,amount,labels\n2026-11-02,Bakery,-6.40,\n2026-11-05T10:15:00Z,Refund,19.99,\n';
