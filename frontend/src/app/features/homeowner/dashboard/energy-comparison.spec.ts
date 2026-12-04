import { TestBed } from '@angular/core/testing';
import { EnergySummary } from '../../../core/models/api.models';
import { EnergyComparison } from './energy-comparison';

const totals: EnergySummary = {
  siteId: null, from: '2026-01-10T06:30:00Z', to: '2026-01-11T06:30:00Z',
  productionKwh: 8.125, consumptionKwh: 10, gridImportKwh: 3, gridExportKwh: 1.125, readingCount: 3,
};

function render(summary: EnergySummary): HTMLElement {
  const fixture = TestBed.createComponent(EnergyComparison);
  fixture.componentRef.setInput('summary', summary);
  fixture.detectChanges();
  return fixture.nativeElement;
}

describe('EnergyComparison', () => {
  it('explains a deficit with the measured totals, time window and reading count', () => {
    const view = render(totals);
    expect(view.textContent).toContain('Consumption exceeded production by 1.875 kWh');
    expect(view.textContent).toContain('3 readings across your sites, Jan 10, 06:30 to Jan 11, 06:30 UTC');
    expect(view.querySelector<HTMLElement>('.comparison__bar')?.style.width).toBe('81.25%');
  });

  it('reports a fractional production surplus', () => {
    expect(render({ ...totals, productionKwh: 10.001 }).textContent).toContain(
      'Production exceeded consumption by 0.001 kWh',
    );
  });

  it('distinguishes a measured zero balance from missing readings', () => {
    const zero = { ...totals, consumptionKwh: 0, productionKwh: 0 };
    expect(render(zero).textContent).toContain('Production and consumption were equal');
    const empty = render({ ...zero, readingCount: 0 });
    expect(empty.textContent).toContain('No energy readings to compare');
    expect(empty.querySelector('.comparison__bar')).toBeNull();
  });
});
