import { HttpClient } from '@angular/common/http';
import { Service, inject } from '@angular/core';

import { Observable } from 'rxjs';

import { serverApiUrl } from 'app/config';
import { ITransferRequest, ITransferResult } from '../transfer.model';

@Service()
export class TransferService {
  protected readonly http = inject(HttpClient);
  protected readonly resourceUrl = `${serverApiUrl}api/transfers`;

  /**
   * Moves money between two accounts of the current user, as one transaction.
   */
  transfer(request: ITransferRequest): Observable<ITransferResult> {
    return this.http.post<ITransferResult>(this.resourceUrl, request);
  }
}
