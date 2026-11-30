import { HttpClient } from '@angular/common/http';
import { Service, inject } from '@angular/core';

import { Observable } from 'rxjs';

import { serverApiUrl } from 'app/config';
import { IImportConfirmRequest, IImportPreview, IImportResult } from '../operation-import.model';

@Service()
export class OperationImportService {
  protected readonly http = inject(HttpClient);
  protected readonly resourceUrl = `${serverApiUrl}api/bank-accounts`;

  /**
   * Validates a CSV file for an account; nothing is stored.
   */
  preview(accountId: number, file: File): Observable<IImportPreview> {
    const formData = new FormData();
    formData.append('file', file, file.name);
    return this.http.post<IImportPreview>(`${this.resourceUrl}/${encodeURIComponent(accountId)}/operations/import/preview`, formData);
  }

  /**
   * Imports the previewed rows (validated again by the server), all or nothing.
   */
  confirm(accountId: number, request: IImportConfirmRequest): Observable<IImportResult> {
    return this.http.post<IImportResult>(`${this.resourceUrl}/${encodeURIComponent(accountId)}/operations/import/confirm`, request);
  }
}
