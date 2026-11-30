import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { DATE_FORMAT } from 'app/config';

import { IRecurringOperation } from '../recurring-operation.model';
import { sampleWithFullData, sampleWithNewData, sampleWithPartialData, sampleWithRequiredData } from '../recurring-operation.test-samples';

import { RecurringOperationService, RestRecurringOperation } from './recurring-operation.service';

const requireRestSample: RestRecurringOperation = {
  ...sampleWithRequiredData,
  startDate: sampleWithRequiredData.startDate?.format(DATE_FORMAT),
  endDate: sampleWithRequiredData.endDate?.format(DATE_FORMAT),
  nextRunDate: sampleWithRequiredData.nextRunDate?.format(DATE_FORMAT),
};

describe('RecurringOperation Service', () => {
  let service: RecurringOperationService;
  let httpMock: HttpTestingController;
  let expectedResult: IRecurringOperation | IRecurringOperation[] | boolean | null;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClientTesting()],
    });
    expectedResult = null;
    service = TestBed.inject(RecurringOperationService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  describe('Service methods', () => {
    it('should find an element', () => {
      const returnedFromService = { ...requireRestSample };
      const expected = { ...sampleWithRequiredData };

      service.find(123).subscribe(resp => (expectedResult = resp));

      const req = httpMock.expectOne({ method: 'GET' });
      req.flush(returnedFromService);
      expect(expectedResult).toMatchObject(expected);
    });

    it('should create a RecurringOperation', () => {
      const recurringOperation = { ...sampleWithNewData };
      const returnedFromService = { ...requireRestSample };
      const expected = { ...sampleWithRequiredData };

      service.create(recurringOperation).subscribe(resp => (expectedResult = resp));

      const req = httpMock.expectOne({ method: 'POST' });
      req.flush(returnedFromService);
      expect(expectedResult).toMatchObject(expected);
    });

    it('should update a RecurringOperation', () => {
      const recurringOperation = { ...sampleWithRequiredData };
      const returnedFromService = { ...requireRestSample };
      const expected = { ...sampleWithRequiredData };

      service.update(recurringOperation).subscribe(resp => (expectedResult = resp));

      const req = httpMock.expectOne({ method: 'PUT' });
      req.flush(returnedFromService);
      expect(expectedResult).toMatchObject(expected);
    });

    it('should partial update a RecurringOperation', () => {
      const patchObject = { ...sampleWithPartialData };
      const returnedFromService = { ...requireRestSample };
      const expected = { ...sampleWithRequiredData };

      service.partialUpdate(patchObject).subscribe(resp => (expectedResult = resp));

      const req = httpMock.expectOne({ method: 'PATCH' });
      req.flush(returnedFromService);
      expect(expectedResult).toMatchObject(expected);
    });

    it('should return a list of RecurringOperation', () => {
      const returnedFromService = { ...requireRestSample };

      const expected = { ...sampleWithRequiredData };

      service.query().subscribe(resp => (expectedResult = resp.body));

      const req = httpMock.expectOne({ method: 'GET' });
      req.flush([returnedFromService]);
      expect(expectedResult).toMatchObject([expected]);
    });

    it('should delete a RecurringOperation', () => {
      service.delete(123).subscribe();

      const requests = httpMock.match({ method: 'DELETE' });
      expect(requests).toHaveLength(1);
    });

    describe('addRecurringOperationToCollectionIfMissing', () => {
      it('should add a RecurringOperation to an empty array', () => {
        const recurringOperation: IRecurringOperation = sampleWithRequiredData;
        expectedResult = service.addRecurringOperationToCollectionIfMissing([], recurringOperation);
        expect(expectedResult).toEqual([recurringOperation]);
      });

      it('should not add a RecurringOperation to an array that contains it', () => {
        const recurringOperation: IRecurringOperation = sampleWithRequiredData;
        const recurringOperationCollection: IRecurringOperation[] = [
          {
            ...recurringOperation,
          },
          sampleWithPartialData,
        ];
        expectedResult = service.addRecurringOperationToCollectionIfMissing(recurringOperationCollection, recurringOperation);
        expect(expectedResult).toHaveLength(2);
      });

      it("should add a RecurringOperation to an array that doesn't contain it", () => {
        const recurringOperation: IRecurringOperation = sampleWithRequiredData;
        const recurringOperationCollection: IRecurringOperation[] = [sampleWithPartialData];
        expectedResult = service.addRecurringOperationToCollectionIfMissing(recurringOperationCollection, recurringOperation);
        expect(expectedResult).toHaveLength(2);
        expect(expectedResult).toContain(recurringOperation);
      });

      it('should add only unique RecurringOperation to an array', () => {
        const recurringOperationArray: IRecurringOperation[] = [sampleWithRequiredData, sampleWithPartialData, sampleWithFullData];
        const recurringOperationCollection: IRecurringOperation[] = [sampleWithRequiredData];
        expectedResult = service.addRecurringOperationToCollectionIfMissing(recurringOperationCollection, ...recurringOperationArray);
        expect(expectedResult).toHaveLength(3);
      });

      it('should accept varargs', () => {
        const recurringOperation: IRecurringOperation = sampleWithRequiredData;
        const recurringOperation2: IRecurringOperation = sampleWithPartialData;
        expectedResult = service.addRecurringOperationToCollectionIfMissing([], recurringOperation, recurringOperation2);
        expect(expectedResult).toEqual([recurringOperation, recurringOperation2]);
      });

      it('should accept null and undefined values', () => {
        const recurringOperation: IRecurringOperation = sampleWithRequiredData;
        expectedResult = service.addRecurringOperationToCollectionIfMissing([], null, recurringOperation, undefined);
        expect(expectedResult).toEqual([recurringOperation]);
      });

      it('should return initial array if no RecurringOperation is added', () => {
        const recurringOperationCollection: IRecurringOperation[] = [sampleWithRequiredData];
        expectedResult = service.addRecurringOperationToCollectionIfMissing(recurringOperationCollection, undefined, null);
        expect(expectedResult).toEqual(recurringOperationCollection);
      });
    });

    describe('compareRecurringOperation', () => {
      it('should return true if both entities are null', () => {
        const entity1 = null;
        const entity2 = null;

        const compareResult = service.compareRecurringOperation(entity1, entity2);

        expect(compareResult).toEqual(true);
      });

      it('should return false if one entity is null', () => {
        const entity1 = { id: 13822 };
        const entity2 = null;

        const compareResult1 = service.compareRecurringOperation(entity1, entity2);
        const compareResult2 = service.compareRecurringOperation(entity2, entity1);

        expect(compareResult1).toEqual(false);
        expect(compareResult2).toEqual(false);
      });

      it('should return false if primaryKey differs', () => {
        const entity1 = { id: 13822 };
        const entity2 = { id: 5986 };

        const compareResult1 = service.compareRecurringOperation(entity1, entity2);
        const compareResult2 = service.compareRecurringOperation(entity2, entity1);

        expect(compareResult1).toEqual(false);
        expect(compareResult2).toEqual(false);
      });

      it('should return true if primaryKey matches', () => {
        const entity1 = { id: 13822 };
        const entity2 = { id: 13822 };

        const compareResult1 = service.compareRecurringOperation(entity1, entity2);
        const compareResult2 = service.compareRecurringOperation(entity2, entity1);

        expect(compareResult1).toEqual(true);
        expect(compareResult2).toEqual(true);
      });
    });
  });

  afterEach(() => {
    httpMock.verify();
  });
});
