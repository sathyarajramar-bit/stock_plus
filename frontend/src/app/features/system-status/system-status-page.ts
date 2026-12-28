import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { SystemInfoStore } from '../../core/system/system-info.store';

interface StatusItem {
  label: string;
  value: string;
  hint: string;
}

@Component({
  selector: 'sp-system-status-page',
  imports: [DatePipe, MatButtonModule, MatIconModule, MatProgressBarModule],
  templateUrl: './system-status-page.html',
  styleUrl: './system-status-page.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SystemStatusPage {
  protected readonly system = inject(SystemInfoStore);

  protected readonly items = computed<StatusItem[]>(() => {
    const info = this.system.info();
    if (!info) {
      return [];
    }
    return [
      { label: 'Application version', value: info.version, hint: 'Build running on the server' },
      {
        label: 'Database schema',
        value: info.schemaVersion ? `v${info.schemaVersion}` : 'Not migrated',
        hint: 'Latest applied migration',
      },
      {
        label: 'Market data source',
        value: info.sampleData ? 'Sample data' : info.marketDataProvider,
        hint: info.sampleData ? 'Generated prices, not real market data' : 'Configured data provider',
      },
      { label: 'Exchange time zone', value: info.marketZone, hint: 'Used for trading dates and schedules' },
    ];
  });

  protected retry(): void {
    this.system.load();
  }
}
