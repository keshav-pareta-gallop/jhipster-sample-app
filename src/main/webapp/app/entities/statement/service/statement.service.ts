import { HttpClient, HttpResponse } from '@angular/common/http';
import { Service, inject } from '@angular/core';

import { Observable } from 'rxjs';

import { serverApiUrl } from 'app/config';
import { IStatement } from '../statement.model';

@Service()
export class StatementService {
  protected readonly http = inject(HttpClient);
  protected readonly resourceUrl = `${serverApiUrl}api/bank-accounts`;

  /**
   * The statement of an account for a month (YYYY-MM).
   */
  find(accountId: number, month: string): Observable<IStatement> {
    return this.http.get<IStatement>(`${this.resourceUrl}/${encodeURIComponent(accountId)}/statement`, { params: { month } });
  }

  /**
   * The statement as a CSV file.
   */
  export(accountId: number, month: string): Observable<HttpResponse<Blob>> {
    return this.http.get(`${this.resourceUrl}/${encodeURIComponent(accountId)}/statement/export`, {
      params: { month },
      responseType: 'blob',
      observe: 'response',
    });
  }
}
