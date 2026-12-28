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
  untracked,
  viewChild,
} from '@angular/core';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { MatChipListboxChange, MatChipsModule } from '@angular/material/chips';
import {
  CandlestickSeries,
  ColorType,
  CrosshairMode,
  HistogramSeries,
  IChartApi,
  ISeriesApi,
  ISeriesMarkersPluginApi,
  LineSeries,
  LineStyle,
  MouseEventParams,
  SeriesMarker,
  SeriesType,
  Time,
  createChart,
  createSeriesMarkers,
} from 'lightweight-charts';
import { ThemeService } from '../../../core/theme/theme.service';
import {
  direction,
  formatChange,
  formatChangePercent,
  formatPrice,
  formatVolumeCompact,
} from '../../format/market-format';

/** One day of prices, as the chart needs it. */
export interface ChartCandle {
  /** yyyy-MM-dd */
  date: string;
  open: number;
  high: number;
  low: number;
  close: number;
  volume: number;
}

/** One day of indicator values; null where the history is too short for a value. */
export interface ChartIndicatorPoint {
  /** yyyy-MM-dd */
  date: string;
  sma20: number | null;
  sma50: number | null;
  sma200: number | null;
  bollingerUpper: number | null;
  bollingerLower: number | null;
  rsi14: number | null;
  macd: number | null;
  macdSignal: number | null;
  macdHistogram: number | null;
  stochasticK: number | null;
  stochasticD: number | null;
  atr14: number | null;
}

/** A candlestick pattern to mark on the day it completed. */
export interface ChartPattern {
  /** Day of the pattern's last candle, yyyy-MM-dd. */
  date: string;
  name: string;
  /** How the pattern is traditionally read. */
  direction: 'BULLISH' | 'BEARISH' | 'NEUTRAL';
}

/** Lines drawn over the candles. */
export type Overlay = 'sma20' | 'sma50' | 'sma200' | 'bollinger';
/** What the third pane shows. */
export type Oscillator = 'none' | 'rsi' | 'macd' | 'stochastic' | 'atr';

type Swatch = 'line-1' | 'line-2' | 'line-3' | 'band' | 'bars';

interface OverlayOption {
  id: Overlay;
  label: string;
  swatch: Swatch;
}

interface OscillatorOption {
  id: Oscillator;
  label: string;
  name: string;
}

interface ReadoutValue {
  label: string;
  value: string;
  swatch: Swatch;
}

interface Readout {
  date: string;
  candle: ChartCandle;
  /** Close compared with the close of the day before; null for the first day shown. */
  change: number | null;
  changePercent: number | null;
}

interface Palette {
  text: string;
  grid: string;
  border: string;
  surface: string;
  up: string;
  down: string;
  volume: string;
  line1: string;
  line2: string;
  line3: string;
  band: string;
}

const OVERLAYS: OverlayOption[] = [
  { id: 'sma20', label: 'SMA 20', swatch: 'line-1' },
  { id: 'sma50', label: 'SMA 50', swatch: 'line-2' },
  { id: 'sma200', label: 'SMA 200', swatch: 'line-3' },
  { id: 'bollinger', label: 'Bollinger Bands', swatch: 'band' },
];

const OSCILLATORS: OscillatorOption[] = [
  { id: 'none', label: 'None', name: 'No indicator pane' },
  { id: 'rsi', label: 'RSI', name: 'Relative Strength Index' },
  { id: 'macd', label: 'MACD', name: 'Moving Average Convergence Divergence' },
  { id: 'stochastic', label: 'Stochastic', name: 'Stochastic oscillator' },
  { id: 'atr', label: 'ATR', name: 'Average True Range' },
];

/** The mark of each reading, the same in the chart, the readout and the key. */
const PATTERN_GLYPHS: Record<ChartPattern['direction'], string> = { BULLISH: '\u2191', BEARISH: '\u2193', NEUTRAL: '\u25CF' };

