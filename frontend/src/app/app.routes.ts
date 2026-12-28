import { Routes } from '@angular/router';
import { adminGuard, authGuard, guestGuard } from './core/auth/auth.guards';
import { Shell } from './layout/shell/shell';

export const routes: Routes = [
  {
    path: 'login',
    canActivate: [guestGuard],
    title: 'Sign in · StockPulse',
    loadComponent: () => import('./features/auth/login-page').then((m) => m.LoginPage),
  },
  {
    path: 'register',
    canActivate: [guestGuard],
    title: 'Create account · StockPulse',
    loadComponent: () => import('./features/auth/register-page').then((m) => m.RegisterPage),
  },
  {
    path: '',
    component: Shell,
    canActivate: [authGuard],
    children: [
      {
        path: '',
        pathMatch: 'full',
        title: 'Dashboard · StockPulse',
        loadComponent: () => import('./features/dashboard/dashboard-page').then((m) => m.DashboardPage),
      },
      {
        path: 'system',
        title: 'System status · StockPulse',
        loadComponent: () =>
          import('./features/system-status/system-status-page').then((m) => m.SystemStatusPage),
      },
      {
        path: 'stocks',
        title: 'Stocks · StockPulse',
        loadComponent: () => import('./features/stocks/stock-list-page').then((m) => m.StockListPage),
      },
      {
        path: 'stocks/:symbol',
        title: 'Stock · StockPulse',
        loadComponent: () => import('./features/stocks/stock-detail-page').then((m) => m.StockDetailPage),
      },
      {
        path: 'patterns',
        title: 'Candlestick patterns · StockPulse',
        loadComponent: () => import('./features/patterns/pattern-scan-page').then((m) => m.PatternScanPage),
      },
      {
        path: 'screener',
        title: 'Screener · StockPulse',
        loadComponent: () => import('./features/screener/screener-page').then((m) => m.ScreenerPage),
      },
      {
        path: 'scores',
        title: 'Research scores · StockPulse',
        loadComponent: () => import('./features/scores/scores-page').then((m) => m.ScoresPage),
      },
      {
        path: 'research',
        title: 'Research watchlist · StockPulse',
        loadComponent: () => import('./features/research/research-page').then((m) => m.ResearchPage),
      },
      {
        path: 'watchlists',
        title: 'My watchlists · StockPulse',
        loadComponent: () => import('./features/watchlists/watchlists-page').then((m) => m.WatchlistsPage),
      },
      {
        path: 'portfolio',
        title: 'Portfolio · StockPulse',
        loadComponent: () => import('./features/portfolio/portfolio-page').then((m) => m.PortfolioPage),
      },
      {
        path: 'backtests',
        title: 'Backtesting · StockPulse',
        loadComponent: () => import('./features/backtests/backtests-page').then((m) => m.BacktestsPage),
      },
      {
        path: 'profile',
        title: 'Profile · StockPulse',
        loadComponent: () => import('./features/profile/profile-page').then((m) => m.ProfilePage),
      },
      {
        path: 'admin/users',
        canActivate: [adminGuard],
        title: 'Users · StockPulse',
        loadComponent: () => import('./features/admin/users-page').then((m) => m.UsersPage),
      },
      {
        path: 'admin/scoring',
        canActivate: [adminGuard],
        title: 'Scoring · StockPulse',
        loadComponent: () => import('./features/admin/scoring-page').then((m) => m.ScoringPage),
      },
      {
        path: 'admin/analysis',
        canActivate: [adminGuard],
        title: 'Analysis · StockPulse',
        loadComponent: () => import('./features/admin/analysis-page').then((m) => m.AnalysisPage),
      },
      {
        path: 'admin/market-data',
        canActivate: [adminGuard],
        title: 'Market data · StockPulse',
        loadComponent: () => import('./features/admin/market-data-page').then((m) => m.MarketDataPage),
      },
    ],
  },
  { path: '**', redirectTo: '' },
];
