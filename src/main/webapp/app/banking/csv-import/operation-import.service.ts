import { HttpClient, HttpParams } from '@angular/common/http';
import { Service, inject } from '@angular/core';

import { Observable } from 'rxjs';

import { serverApiUrl } from 'app/config';

import { IImportConfirmRequest, IImportConfirmRow, IImportPreview, IImportResult, IImportRow } from './csv-import.model';

@Service()
export class OperationImportService {
  protected readonly http = inject(HttpClient);
  protected readonly resourceUrl = `${serverApiUrl}api/bank-accounts`;

  /** Uploads the file (multipart part `file`) for server-side validation. Nothing is saved. */
  preview(accountId: number, file: Blob, includeDuplicates = false): Observable<IImportPreview> {
    const formData = new FormData();
    formData.append('file', file, file instanceof File ? file.name : 'import.csv');
    return this.http.post<IImportPreview>(`${this.resourceUrl}/${encodeURIComponent(accountId)}/operations/import/preview`, formData, {
      params: new HttpParams().set('includeDuplicates', String(includeDuplicates)),
    });
  }

  /** Saves the confirmed rows, all or nothing (the server re-validates them). */
  confirm(accountId: number, request: IImportConfirmRequest): Observable<IImportResult> {
    return this.http.post<IImportResult>(`${this.resourceUrl}/${encodeURIComponent(accountId)}/operations/import/confirm`, request);
  }

  /**
   * Builds the confirm request from the preview: only VALID and DUPLICATE rows are sent back (never INVALID ones, which
   * would make the server reject the whole batch); the server skips DUPLICATE rows unless `includeDuplicates` is set.
   */
  toConfirmRequest(rows: IImportRow[], includeDuplicates: boolean): IImportConfirmRequest {
    const confirmRows: IImportConfirmRow[] = rows
      .filter(row => row.status === 'VALID' || row.status === 'DUPLICATE')
      .map(row => ({
        date: row.date ?? '',
        description: row.description ?? '',
        amount: Number(row.amount),
        labels: row.labels ?? [],
      }));
    return { rows: confirmRows, includeDuplicates };
  }
}
