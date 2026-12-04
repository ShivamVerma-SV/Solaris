import { DatePipe, DecimalPipe } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { forkJoin } from 'rxjs';
import { EnergyReading, EnergySummary, Site } from '../../../core/models/api.models';
import { HomeownerApiService } from '../../../core/services/homeowner-api.service';
import { apiErrorMessage } from '../../../core/services/http-error';
import { PageState } from '../../../shared/ui/page-state';

function dateValue(date: Date): string { return date.toISOString().slice(0, 10); }

@Component({
  selector: 'app-homeowner-energy', imports: [ReactiveFormsModule, DatePipe, DecimalPipe, PageState],
  template: `
    <header class="page-header"><div><span class="eyebrow">Energy analysis</span><h1>Production and consumption</h1><p>Explore metered energy readings across a bounded date range.</p></div></header>
    <form class="filter-bar" [formGroup]="filters" (ngSubmit)="applyRange()"><label><span>Site</span><select formControlName="siteId"><option value="">All sites</option>@for (site of sites(); track site.id) { <option [value]="site.id">{{ site.name }}</option> }</select></label><label><span>From</span><input type="date" formControlName="from" required /></label><label><span>To</span><input type="date" formControlName="to" required /></label><button class="button button--primary" type="submit" [disabled]="loading()">Apply range</button></form>
    <p class="muted">Date filters use UTC.</p>
    @if (rangeError()) { <p role="alert">{{ rangeError() }}</p> }
    @if (loading()) { <app-page-state kind="loading" title="Loading energy data" message="Summarizing readings for this range…" /> } @else if (error()) { <app-page-state kind="error" title="Could not load energy" [message]="error()" (retry)="load()" /> } @else {
      <section class="metric-grid"><article class="metric-card metric-card--production"><span>Production</span><strong>{{ summary()?.productionKwh | number:'1.1-2' }} <small>kWh</small></strong></article><article class="metric-card"><span>Consumption</span><strong>{{ summary()?.consumptionKwh | number:'1.1-2' }} <small>kWh</small></strong></article><article class="metric-card"><span>Grid import</span><strong>{{ summary()?.gridImportKwh | number:'1.1-2' }} <small>kWh</small></strong></article><article class="metric-card"><span>Grid export</span><strong>{{ summary()?.gridExportKwh | number:'1.1-2' }} <small>kWh</small></strong></article></section>
      <section class="panel chart-panel"><div class="panel__header"><div><span class="eyebrow">Trend</span><h2>Energy per reading (kWh)</h2></div><div class="chart-legend"><span><i class="legend-production"></i>Production</span><span><i class="legend-consumption"></i>Consumption</span></div></div>
        @if (firstTime() < lastTime()) { <div class="line-chart" role="img" [attr.aria-label]="'Production and consumption per reading, vertical scale 0 to ' + maxValue() + ' kWh. Exact values are in the table below.'"><svg viewBox="0 0 1000 280" preserveAspectRatio="none"><g class="grid-lines"><line x1="0" y1="40" x2="1000" y2="40"/><line x1="0" y1="120" x2="1000" y2="120"/><line x1="0" y1="200" x2="1000" y2="200"/><line x1="0" y1="270" x2="1000" y2="270"/></g><polyline class="chart-line chart-line--production" [attr.points]="productionPoints()"/><polyline class="chart-line chart-line--consumption" [attr.points]="consumptionPoints()"/></svg></div>
          <p class="muted">This page · {{ firstTime() | date:'MMM d, HH:mm':'UTC' }} to {{ lastTime() | date:'MMM d, HH:mm':'UTC' }} UTC · 0–{{ maxValue() | number:'1.0-3' }} kWh</p>
        } @else { <div class="compact-empty"><strong>Not enough readings for a trend</strong><span>At least two different reading times are needed.</span></div> }
      </section>
      <section class="panel panel--table"><div class="panel__header"><div><span class="eyebrow">Telemetry</span><h2>Energy readings</h2></div><span class="badge">{{ total() }} records</span></div>@if (!readings().length) { <div class="compact-empty"><strong>No readings in this range</strong><span>Try a wider date range or another site.</span></div> } @else { <div class="table-scroll"><table><thead><tr><th>Time</th><th>Site / device</th><th>Production</th><th>Consumption</th><th>Import</th><th>Export</th></tr></thead><tbody>@for (reading of readings(); track reading.id) { <tr><td data-label="Time">{{ reading.timestamp | date:'short' }}</td><td data-label="Source"><strong>{{ reading.siteName }}</strong><small>{{ reading.deviceIdentifier }}</small></td><td data-label="Production">{{ reading.productionKwh | number:'1.1-3' }} kWh</td><td data-label="Consumption">{{ reading.consumptionKwh | number:'1.1-3' }} kWh</td><td data-label="Import">{{ reading.gridImportKwh | number:'1.1-3' }} kWh</td><td data-label="Export">{{ reading.gridExportKwh | number:'1.1-3' }} kWh</td></tr> }</tbody></table></div><div class="pagination"><span>Page {{ page() + 1 }} of {{ totalPages() || 1 }}</span><div><button class="button button--secondary button--small" [disabled]="page() === 0" (click)="changePage(-1)">Previous</button><button class="button button--secondary button--small" [disabled]="page() + 1 >= totalPages()" (click)="changePage(1)">Next</button></div></div> }</section>
    }
  `,
})
export class HomeownerEnergy {
  private readonly api = inject(HomeownerApiService);
  readonly sites = signal<Site[]>([]); readonly summary = signal<EnergySummary | null>(null); readonly readings = signal<EnergyReading[]>([]); readonly total = signal(0); readonly totalPages = signal(0); readonly page = signal(0); readonly loading = signal(true); readonly error = signal('');
  readonly rangeError = signal('');
  readonly filters = new FormGroup({
    siteId: new FormControl('', { nonNullable: true }),
    from: new FormControl(dateValue(new Date(Date.now() - 7 * 86400000)), { nonNullable: true, validators: Validators.required }),
    to: new FormControl(dateValue(new Date()), { nonNullable: true, validators: Validators.required }),
  });
  private appliedQuery = this.dateQuery();
  readonly chartReadings = computed(() => [...this.readings()].reverse());
  readonly firstTime = computed(() => Date.parse(this.chartReadings()[0]?.timestamp ?? ''));
  readonly lastTime = computed(() => Date.parse(this.chartReadings().at(-1)?.timestamp ?? ''));
  readonly maxValue = computed(() => Math.max(1, ...this.chartReadings().flatMap(
    ({ productionKwh, consumptionKwh }) => [productionKwh, consumptionKwh],
  )));
  readonly productionPoints = computed(() => this.points('productionKwh'));
  readonly consumptionPoints = computed(() => this.points('consumptionKwh'));

