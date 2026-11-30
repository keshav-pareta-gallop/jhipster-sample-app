import { HttpClient, HttpParams, HttpResponse } from '@angular/common/http';
import { Service, inject } from '@angular/core';

import { Observable } from 'rxjs';

import { serverApiUrl } from 'app/config';

import { IStatement } from './statement.model';

@Service()
export class StatementService {
  protected readonly http = inject(HttpClient);
  protected readonly resourceUrl = `${serverApiUrl}api/bank-accounts`;

  getStatement(accountId: number, month: string): Observable<IStatement> {
    return this.http.get<IStatement>(`${this.resourceUrl}/${encodeURIComponent(accountId)}/statement`, {
      params: new HttpParams().set('month', month),
    });
  }

  downloadCsv(accountId: number, month: string): Observable<HttpResponse<Blob>> {
    return this.http.get(`${this.resourceUrl}/${encodeURIComponent(accountId)}/statement.csv`, {
      params: new HttpParams().set('month', month),
      responseType: 'blob',
      observe: 'response',
    });
  }

  /** File name sent by the server (`Content-Disposition`), or the documented `statement-{accountId}-{YYYY-MM}.csv` fallback. */
  fileName(response: HttpResponse<Blob>, accountId: number, month: string): string {
    const disposition = response.headers.get('Content-Disposition') ?? '';
    const match = /filename="?([^";]+)"?/i.exec(disposition);
    return match ? match[1] : `statement-${accountId}-${month}.csv`;
  }
}
