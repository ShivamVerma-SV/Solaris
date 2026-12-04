import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { Alert } from '../../../core/models/api.models';
import { HomeownerApiService } from '../../../core/services/homeowner-api.service';
import { HomeownerAlerts } from './homeowner-alerts';

const makeAlert = (id: number): Alert => ({
  id, userId: 1, siteId: 2, deviceId: null, batteryId: null, read: false,
  type: 'LOW_PRODUCTION', severity: 'WARNING', createdAt: '2026-12-04T00:00:00Z',
  message: `Production alert ${id}`,
});

describe('HomeownerAlerts read-state filtering', () => {
  let records: Alert[];

  beforeEach(() => {
    records = [makeAlert(1), makeAlert(2)];
    TestBed.configureTestingModule({
      providers: [{
        provide: HomeownerApiService,
        useValue: {
          alerts: ({ page, read }: { page: number; read: boolean | null }) => {
            const matching = records.filter((item) => read === null || item.read === read);
            return of({ content: matching.slice(page, page + 1), totalPages: matching.length });
          },
          markAlertRead: (id: number) => {
            const updated = { ...records.find((alert) => alert.id === id)!, read: true };
            records = records.map((alert) => alert.id === id ? updated : alert);
            return of(updated);
          },
        },
      }],
    });
  });

  it('replaces a marked alert with the next matching unread alert', () => {
    const fixture = TestBed.createComponent(HomeownerAlerts);
    const component = fixture.componentInstance;
    component.readFilter.setValue('false');
    component.resetAndLoad();
    fixture.detectChanges();
    const view: HTMLElement = fixture.nativeElement;

    expect(view.textContent).toContain('Production alert 1');
    view.querySelector<HTMLButtonElement>('.alert-row button')!.click();
    fixture.detectChanges();

    expect(view.textContent).not.toContain('Production alert 1');
    expect(view.textContent).toContain('Production alert 2');
  });

  it('returns to the previous page when its last unread alert is marked', () => {
    const component = TestBed.createComponent(HomeownerAlerts).componentInstance;
    component.readFilter.setValue('false');
    component.resetAndLoad();
    component.change(1);

    expect(component.alerts().map(({ id }) => id)).toEqual([2]);
    component.markRead(component.alerts()[0]);

    expect(component.page()).toBe(0);
    expect(component.totalPages()).toBe(1);
    expect(component.alerts().map(({ id }) => id)).toEqual([1]);
  });
});