  constructor() {
    this.load();
  }

  applyRange(): void {
    const { from, to } = this.filters.getRawValue();
    if (this.filters.invalid || from > to) {
      this.rangeError.set('Enter both dates and choose a start date on or before the end date.');
      return;
    }
    this.rangeError.set('');
    this.appliedQuery = this.dateQuery();
    this.page.set(0);
    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.error.set('');
    const query = this.appliedQuery;
    forkJoin({
      sites: this.api.sites(),
      summary: this.api.energySummary(query),
      readings: this.api.energyReadings({ ...query, page: this.page(), size: 50 }),
    }).subscribe({
      next: ({ sites, summary, readings }) => {
        this.sites.set(sites);
        this.summary.set(summary);
        this.readings.set(readings.content);
        this.total.set(readings.totalElements);
        this.totalPages.set(readings.totalPages);
        this.loading.set(false);
      },
      error: (error: unknown) => {
        this.error.set(apiErrorMessage(error));
        this.loading.set(false);
      },
    });
  }

  changePage(delta: number): void {
    this.page.update((value) => value + delta);
    this.load();
  }

  private dateQuery() {
    const { from, to, siteId } = this.filters.getRawValue();
    return {
      from: `${from}T00:00:00Z`,
      to: `${to}T23:59:59.999999Z`,
      siteId: siteId ? Number(siteId) : null,
    };
  }

  private points(field: 'productionKwh' | 'consumptionKwh'): string {
    const start = this.firstTime();
    const duration = this.lastTime() - start;
    const scale = this.maxValue();
    return this.chartReadings().map((reading) => {
      const time = Date.parse(reading.timestamp) - start;
      return `${1000 * time / duration},${270 - reading[field] / scale * 230}`;
    }).join(' ');
  }
}