const PRICE_PANE = 0;
const VOLUME_PANE = 1;
const OSCILLATOR_PANE = 2;

const DATE_FORMAT = new Intl.DateTimeFormat('en-IN', { day: 'numeric', month: 'short', year: 'numeric', timeZone: 'UTC' });
const TWO_DECIMALS = new Intl.NumberFormat('en-IN', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
const formatPlain = (value: number): string => TWO_DECIMALS.format(value).replace('-', '\u2212');

/**
 * Daily candlesticks with optional indicator lines, the traded volume in its
 * own pane underneath, and an optional third pane for one oscillator. Every
 * measure keeps its own scale; nothing shares an axis with a different unit.
 *
 * A rising day (close at or above open) is drawn hollow and a falling day
 * filled. Green and red are added on top, but the shape alone tells the two
 * apart, which matters to the many readers who cannot separate red from green.
 * The exact figures of the day under the pointer are shown above the chart,
 * and every line on the chart is named in the key below it.
 *
 * Candlestick patterns are marked on the day they completed. The mark's shape
 * and place tell how the pattern is traditionally read: an arrow pointing up
 * below the candle, an arrow pointing down above it, a dot for a neutral
 * pattern. All marks share one neutral colour.
 */
@Component({
  selector: 'sp-price-chart',
  imports: [MatChipsModule, MatButtonToggleModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (hasIndicators() || hasPatterns()) {
      <div class="controls">
        @if (hasIndicators()) {
        <div class="controls__group">
          <span class="controls__label" id="overlay-label">On the price chart</span>
          <mat-chip-listbox multiple aria-labelledby="overlay-label" (change)="onOverlaysChange($event)">
            @for (option of overlayOptions; track option.id) {
              <mat-chip-option [value]="option.id" [selected]="overlays().has(option.id)">
                {{ option.label }}
              </mat-chip-option>
            }
          </mat-chip-listbox>
        </div>
        <div class="controls__group">
          <span class="controls__label" id="oscillator-label">Indicator pane</span>
          <mat-button-toggle-group
            [value]="oscillator()"
            (change)="oscillator.set($event.value)"
            hideSingleSelectionIndicator
            aria-labelledby="oscillator-label"
          >
            @for (option of oscillatorOptions; track option.id) {
              <mat-button-toggle [value]="option.id" [attr.aria-label]="option.name">{{ option.label }}</mat-button-toggle>
            }
          </mat-button-toggle-group>
        </div>
        }
        @if (hasPatterns()) {
          <div class="controls__group">
            <span class="controls__label" id="marker-label">Marks</span>
            <mat-chip-listbox aria-labelledby="marker-label" (change)="showPatterns.set(!!$event.value)">
              <mat-chip-option value="patterns" [selected]="showPatterns()">Candlestick patterns</mat-chip-option>
            </mat-chip-listbox>
          </div>
        }
      </div>
    }

    <div class="readout tabular" aria-live="off">
      @if (readout(); as r) {
        <span class="readout__date">{{ r.date }}</span>
        <span><abbr title="Open">O</abbr> {{ price(r.candle.open) }}</span>
        <span><abbr title="High">H</abbr> {{ price(r.candle.high) }}</span>
        <span><abbr title="Low">L</abbr> {{ price(r.candle.low) }}</span>
        <span><abbr title="Close">C</abbr> {{ price(r.candle.close) }}</span>
        @if (r.change !== null) {
          <span class="readout__change" [attr.data-direction]="dir(r.change)">
            {{ change(r.change) }} ({{ changePercent(r.changePercent) }})
          </span>
        }
        <span><abbr title="Volume">Vol</abbr> {{ volume(r.candle.volume) }}</span>
      }
    </div>
    @if (indicatorReadout().length) {
      <div class="readout readout--indicators tabular" aria-live="off">
        @for (item of indicatorReadout(); track item.label) {
          <span class="readout__item">
            <i class="swatch" [attr.data-swatch]="item.swatch" aria-hidden="true"></i>
            <span class="readout__name">{{ item.label }}</span> {{ item.value }}
          </span>
        }
      </div>
    }

    @if (patternsShown()) {
      <div class="readout readout--patterns" aria-live="off">
        <span class="readout__name">Patterns completed on this day:</span>
        @for (item of patternReadout(); track item.name) {
          <span class="readout__item"><span class="mark" aria-hidden="true">{{ glyph(item.direction) }}</span>{{ item.name }}</span>
        } @empty {
          <span>none</span>
        }
      </div>
    }

    <div
      #host
      class="chart"
      [class.chart--with-oscillator]="oscillator() !== 'none'"
      role="img"
      [attr.aria-label]="summary()"
    ></div>

    <div class="key" aria-hidden="true">
      <span><i class="swatch" data-swatch="up"></i>Close at or above open</span>
      <span><i class="swatch" data-swatch="down"></i>Close below open</span>
      <span><i class="swatch" data-swatch="bars"></i>Volume (second pane)</span>
      @if (patternsShown()) {
        <span><span class="mark">{{ glyph('BULLISH') }}</span>Pattern read as bullish</span>
        <span><span class="mark">{{ glyph('BEARISH') }}</span>Pattern read as bearish</span>
        <span><span class="mark">{{ glyph('NEUTRAL') }}</span>Neutral pattern</span>
      }
    </div>
  `,
  styles: `
    :host {
      display: block;

      // Chart marks. The dark values are stepped for a dark surface, not the text colours reused.
      --chart-up: light-dark(#12813f, #1fa35c);
      --chart-down: light-dark(#c62828, #e5484d);
      --chart-volume: light-dark(#8a93a6, #6b7386);
      // Indicator lines, always in this order: a line keeps its colour whatever else is shown.
      --chart-line-1: light-dark(#257de0, #338ced);
      --chart-line-2: light-dark(#f47230, #e76624);
      --chart-line-3: light-dark(#00b894, #00a888);
      --chart-band: light-dark(#666666, #9c9c9c);
    }

    .controls {
      display: flex;
      flex-wrap: wrap;
      gap: 12px 32px;
      margin-bottom: 14px;
    }

    .controls__group {
      display: flex;
      flex-direction: column;
      gap: 6px;
      min-width: 0;
    }

    .controls__label {
      color: var(--mat-sys-on-surface-variant);
      font: var(--mat-sys-label-medium);
    }

    mat-button-toggle-group {
      max-width: 100%;
      overflow-x: auto;
    }

    .readout {
      display: flex;
      flex-wrap: wrap;
      gap: 4px 14px;
      min-height: 20px;
      margin-bottom: 8px;
      color: var(--mat-sys-on-surface);
      font: var(--mat-sys-body-small);
    }

    .readout--indicators,
    .readout--patterns {
      margin-top: -4px;
    }

    .mark {
      width: 14px;
      color: var(--mat-sys-on-surface-variant);
      font-size: 13px;
      font-weight: 700;
      line-height: 1;
      text-align: center;
    }

    .readout__date {
      font-weight: 600;
    }

    .readout__item {
      display: inline-flex;
      align-items: center;
      gap: 5px;
      white-space: nowrap;
    }

    abbr,
    .readout__name {
      color: var(--mat-sys-on-surface-variant);
      text-decoration: none;
    }

    .readout__change[data-direction='up'] {
      color: var(--sp-gain);
    }

    .readout__change[data-direction='down'] {
      color: var(--sp-loss);
    }

    .chart {
      height: 420px;
    }

    .chart--with-oscillator {
      height: 540px;
    }

    @media (max-width: 599.98px) {
      .chart {
        height: 340px;
      }

      .chart--with-oscillator {
        height: 450px;
      }
    }

    .key {
      display: flex;
      flex-wrap: wrap;
      gap: 4px 16px;
      margin-top: 8px;
      color: var(--mat-sys-on-surface-variant);
      font: var(--mat-sys-body-small);
    }

    .key span {
      display: inline-flex;
      align-items: center;
      gap: 6px;
    }

    .swatch {
      box-sizing: border-box;
      flex: none;
      width: 14px;
      height: 0;
      border-top: 2px solid var(--chart-line-1);
    }

    .swatch[data-swatch='line-2'] {
      border-top-color: var(--chart-line-2);
    }

    .swatch[data-swatch='line-3'] {
      border-top-color: var(--chart-line-3);
    }

    .swatch[data-swatch='band'] {
      border-top: 2px dashed var(--chart-band);
    }

    .swatch[data-swatch='bars'] {
      width: 9px;
      height: 9px;
      border: 0;
      background: var(--chart-volume);
    }

    .swatch[data-swatch='up'] {
      width: 9px;
      height: 14px;
      border: 1.5px solid var(--chart-up);
      border-radius: 1px;
    }

    .swatch[data-swatch='down'] {
      width: 9px;
      height: 14px;
      border: 0;
      border-radius: 1px;
      background: var(--chart-down);
    }
  `,
})
export class PriceChart {
  /** Oldest first, one entry per trading day. */
  readonly candles = input.required<ChartCandle[]>();
  /** Indicator values for the same days; without them the indicator controls are hidden. */
  readonly indicators = input<ChartIndicatorPoint[]>([]);
  /** Candlestick patterns of the same days; without them the pattern control is hidden. */
  readonly patterns = input<ChartPattern[]>([]);
  /** Used in the description for screen readers, e.g. "INFY". */
  readonly label = input('');

  protected readonly overlayOptions = OVERLAYS;
  protected readonly oscillatorOptions = OSCILLATORS;
  protected readonly overlays = signal<ReadonlySet<Overlay>>(new Set<Overlay>(['sma20', 'sma50']));
  protected readonly oscillator = signal<Oscillator>('none');
  protected readonly hasIndicators = computed(() => this.indicators().length > 0);
  protected readonly showPatterns = signal(true);
  protected readonly hasPatterns = computed(() => this.patterns().length > 0);
  protected readonly patternsShown = computed(() => this.hasPatterns() && this.showPatterns());

  private readonly host = viewChild.required<ElementRef<HTMLElement>>('host');
  private readonly document = inject(DOCUMENT);
  private readonly theme = inject(ThemeService);
  private readonly destroyRef = inject(DestroyRef);

  private chart: IChartApi | null = null;
  private candleSeries: ISeriesApi<'Candlestick'> | null = null;
  private volumeSeries: ISeriesApi<'Histogram'> | null = null;
  /** Indicator series currently on the chart; rebuilt whenever the selection or the data changes. */
  private indicatorSeries: ISeriesApi<SeriesType>[] = [];
  private patternMarkers: ISeriesMarkersPluginApi<Time> | null = null;
  private readonly ready = signal(false);

  /** Day under the pointer; null while the pointer is elsewhere. */
  private readonly hoveredDate = signal<string | null>(null);

  private readonly readouts = computed(() => {
    const byDate = new Map<string, Readout>();
    let previous: ChartCandle | null = null;
    for (const candle of this.candles()) {
      const change = previous ? candle.close - previous.close : null;
      byDate.set(candle.date, {
        date: DATE_FORMAT.format(new Date(`${candle.date}T00:00:00Z`)),
        candle,
        change,
        changePercent: previous && change !== null ? (change / previous.close) * 100 : null,
      });
      previous = candle;
    }
    return byDate;
  });

  private readonly indicatorsByDate = computed(
    () => new Map(this.indicators().map((point) => [point.date, point] as const)),
  );

  private readonly patternsByDate = computed(() => {
    const byDate = new Map<string, ChartPattern[]>();
    for (const pattern of this.patterns()) {
      const sameDay = byDate.get(pattern.date);
      if (sameDay) {
        sameDay.push(pattern);
      } else {
        byDate.set(pattern.date, [pattern]);
      }
    }
    return byDate;
  });

  /** The day whose figures are shown: the hovered one, or the most recent. */
  private readonly shownDate = computed<string | null>(() => {
    const hovered = this.hoveredDate();
    if (hovered && this.readouts().has(hovered)) {
      return hovered;
    }
    const candles = this.candles();
    return candles.length ? candles[candles.length - 1].date : null;
  });

  protected readonly readout = computed<Readout | null>(() => {
    const date = this.shownDate();
    return (date && this.readouts().get(date)) || null;
  });

  /** The selected indicators' values on the shown day; every line on the chart is named here. */
  protected readonly indicatorReadout = computed<ReadoutValue[]>(() => {
    if (!this.hasIndicators()) {
      return [];
    }
    const date = this.shownDate();
    const point = date ? this.indicatorsByDate().get(date) : undefined;
    const value = (raw: number | null | undefined, format: (v: number) => string) =>
      raw === null || raw === undefined ? '\u2014' : format(raw);
    const items: ReadoutValue[] = [];
    const overlays = this.overlays();

    if (overlays.has('sma20')) {
      items.push({ label: 'SMA 20', value: value(point?.sma20, formatPrice), swatch: 'line-1' });
    }
    if (overlays.has('sma50')) {
      items.push({ label: 'SMA 50', value: value(point?.sma50, formatPrice), swatch: 'line-2' });
    }
    if (overlays.has('sma200')) {
      items.push({ label: 'SMA 200', value: value(point?.sma200, formatPrice), swatch: 'line-3' });
    }
    if (overlays.has('bollinger')) {
      items.push({
        label: 'Bollinger',
        value: `${value(point?.bollingerLower, formatPrice)} to ${value(point?.bollingerUpper, formatPrice)}`,
        swatch: 'band',
      });
    }
    switch (this.oscillator()) {
      case 'rsi':
        items.push({ label: 'RSI 14', value: value(point?.rsi14, formatPlain), swatch: 'line-1' });
        break;
      case 'macd':
        items.push({ label: 'MACD', value: value(point?.macd, formatPlain), swatch: 'line-1' });
        items.push({ label: 'Signal', value: value(point?.macdSignal, formatPlain), swatch: 'line-2' });
        items.push({ label: 'Histogram', value: value(point?.macdHistogram, formatPlain), swatch: 'bars' });
        break;
      case 'stochastic':
        items.push({ label: '%K', value: value(point?.stochasticK, formatPlain), swatch: 'line-1' });
        items.push({ label: '%D', value: value(point?.stochasticD, formatPlain), swatch: 'line-2' });
        break;
      case 'atr':
        items.push({ label: 'ATR 14', value: value(point?.atr14, formatPrice), swatch: 'line-1' });
        break;
      case 'none':
        break;
    }
    return items;
  });

  /** The patterns that completed on the shown day. */
  protected readonly patternReadout = computed<ChartPattern[]>(() => {
    const date = this.shownDate();
    return (date && this.patternsByDate().get(date)) || [];
  });

  protected readonly summary = computed(() => {
    const candles = this.candles();
    if (!candles.length) {
      return 'Price chart without data';
    }
    const first = candles[0];
    const last = candles[candles.length - 1];
    const name = this.label() ? `${this.label()} ` : '';
    const shown = this.indicatorReadout().map((item) => `${item.label} ${item.value}`);
    return (
      `${name}daily candlestick chart with volume, ${candles.length} trading days from ${first.date} to ${last.date}. ` +
      `Latest close ${formatPrice(last.close)}. ` +
      (shown.length ? `Indicators shown: ${shown.join(', ')}. ` : '') +
      (this.patternsShown() ? `${this.patterns().length} candlestick patterns are marked. ` : '') +
      'The same figures are in the tables on this page.'
    );
  });

  protected readonly price = formatPrice;
  protected readonly change = formatChange;
  protected readonly changePercent = formatChangePercent;
  protected readonly volume = formatVolumeCompact;
  protected readonly dir = direction;
  protected readonly glyph = (reading: ChartPattern['direction']): string => PATTERN_GLYPHS[reading];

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
      const candles = this.candles();
      if (this.ready()) {
        this.setData(candles);
      }
    });

    effect(() => {
      const indicators = this.indicators();
      const overlays = this.overlays();
      const oscillator = this.oscillator();
      if (this.ready()) {
        this.rebuildIndicatorSeries(indicators, overlays, oscillator);
      }
    });

    effect(() => {
      // The marks belong to candles, so they are set again whenever the candles change.
      const candles = this.candles();
      const patterns = this.patternsShown() ? this.patterns() : [];
      if (this.ready()) {
        this.setPatternMarkers(candles, patterns);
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

  protected onOverlaysChange(event: MatChipListboxChange): void {
    this.overlays.set(new Set<Overlay>((event.value as Overlay[] | undefined) ?? []));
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
        panes: { enableResize: false },
      },
      grid: { vertLines: { visible: false } },
      rightPriceScale: { borderVisible: false },
      timeScale: { rightOffset: 2, minBarSpacing: 1 },
      crosshair: { mode: CrosshairMode.Normal },
      localization: { locale: 'en-IN' },
    });

    this.candleSeries = chart.addSeries(
      CandlestickSeries,
      {
        priceLineVisible: false,
        // The latest close is in the readout above; a tag on a hollow candle would be unreadable.
        lastValueVisible: false,
        priceFormat: { type: 'custom', minMove: 0.05, formatter: (value: number) => formatPrice(value) },
      },
      PRICE_PANE,
    );
    this.volumeSeries = chart.addSeries(
      HistogramSeries,
      {
        priceFormat: { type: 'custom', minMove: 1, formatter: (value: number) => formatVolumeCompact(value) },
        priceLineVisible: false,
        lastValueVisible: false,
      },
      VOLUME_PANE,
    );

    chart.subscribeCrosshairMove((event: MouseEventParams) => {
      this.hoveredDate.set(event.time === undefined ? null : toDateKey(event.time));
    });

    this.chart = chart;
    this.applyPalette();
    this.sizePanes();
    this.followHostSize(host);
  }

  /**
   * Keeps the chart as large as its container. The resize is done on the next
   * frame, not inside the observer callback: resizing there changes the layout
   * again within the same frame, which browsers report as a ResizeObserver loop error.
   */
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
        }
      });
    });
    observer.observe(host);
    this.destroyRef.onDestroy(() => {
      observer.disconnect();
      view.cancelAnimationFrame(frame);
    });
  }

  private setData(candles: ChartCandle[]): void {
    if (!this.chart || !this.candleSeries || !this.volumeSeries) {
      return;
    }
    this.hoveredDate.set(null);
    this.candleSeries.setData(
      candles.map((c) => ({ time: c.date, open: c.open, high: c.high, low: c.low, close: c.close })),
    );
    this.volumeSeries.setData(candles.map((c) => ({ time: c.date, value: c.volume })));
    this.chart.timeScale().fitContent();
  }

  /**
   * Marks each pattern on the candle that completed it. The reading is told by
   * shape and place, so one neutral colour serves all marks; the pattern's name
   * is in the readout above the chart and in the table on the page.
   */
  private setPatternMarkers(candles: ChartCandle[], patterns: ChartPattern[]): void {
    if (!this.candleSeries) {
      return;
    }
    const days = new Set(candles.map((candle) => candle.date));
    const color = this.readPalette().text;
    const markers: SeriesMarker<Time>[] = patterns
      .filter((pattern) => days.has(pattern.date))
      .sort((a, b) => a.date.localeCompare(b.date))
      .map((pattern) => ({
        time: pattern.date,
        position: pattern.direction === 'BULLISH' ? ('belowBar' as const) : ('aboveBar' as const),
        shape:
          pattern.direction === 'BULLISH'
            ? ('arrowUp' as const)
            : pattern.direction === 'BEARISH'
              ? ('arrowDown' as const)
              : ('circle' as const),
        color,
        // Small, so that the marks do not hide the candles when many days are shown.
        size: 0.7,
      }));
    if (this.patternMarkers) {
      this.patternMarkers.setMarkers(markers);
    } else {
      this.patternMarkers = createSeriesMarkers(this.candleSeries, markers);
    }
  }

  /**
   * Removes the indicator series and adds the selected ones again. Simple, and
   * fast enough: it happens on a click or when a new range arrives, not while
   * the pointer moves.
   */
  private rebuildIndicatorSeries(
    points: ChartIndicatorPoint[],
    overlays: ReadonlySet<Overlay>,
    oscillator: Oscillator,
  ): void {
    const chart = this.chart;
    if (!chart) {
      return;
    }
    for (const series of this.indicatorSeries) {
      chart.removeSeries(series);
    }
    this.indicatorSeries = [];
    if (!points.length) {
      this.sizePanes();
      return;
    }
    const palette = this.readPalette();
    const priceFormat = { type: 'custom' as const, minMove: 0.01, formatter: (value: number) => formatPrice(value) };
    const plainFormat = { type: 'custom' as const, minMove: 0.01, formatter: formatPlain };

    const line = (
      pick: (point: ChartIndicatorPoint) => number | null,
      color: string,
      pane: number,
      format: typeof priceFormat,
      dashed = false,
    ): ISeriesApi<'Line'> => {
      const series = chart.addSeries(
        LineSeries,
        {
          color,
          lineWidth: dashed ? 1 : 2,
          lineStyle: dashed ? LineStyle.Dashed : LineStyle.Solid,
          priceLineVisible: false,
          lastValueVisible: false,
          crosshairMarkerRadius: 3,
          priceFormat: format,
        },
        pane,
      );
      series.setData(
        points.flatMap((point) => {
          const value = pick(point);
          return value === null ? [] : [{ time: point.date, value }];
        }),
      );
      this.indicatorSeries.push(series);
      return series;
    };
    /** A level drawn across the pane, such as RSI 70. */
    const level = (series: ISeriesApi<'Line'>, price: number): void => {
      series.createPriceLine({
        price,
        color: palette.band,
        lineWidth: 1,
        lineStyle: LineStyle.Dotted,
        axisLabelVisible: true,
        title: '',
      });
    };

    if (overlays.has('sma20')) {
      line((p) => p.sma20, palette.line1, PRICE_PANE, priceFormat);
    }
    if (overlays.has('sma50')) {
      line((p) => p.sma50, palette.line2, PRICE_PANE, priceFormat);
    }
    if (overlays.has('sma200')) {
      line((p) => p.sma200, palette.line3, PRICE_PANE, priceFormat);
    }
    if (overlays.has('bollinger')) {
      line((p) => p.bollingerUpper, palette.band, PRICE_PANE, priceFormat, true);
      line((p) => p.bollingerLower, palette.band, PRICE_PANE, priceFormat, true);
    }

    switch (oscillator) {
      case 'rsi': {
        const rsi = line((p) => p.rsi14, palette.line1, OSCILLATOR_PANE, plainFormat);
        level(rsi, 70);
        level(rsi, 30);
        break;
      }
      case 'macd': {
        const histogram = chart.addSeries(
          HistogramSeries,
          { color: palette.volume, priceLineVisible: false, lastValueVisible: false, priceFormat: plainFormat },
          OSCILLATOR_PANE,
        );
        histogram.setData(
          points.flatMap((p) => (p.macdHistogram === null ? [] : [{ time: p.date, value: p.macdHistogram }])),
        );
        this.indicatorSeries.push(histogram);
        line((p) => p.macd, palette.line1, OSCILLATOR_PANE, plainFormat);
        line((p) => p.macdSignal, palette.line2, OSCILLATOR_PANE, plainFormat);
        break;
      }
      case 'stochastic': {
        const k = line((p) => p.stochasticK, palette.line1, OSCILLATOR_PANE, plainFormat);
        line((p) => p.stochasticD, palette.line2, OSCILLATOR_PANE, plainFormat);
        level(k, 80);
        level(k, 20);
        break;
      }
      case 'atr':
        line((p) => p.atr14, palette.line1, OSCILLATOR_PANE, priceFormat);
        break;
      case 'none':
        break;
    }
    this.sizePanes();
  }

  /** Price gets most of the height; volume and the oscillator share the rest. */
  private sizePanes(): void {
    const panes = this.chart?.panes() ?? [];
    panes[PRICE_PANE]?.setStretchFactor(4);
    panes[VOLUME_PANE]?.setStretchFactor(1);
    panes[OSCILLATOR_PANE]?.setStretchFactor(1.6);
  }

  /** The canvas cannot use CSS variables, so the colours are read from the page and passed on. */
  private applyPalette(): void {
    if (!this.chart || !this.candleSeries || !this.volumeSeries) {
      return;
    }
    const palette = this.readPalette();
    this.chart.applyOptions({
      layout: { textColor: palette.text, panes: { separatorColor: palette.border } },
      grid: { horzLines: { color: palette.grid } },
      timeScale: { borderColor: palette.border },
      crosshair: {
        vertLine: { color: palette.text, style: LineStyle.Dashed, labelBackgroundColor: palette.text },
        horzLine: { color: palette.text, style: LineStyle.Dashed, labelBackgroundColor: palette.text },
      },
    });
    this.candleSeries.applyOptions({
      // Hollow when rising: the body takes the colour of the card behind it.
      upColor: palette.surface,
      borderUpColor: palette.up,
      wickUpColor: palette.up,
      downColor: palette.down,
      borderDownColor: palette.down,
      wickDownColor: palette.down,
    });
    this.volumeSeries.applyOptions({ color: palette.volume });
    // Untracked: the caller reacts to the theme only; data and selection have their own effect.
    untracked(() => {
      this.rebuildIndicatorSeries(this.indicators(), this.overlays(), this.oscillator());
      this.setPatternMarkers(this.candles(), this.patternsShown() ? this.patterns() : []);
    });
  }

  private readPalette(): Palette {
    const host = this.host().nativeElement;
    const probe = this.document.createElement('span');
    host.appendChild(probe);
    const resolve = (cssColor: string): string => {
      probe.style.color = cssColor;
      return getComputedStyle(probe).color;
    };
    const palette: Palette = {
      text: resolve('var(--mat-sys-on-surface-variant)'),
      grid: resolve('var(--mat-sys-outline-variant)'),
      border: resolve('var(--mat-sys-outline-variant)'),
      surface: resolve('var(--sp-card-bg)'),
      up: resolve('var(--chart-up)'),
      down: resolve('var(--chart-down)'),
      volume: resolve('var(--chart-volume)'),
      line1: resolve('var(--chart-line-1)'),
      line2: resolve('var(--chart-line-2)'),
      line3: resolve('var(--chart-line-3)'),
      band: resolve('var(--chart-band)'),
    };
    probe.remove();
    return palette;
  }
}

/** The library reports a day either as the string it was given or as year, month and day. */
function toDateKey(time: Time): string | null {
  if (typeof time === 'string') {
    return time.slice(0, 10);
  }
  if (typeof time === 'number') {
    return new Date(time * 1000).toISOString().slice(0, 10);
  }
  const pad = (value: number) => String(value).padStart(2, '0');
  return `${time.year}-${pad(time.month)}-${pad(time.day)}`;
}
