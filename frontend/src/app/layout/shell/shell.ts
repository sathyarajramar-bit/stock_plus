import { BreakpointObserver } from '@angular/cdk/layout';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatDividerModule } from '@angular/material/divider';
import { MatIconModule } from '@angular/material/icon';
import { MatListModule } from '@angular/material/list';
import { MatMenuModule } from '@angular/material/menu';
import { MatSidenavModule } from '@angular/material/sidenav';
import { MatToolbarModule } from '@angular/material/toolbar';
import { MatTooltipModule } from '@angular/material/tooltip';
import { Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { map } from 'rxjs';
import { AuthService } from '../../core/auth/auth.service';
import { SystemInfoStore } from '../../core/system/system-info.store';
import { ThemePreference, ThemeService } from '../../core/theme/theme.service';
import { SampleDataBadge } from '../../shared/components/sample-data-badge/sample-data-badge';

interface NavItem {
  label: string;
  icon: string;
  path: string;
  /** Match the path exactly; needed for the root path, which prefixes every other one. */
  exact: boolean;
  adminOnly?: boolean;
}

interface ThemeOption {
  value: ThemePreference;
  label: string;
  icon: string;
}

/** One entry per module; each phase adds its own as the module is delivered. */
const NAV_ITEMS: NavItem[] = [
  { label: 'Dashboard', icon: 'dashboard', path: '/', exact: true },
  { label: 'Stocks', icon: 'candlestick_chart', path: '/stocks', exact: false },
  { label: 'Patterns', icon: 'query_stats', path: '/patterns', exact: false },
  { label: 'Screener', icon: 'filter_alt', path: '/screener', exact: false },
  { label: 'Scores', icon: 'leaderboard', path: '/scores', exact: false },
  { label: 'Research list', icon: 'fact_check', path: '/research', exact: false },
  { label: 'My watchlists', icon: 'bookmarks', path: '/watchlists', exact: false },
  { label: 'Portfolio', icon: 'account_balance_wallet', path: '/portfolio', exact: false },
  { label: 'Backtesting', icon: 'science', path: '/backtests', exact: false },
  { label: 'Analysis', icon: 'event_repeat', path: '/admin/analysis', exact: false, adminOnly: true },
  { label: 'Scoring', icon: 'tune', path: '/admin/scoring', exact: false, adminOnly: true },
  { label: 'Market data', icon: 'database', path: '/admin/market-data', exact: false, adminOnly: true },
  { label: 'Users', icon: 'group', path: '/admin/users', exact: false, adminOnly: true },
  { label: 'System status', icon: 'monitor_heart', path: '/system', exact: false },
];

/** Below this width the navigation becomes a drawer that opens over the content. */
const COMPACT_LAYOUT = '(max-width: 959.98px)';

@Component({
  selector: 'sp-shell',
  imports: [
    RouterOutlet,
    RouterLink,
    RouterLinkActive,
    MatSidenavModule,
    MatToolbarModule,
    MatListModule,
    MatIconModule,
    MatButtonModule,
    MatMenuModule,
    MatDividerModule,
    MatTooltipModule,
    SampleDataBadge,
  ],
  templateUrl: './shell.html',
  styleUrl: './shell.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Shell {
  private readonly theme = inject(ThemeService);
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  protected readonly system = inject(SystemInfoStore);

  protected readonly user = this.auth.user;
  protected readonly navItems = computed(() => NAV_ITEMS.filter((item) => !item.adminOnly || this.auth.isAdmin()));

  protected readonly themeOptions: ThemeOption[] = [
    { value: 'system', label: 'Match device', icon: 'contrast' },
    { value: 'light', label: 'Light', icon: 'light_mode' },
    { value: 'dark', label: 'Dark', icon: 'dark_mode' },
  ];

  protected readonly themePreference = this.theme.preference;
  protected readonly compact = toSignal(
    inject(BreakpointObserver)
      .observe(COMPACT_LAYOUT)
      .pipe(map((state) => state.matches)),
    { initialValue: false },
  );
  protected readonly drawerOpen = signal(false);

  constructor() {
    this.system.load();
  }

  protected setTheme(preference: ThemePreference): void {
    this.theme.set(preference);
  }

  protected closeDrawer(): void {
    this.drawerOpen.set(false);
  }

  protected signOut(): void {
    this.auth.logout().subscribe();
    void this.router.navigate(['/login']);
  }
}
