import { DOCUMENT } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  ElementRef,
  afterNextRender,
  computed,
  effect,
  inject,
  input,
  signal,
  viewChild,
} from '@angular/core';
import {
  ColorType,
  CrosshairMode,
  IChartApi,
  IPriceLine,
  ISeriesApi,
  LineSeries,
  LineStyle,
  MouseEventParams,
  Time,
  createChart,
} from 'lightweight-charts';
import { ThemeService } from '../../core/theme/theme.service';
import { formatDate } from '../../shared/format/date-range';
import { direction, formatChange, formatRupees, formatVolumeCompact } from '../../shared/format/market-format';
import { EquityPoint } from './backtests.models';

/**
 * The equity of a simulation at the close of each day, as one line, with the starting capital
 * as a dashed reference. The readout above names the day under the pointer, or the last day.
 */
@Component({
  selector: 'sp-equity-chart',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="readout tabular" aria-live="off">
      @if (readout(); as r) {
        <span class="readout__date">{{ r.date }}</span>
        <span>Equity {{ r.equity }}</span>
        <span class="readout__change" [attr.data-direction]="r.direction">{{ r.change }} against the start</span>
      }
    </div>
    <div #host class="chart" role="img" [attr.aria-label]="summary()"></div>
    <p class="key"><span class="key__line" aria-hidden="true"></span> Starting capital {{ startLabel() }}</p>
  `,
  styles: `
    :host {
      display: block;
    }

    .readout {
      display: flex;
      flex-wrap: wrap;
      gap: 2px 16px;
      min-height: 20px;
      padding: 0 16px 6px;
      font: var(--mat-sys-body-small);
    }

    .readout__date {
      color: var(--mat-sys-on-surface-variant);
    }

    .readout__change[data-direction='up'] {
      color: var(--sp-gain);
    }

    .readout__change[data-direction='down'] {
      color: var(--sp-loss);
    }

    .chart {
      height: 300px;
      margin: 0 8px;
    }

    .key {
      display: flex;
      align-items: center;
      gap: 8px;
      margin: 4px 16px 12px;
      color: var(--mat-sys-on-surface-variant);
      font: var(--mat-sys-body-small);
    }

    .key__line {
      width: 22px;
      border-top: 2px dashed var(--mat-sys-on-surface-variant);
    }
  `,
})
export class EquityChart {
  /** Oldest first. */
  readonly points = input.required<EquityPoint[]>();
  readonly initialCapital = input.required<number>();

  private readonly host = viewChild.required<ElementRef<HTMLElement>>('host');
  private readonly document = inject(DOCUMENT);
  private readonly theme = inject(ThemeService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly ready = signal(false);
  private readonly hoveredDate = signal<string | null>(null);

  private chart: IChartApi | null = null;
  private series: ISeriesApi<'Line'> | null = null;
  private startLine: IPriceLine | null = null;

  protected readonly startLabel = computed(() => formatRupees(this.initialCapital()));

  protected readonly readout = computed(() => {
    const points = this.points();
    if (points.length === 0) {
      return null;
    }
    const hovered = this.hoveredDate();
    const point = (hovered && points.find((each) => each.date === hovered)) || points[points.length - 1];
    const change = point.equity - this.initialCapital();
    return {
      date: formatDate(point.date),
      equity: formatRupees(point.equity),
      change: formatChange(change),
      direction: direction(change),
    };
  });

  /** What the chart shows, for people who cannot see it. */
  protected readonly summary = computed(() => {
    const points = this.points();
    if (points.length === 0) {
      return 'Equity curve: no data';
    }
    const lowest = Math.min(...points.map((point) => point.equity));
    const highest = Math.max(...points.map((point) => point.equity));
    const last = points[points.length - 1];
    return (
      `Equity curve from ${formatDate(points[0].date)} to ${formatDate(last.date)}: started at ` +
      `${formatRupees(this.initialCapital())}, ended at ${formatRupees(last.equity)}, ` +
      `lowest ${formatRupees(lowest)}, highest ${formatRupees(highest)}.`
    );
  });

  constructor() {
    const destroyRef = this.destroyRef;

    afterNextRender(() => {
      this.createChart();
      this.ready.set(true);
      // "Match device" follows the operating system, which can switch while the page is open.
      const deviceScheme = this.document.defaultView?.matchMedia('(prefers-color-scheme: dark)');
      const onDeviceChange = () => this.applyPalette();
      deviceScheme?.addEventListener('change', onDeviceChange);
      destroyRef.onDestroy(() => deviceScheme?.removeEventListener('change', onDeviceChange));
    });

    effect(() => {
      const points = this.points();
      const start = this.initialCapital();
      if (this.ready()) {
        this.setData(points, start);
      }
    });

    effect(() => {
      this.theme.preference();
      if (this.ready()) {
        this.applyPalette();
      }
    });

    destroyRef.onDestroy(() => {
      this.chart?.remove();
      this.chart = null;
    });
  }

  private createChart(): void {
    const host = this.host().nativeElement;
    const chart = createChart(host, {
      width: host.clientWidth,
      height: host.clientHeight,
      layout: {
        background: { type: ColorType.Solid, color: 'transparent' },
        fontFamily: getComputedStyle(this.document.body).fontFamily,
        fontSize: 12,
      },
      grid: { vertLines: { visible: false } },
      rightPriceScale: { borderVisible: false },
      timeScale: { rightOffset: 1, minBarSpacing: 0.5 },
      crosshair: { mode: CrosshairMode.Magnet },
      localization: { locale: 'en-IN' },
      // The chart is for reading, not for exploring: the page scrolls through it.
      handleScroll: false,
      handleScale: false,
    });
    this.series = chart.addSeries(LineSeries, {
      lineWidth: 2,
      priceLineVisible: false,
      lastValueVisible: false,
      priceFormat: { type: 'custom', minMove: 1, formatter: (value: number) => formatVolumeCompact(value) },
    });
    chart.subscribeCrosshairMove((event: MouseEventParams) => {
      this.hoveredDate.set(event.time === undefined ? null : toDateKey(event.time));
    });
    this.chart = chart;
    this.applyPalette();
    this.followHostSize(host);
  }

  private setData(points: EquityPoint[], start: number): void {
    if (!this.chart || !this.series) {
      return;
    }
    this.series.setData(points.map((point) => ({ time: point.date as Time, value: point.equity })));
    if (this.startLine) {
      this.series.removePriceLine(this.startLine);
    }
    this.startLine = this.series.createPriceLine({
      price: start,
      lineWidth: 1,
      lineStyle: LineStyle.Dashed,
      axisLabelVisible: false,
      title: '',
      color: this.resolve('var(--mat-sys-on-surface-variant)'),
    });
    this.chart.timeScale().fitContent();
  }

  /** The canvas cannot use CSS variables, so the colours are read from the page and passed on. */
  private applyPalette(): void {
    if (!this.chart || !this.series) {
      return;
    }
    const text = this.resolve('var(--mat-sys-on-surface-variant)');
    const grid = this.resolve('var(--mat-sys-outline-variant)');
    this.chart.applyOptions({
      layout: { textColor: text },
      grid: { horzLines: { color: grid } },
      timeScale: { borderColor: grid },
      crosshair: {
        vertLine: { color: text, style: LineStyle.Dashed, labelBackgroundColor: text },
        horzLine: { color: text, style: LineStyle.Dashed, labelBackgroundColor: text },
      },
    });
    this.series.applyOptions({ color: this.resolve('var(--chart-line-1)') });
    this.startLine?.applyOptions({ color: text });
  }

  private resolve(cssColor: string): string {
    const probe = this.document.createElement('span');
    this.host().nativeElement.appendChild(probe);
    probe.style.color = cssColor;
    const color = getComputedStyle(probe).color;
    probe.remove();
    return color;
  }

  /** Resized on the next frame, not inside the observer callback, which browsers report as a loop error. */
  private followHostSize(host: HTMLElement): void {
    const view = this.document.defaultView;
    if (!view || typeof ResizeObserver === 'undefined') {
      return;
    }
    let frame = 0;
    const observer = new ResizeObserver(() => {
      view.cancelAnimationFrame(frame);
      frame = view.requestAnimationFrame(() => {
        if (host.clientWidth > 0 && host.clientHeight > 0) {
          this.chart?.resize(host.clientWidth, host.clientHeight);
          this.chart?.timeScale().fitContent();
        }
      });
    });
    observer.observe(host);
    this.destroyRef.onDestroy(() => {
      view.cancelAnimationFrame(frame);
      observer.disconnect();
    });
  }
}

/** The library reports a day as "yyyy-MM-dd" or as its parts, depending on how it was given. */
function toDateKey(time: Time): string {
  if (typeof time === 'string') {
    return time;
  }
  if (typeof time === 'number') {
    return new Date(time * 1000).toISOString().slice(0, 10);
  }
  return `${time.year}-${String(time.month).padStart(2, '0')}-${String(time.day).padStart(2, '0')}`;
}
