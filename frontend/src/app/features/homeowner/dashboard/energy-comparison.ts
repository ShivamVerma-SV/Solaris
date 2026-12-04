import { DatePipe, DecimalPipe } from '@angular/common';
import { Component, computed, input } from '@angular/core';
import { EnergySummary } from '../../../core/models/api.models';

@Component({
  selector: 'app-energy-comparison',
  imports: [DatePipe, DecimalPipe],
  styles: `
    :host { display: block; margin-bottom: 1.25rem; }
    .comparison { display: grid; gap: 1rem; }
    .comparison__row { display: grid; gap: .375rem; }
    .comparison__label { display: flex; justify-content: space-between; gap: .75rem; }
    .comparison__track { height: .625rem; border-radius: .25rem; background: var(--surface-subtle); outline: 1px solid var(--border); }
    .comparison__bar { display: block; height: 100%; border-radius: inherit; background: var(--info); }
    .comparison__bar--production { background: var(--success); }
    .comparison__result { margin: .25rem 0 0; }
    .comparison__source { margin: 0; }
  `,
  template: `
    <section class="panel" aria-labelledby="energy-comparison-title">
      <header class="panel__header"><h2 id="energy-comparison-title">Production vs. consumption</h2></header>
      @if (summary().readingCount > 0) {
        <div class="comparison">
          @for (row of rows(); track row.label) {
            <div class="comparison__row">
              <div class="comparison__label"><span>{{ row.label }}</span><strong>{{ row.value | number:'1.0-3' }} kWh</strong></div>
              <div class="comparison__track" aria-hidden="true">
                <span class="comparison__bar" [class.comparison__bar--production]="$first" [style.width.%]="row.width"></span>
              </div>
            </div>
          }
          <p class="comparison__result">
            @if (difference() > 0) {
              Production exceeded consumption by <strong>{{ difference() | number:'1.0-3' }} kWh</strong>.
            } @else if (difference() < 0) {
              Consumption exceeded production by <strong>{{ -difference() | number:'1.0-3' }} kWh</strong>.
            } @else {
              Production and consumption were equal.
            }
          </p>
          <p class="muted comparison__source">
            {{ summary().readingCount }} {{ summary().readingCount === 1 ? 'reading' : 'readings' }} across your sites,
            {{ summary().from | date:'MMM d, HH:mm':'UTC' }} to {{ summary().to | date:'MMM d, HH:mm':'UTC' }} UTC.
          </p>
        </div>
      } @else {
        <div class="compact-empty"><strong>No energy readings to compare</strong><span>The comparison uses stored readings from the last 24 hours.</span></div>
      }
    </section>
  `,
})
export class EnergyComparison {
  readonly summary = input.required<EnergySummary>();

  readonly difference = computed(() => {
    const { productionKwh, consumptionKwh } = this.summary();
    return Math.round((productionKwh - consumptionKwh) * 1000) / 1000;
  });

  readonly rows = computed(() => {
    const { productionKwh, consumptionKwh } = this.summary();
    const largest = Math.max(productionKwh, consumptionKwh);
    return [
      { label: 'Production', value: productionKwh, width: largest ? productionKwh / largest * 100 : 0 },
      { label: 'Consumption', value: consumptionKwh, width: largest ? consumptionKwh / largest * 100 : 0 },
    ];
  });
}
