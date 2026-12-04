import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { vi } from 'vitest';
import { HomeownerApiService } from '../../../core/services/homeowner-api.service';
import { HomeownerEnergy } from './homeowner-energy';

describe('HomeownerEnergy date filters', () => {
  const summary = vi.fn(() => of(null));
  const readings = vi.fn(() => of({ content: [], totalElements: 200, totalPages: 4 }));

  beforeEach(() => {
    vi.clearAllMocks();
    TestBed.configureTestingModule({
      providers: [{
        provide: HomeownerApiService,
        useValue: { sites: () => of([]), energySummary: summary, energyReadings: readings },
      }],
    });
  });

  it('rejects a reversed date range before asking the API for data', () => {
    const page = TestBed.createComponent(HomeownerEnergy).componentInstance;
    page.filters.patchValue({ from: '2026-01-11', to: '2026-01-10' });

    page.applyRange();

    expect(page.rangeError()).toContain('on or before');
    expect(readings).toHaveBeenCalledTimes(1);
  });

  it('opens a new UTC range on page one and keeps it applied while paging', () => {
    const page = TestBed.createComponent(HomeownerEnergy).componentInstance;
    page.changePage(2);
    page.filters.patchValue({ siteId: '7', from: '2026-01-10', to: '2026-01-10' });
    page.applyRange();

    const query = { siteId: 7, from: '2026-01-10T00:00:00Z', to: '2026-01-10T23:59:59.999999Z' };
    expect(summary).toHaveBeenLastCalledWith(query);
    expect(readings).toHaveBeenLastCalledWith({ ...query, page: 0, size: 50 });

    page.filters.patchValue({ to: '2026-01-19' });
    page.changePage(1);
    expect(readings).toHaveBeenLastCalledWith({ ...query, page: 1, size: 50 });
  });
});
