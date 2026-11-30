import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { IBudget, IBudgetUsage } from '../budget.model';
import { sampleUsage, sampleWithFullData, sampleWithNewData, sampleWithPartialData, sampleWithRequiredData } from '../budget.test-samples';

import { BudgetService } from './budget.service';

const requireRestSample: IBudget = {
  ...sampleWithRequiredData,
};

describe('Budget Service', () => {
  let service: BudgetService;
  let httpMock: HttpTestingController;
  let expectedResult: IBudget | IBudget[] | IBudgetUsage | boolean | null;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClientTesting()],
    });
    expectedResult = null;
    service = TestBed.inject(BudgetService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  describe('Service methods', () => {
    it('should find an element', () => {
      const returnedFromService = { ...requireRestSample };
      const expected = { ...sampleWithRequiredData };

      service.find(123).subscribe(resp => (expectedResult = resp));

      const req = httpMock.expectOne({ method: 'GET' });
      expect(req.request.url).toMatch(/api\/budgets\/123$/);
      req.flush(returnedFromService);
      expect(expectedResult).toMatchObject(expected);
    });

    it('should create a Budget', () => {
      const budget = { ...sampleWithNewData };
      const returnedFromService = { ...requireRestSample };
      const expected = { ...sampleWithRequiredData };

      service.create(budget).subscribe(resp => (expectedResult = resp));

      const req = httpMock.expectOne({ method: 'POST' });
      expect(req.request.url).toMatch(/api\/budgets$/);
      expect(req.request.body).toEqual(budget);
      req.flush(returnedFromService);
      expect(expectedResult).toMatchObject(expected);
    });

    it('should update a Budget', () => {
      const budget = { ...sampleWithRequiredData };
      const returnedFromService = { ...requireRestSample };
      const expected = { ...sampleWithRequiredData };

      service.update(budget).subscribe(resp => (expectedResult = resp));

      const req = httpMock.expectOne({ method: 'PUT' });
      expect(req.request.url).toMatch(new RegExp(`api/budgets/${budget.id}$`));
      req.flush(returnedFromService);
      expect(expectedResult).toMatchObject(expected);
    });

    it('should partial update a Budget', () => {
      const patchObject = { ...sampleWithPartialData };
      const returnedFromService = { ...requireRestSample };
      const expected = { ...sampleWithRequiredData };

      service.partialUpdate(patchObject).subscribe(resp => (expectedResult = resp));

      const req = httpMock.expectOne({ method: 'PATCH' });
      expect(req.request.url).toMatch(new RegExp(`api/budgets/${patchObject.id}$`));
      req.flush(returnedFromService);
      expect(expectedResult).toMatchObject(expected);
    });

    it('should return a list of Budget', () => {
      const returnedFromService = { ...requireRestSample };

      const expected = { ...sampleWithRequiredData };

      service.query().subscribe(resp => (expectedResult = resp.body));

      const req = httpMock.expectOne({ method: 'GET' });
      expect(req.request.url).toMatch(/api\/budgets$/);
      req.flush([returnedFromService]);
      expect(expectedResult).toMatchObject([expected]);
    });

    it('should delete a Budget', () => {
      service.delete(123).subscribe();

      const requests = httpMock.match({ method: 'DELETE' });
      expect(requests).toHaveLength(1);
      expect(requests[0].request.url).toMatch(/api\/budgets\/123$/);
    });

    it('should get the usage of a Budget', () => {
      service.usage(23011).subscribe(resp => (expectedResult = resp));

      const req = httpMock.expectOne({ method: 'GET' });
      expect(req.request.url).toMatch(/api\/budgets\/23011\/usage$/);
      req.flush({ ...sampleUsage });
      expect(expectedResult).toEqual(sampleUsage);
    });

    describe('addBudgetToCollectionIfMissing', () => {
      it('should add a Budget to an empty array', () => {
        const budget: IBudget = sampleWithRequiredData;
        expectedResult = service.addBudgetToCollectionIfMissing([], budget);
        expect(expectedResult).toEqual([budget]);
      });

      it('should not add a Budget to an array that contains it', () => {
        const budget: IBudget = sampleWithRequiredData;
        const budgetCollection: IBudget[] = [
          {
            ...budget,
          },
          sampleWithPartialData,
        ];
        expectedResult = service.addBudgetToCollectionIfMissing(budgetCollection, budget);
        expect(expectedResult).toHaveLength(2);
      });

      it("should add a Budget to an array that doesn't contain it", () => {
        const budget: IBudget = sampleWithRequiredData;
        const budgetCollection: IBudget[] = [sampleWithPartialData];
        expectedResult = service.addBudgetToCollectionIfMissing(budgetCollection, budget);
        expect(expectedResult).toHaveLength(2);
        expect(expectedResult).toContain(budget);
      });

      it('should add only unique Budget to an array', () => {
        const budgetArray: IBudget[] = [sampleWithRequiredData, sampleWithPartialData, sampleWithFullData];
        const budgetCollection: IBudget[] = [sampleWithRequiredData];
        expectedResult = service.addBudgetToCollectionIfMissing(budgetCollection, ...budgetArray);
        expect(expectedResult).toHaveLength(3);
      });

      it('should accept varargs', () => {
        const budget: IBudget = sampleWithRequiredData;
        const budget2: IBudget = sampleWithPartialData;
        expectedResult = service.addBudgetToCollectionIfMissing([], budget, budget2);
        expect(expectedResult).toEqual([budget, budget2]);
      });

      it('should accept null and undefined values', () => {
        const budget: IBudget = sampleWithRequiredData;
        expectedResult = service.addBudgetToCollectionIfMissing([], null, budget, undefined);
        expect(expectedResult).toEqual([budget]);
      });

      it('should return initial array if no Budget is added', () => {
        const budgetCollection: IBudget[] = [sampleWithRequiredData];
        expectedResult = service.addBudgetToCollectionIfMissing(budgetCollection, undefined, null);
        expect(expectedResult).toEqual(budgetCollection);
      });
    });

    describe('compareBudget', () => {
      it('should return true if both entities are null', () => {
        expect(service.compareBudget(null, null)).toEqual(true);
      });

      it('should return false if one entity is null', () => {
        const entity1 = { id: 2847 };

        expect(service.compareBudget(entity1, null)).toEqual(false);
        expect(service.compareBudget(null, entity1)).toEqual(false);
      });

      it('should return false if primaryKey differs', () => {
        const entity1 = { id: 2847 };
        const entity2 = { id: 9311 };

        expect(service.compareBudget(entity1, entity2)).toEqual(false);
        expect(service.compareBudget(entity2, entity1)).toEqual(false);
      });

      it('should return true if primaryKey matches', () => {
        const entity1 = { id: 2847 };
        const entity2 = { id: 2847 };

        expect(service.compareBudget(entity1, entity2)).toEqual(true);
        expect(service.compareBudget(entity2, entity1)).toEqual(true);
      });
    });
  });

  afterEach(() => {
    httpMock.verify();
  });
});
