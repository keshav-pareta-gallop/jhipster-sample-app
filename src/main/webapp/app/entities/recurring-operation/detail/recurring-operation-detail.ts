import { DecimalPipe } from '@angular/common';
import { Component, input } from '@angular/core';
import { RouterLink } from '@angular/router';

import { FontAwesomeModule } from '@fortawesome/angular-fontawesome';

import { Alert, AlertError } from 'app/shared/alert';
import { FormatMediumDatePipe } from 'app/shared/date';
import { TranslateDirective } from 'app/shared/language';
import { IRecurringOperation } from '../recurring-operation.model';

@Component({
  selector: 'jhi-recurring-operation-detail',
  templateUrl: './recurring-operation-detail.html',
  imports: [FontAwesomeModule, Alert, AlertError, TranslateDirective, RouterLink, FormatMediumDatePipe, DecimalPipe],
})
export class RecurringOperationDetail {
  readonly recurringOperation = input<IRecurringOperation | null>(null);

  previousState(): void {
    globalThis.history.back();
  }
}
