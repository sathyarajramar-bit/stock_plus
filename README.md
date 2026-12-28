# StockPulse

Stock market research and analysis platform for Indian equities (NSE first).

StockPulse is a research tool. Its analysis is based on historical data and technical
indicators, is not investment advice, and does not guarantee any return. Unless a real market
data provider is configured it runs on generated **sample data**, and says so in the UI
and in the API (`sampleData: true`).

## Layout

| Folder | Contents |
|---|---|
| `backend/` | Spring Boot 4.2 modular monolith, Java 21, PostgreSQL, Flyway |
| `frontend/` | Angular 22 single-page app, Angular Material |
| `docker-compose.yml`, `.env.example` | The database alone, or the whole application in containers |
| `.github/workflows/ci.yml` | Build and tests on every push |

## Prerequisites

- JDK 21 (`JAVA_HOME` must point to it) and Maven 3.9+
- Node.js 22+ and npm

No database installation is needed for development: the backend's local launcher and its
integration tests start a real PostgreSQL from bundled binaries.

## Run locally

```
cd backend
mvn spring-boot:test-run        # API on http://localhost:8080, database in backend/.localdb

cd frontend
npm install
npm start                       # UI on http://localhost:4200, /api is proxied to :8080
```

- The local launcher creates an administrator in its own database and prints the sign-in details at
  start-up (`admin@stockpulse.local`). Register any other account from the sign-in screen.
- API documentation: http://localhost:8080/swagger-ui.html (use **Authorize** with an access token)
- Health: http://localhost:8080/actuator/health
- Delete `backend/.localdb` to start again from an empty database.

### With an external PostgreSQL

Set `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` and `JWT_SECRET`, then run `mvn spring-boot:run`.
On a machine with Docker, `docker compose up -d postgres` (with `DB_PASSWORD` in a `.env` file)
provides the database on port 5432. To run everything in containers see *Running in containers*.

### Configuration

| Variable | Required | Purpose |
|---|---|---|
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | yes | PostgreSQL connection |
| `JWT_SECRET` | yes | Base64 of at least 32 random bytes; signs access tokens. The application does not start without it. |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD` | no | Creates this administrator at start-up if no user has the email. Password of 12+ characters. |
| `MARKET_DATA_PROVIDER` | no | `mock` (default) serves sample data; `bhavcopy` reads real end-of-day files (see *Stocks and market data*) |
| `BHAVCOPY_DIR`, `BHAVCOPY_SYMBOLS` | with `bhavcopy` | Directory of the end-of-day files; optional comma-separated symbols to track |
| `MARKET_DATA_SYNC_ON_STARTUP` | no | `true` runs a market data sync in the background at start-up. Default `false`; the local development launcher turns it on. |
| `CACHE_STORE` | no | `memory` (default) or `redis`; with `redis` also `REDIS_HOST`, `REDIS_PORT`, `REDIS_PASSWORD`, and `REDIS_HEALTH=true` to include Redis in the health check |
| `REFRESH_COOKIE_SECURE` | no | Default `true`: the web app's refresh cookie is sent over HTTPS only. `false` only for plain-HTTP development. |
| `AUTH_REQUESTS_PER_MINUTE` | no | Sign-in, registration and token requests allowed per client address in a minute. Default 30; 0 for no limit. |
| `FORWARD_HEADERS_STRATEGY` | behind a proxy | `native` takes the client's address and scheme from the proxy's `X-Forwarded-*` headers. Default `none`. |
| `API_DOCS_ENABLED` | no | Default `true`; `false` removes Swagger UI and the API description |
| `DAILY_ANALYSIS_ENABLED`, `DAILY_ANALYSIS_CRON` | no | The scheduled daily run (default: weekdays 18:30 exchange time) |

Generate a secret with `openssl rand -base64 32`. Changing it signs every user out once their
current access token is refused; their sessions continue through the refresh token.

## Authentication

- `POST /api/v1/auth/register`, `/login`, `/refresh`, `/logout`; `GET|PUT /api/v1/users/me`,
  `PUT /api/v1/users/me/password`; `GET /api/v1/admin/users`, `PUT /api/v1/admin/users/{id}/status`.
- Sign-in returns a short-lived **access token** (JWT, 15 minutes) and a **refresh token** (14 days).
  Send the access token as `Authorization: Bearer <token>`.
- A refresh token works once: `/refresh` returns a new pair. Presenting a used token again ends all
  of that user's sessions, because it means the token was copied.
- Five wrong passwords in a row lock an account for 15 minutes.
- The refresh token travels in one of two ways, chosen by the client:
  - **API clients** (a mobile app, a script) get it in the response body and send it in the body of
    `/refresh` and `/logout`. This is the default.
  - **Web pages** send the header `X-Refresh-Token-Transport: cookie` and get it as a cookie that is
    HttpOnly (no script can read it), `SameSite=Strict`, sent over HTTPS only and only to
    `/api/v1/auth`. The body then never contains it. The cookie is honoured only together with that
    header, which another site cannot send. The StockPulse web app works this way: it keeps no
    token in browser storage, and the access token lives in memory only.
- The sign-in endpoints accept 30 requests a minute per client address (`429 TOO_MANY_REQUESTS`
  with `Retry-After` beyond that). The count is kept per application instance.
- Changing the password, or an administrator disabling the account, ends all sessions. An access
  token already issued keeps working until it expires.

## Stocks and market data

Prices reach the application only through a `MarketDataProvider` (`backend/.../marketdata/provider`). The
provider named by `MARKET_DATA_PROVIDER` is used; an unknown name stops the application at start-up. Adding a
vendor means adding one implementation of that interface.

**The built-in `mock` provider serves generated sample data.** It lists 33 real NSE symbols so that screens are
recognisable, but every price and volume is invented by a reproducible random walk and has no relation to the
real price of any stock. Rows from it are stored with `data_source = 'mock'`, the API flags them with
`sampleData: true`, and every screen that shows them carries a "Sample data" badge.

**The `bhavcopy` provider reads real end-of-day data** from the daily files ("bhavcopy") that the
NSE publishes. StockPulse does not download them: whoever runs it obtains the files under the
exchange's terms of use and puts them into the directory named by `BHAVCOPY_DIR`, one file per
trading day, as `.csv` or as a `.zip` holding the CSV, with the day as `yyyyMMdd` in the file name.

- Only the series `EQ` is read. The stock list is that of the newest file, or the symbols in
  `BHAVCOPY_SYMBOLS` that appear in it. Without that list every equity of the exchange is tracked
  (a few thousand), which the screens and the daily analysis are not yet sized for; start with a list.
- A day without a file, and a stock absent from a file, have no data for that day. Nothing is
  filled in. A file whose rows are for another day than its name says, or that lacks a needed
  column, is refused as a whole with a message naming the problem.
- The files carry no sector, so stocks from this provider have none, and sector views stay empty.
  Prices are as traded: not adjusted for splits, bonuses or dividends.
- The column headers default to those of the exchanges' common end-of-day format (`TradDt`,
  `TckrSymb`, `SctySrs`, `FinInstrmNm`, `ISIN`, `OpnPric`, `HghPric`, `LwPric`, `ClsPric`,
  `TtlTradgVol`, dates as `yyyy-MM-dd`). **These defaults were not checked against a real file
  while this was written**: check one file's header row first, and name other headers under
  `stockpulse.market-data.bhavcopy.columns` (and `date-format`) if yours differ.
- Rows are stored with `data_source = 'bhavcopy'` and are not flagged as sample data. Sample rows
  already in a database stay there with their flag: use a fresh database when moving to real data.
- Showing exchange data to other people may need a data licence from the exchange. That is a
  matter between the operator and the exchange, and it is not settled by using this provider.

A **sync** refreshes the stock list and brings each stock's daily candles up to the last completed trading day:

- It is safe to repeat: an unchanged candle is left alone, a changed one is corrected, a missing one is added.
- Candles that cannot be right (high below low, non-positive price, a day that is not over, duplicates) are
  rejected and counted, never corrected.
- A failure for one stock does not stop the run; temporary provider failures are retried.
- Only one sync runs at a time; a second request gets `409 CONFLICT`.
- Every run is recorded in `market_data_sync_history` and shown under **Market data** (administrators).

Trading days are Monday to Friday except for entries in `trading_calendar`. **No holiday list is built in**:
enter the exchange's holidays through `PUT /api/v1/admin/trading-calendar/{date}`, otherwise a holiday shows
up as a trading day without prices in the sync history.

Known limits: daily candles only; prices are not adjusted for splits, bonuses or dividends; NSE only.

| Endpoint | Who | Purpose |
|---|---|---|
| `GET /api/v1/stocks?exchange&q&sector&page&size` | signed in | Stocks with their latest quote |
| `GET /api/v1/stocks/sectors` | signed in | Sector names for filtering |
| `GET /api/v1/stocks/{symbol}` | signed in | One stock, latest quote, 52-week range |
| `GET /api/v1/stocks/{symbol}/prices?from&to` | signed in | Daily candles, oldest first (default: last year, at most 10 years) |
| `GET /api/v1/admin/market-data/provider` | admin | Active provider and what it supports |
| `POST /api/v1/admin/market-data/sync` | admin | Start a sync in the background (`202`); optional body `{from, to}` |
| `GET /api/v1/admin/market-data/sync-runs`, `/{id}` | admin | Sync history |
| `GET /api/v1/admin/trading-calendar?exchange&year` | admin | Holidays and special sessions |
| `PUT`, `DELETE /api/v1/admin/trading-calendar/{date}` | admin | Set or remove an entry |

## Technical indicators

The calculators live in `backend/.../indicator/core` as plain Java with no framework dependency, each with
hand-computed tests: SMA, EMA, RSI (Wilder), MACD, Bollinger Bands (population standard deviation), ATR (Wilder),
slow Stochastic. They calculate with `BigDecimal` at 16 significant digits and round to four decimals only on output.
A value for a day uses that day and earlier days only, never later ones.

A fixed standard set is stored per stock and trading day in `technical_indicators`: SMA 20/50/200, EMA 20/50,
RSI 14, MACD 12/26/9, Bollinger Bands 20/2, ATR 14, Stochastic 14/3/3, 20-day average volume. A value is `null`
while the history is too short for it (SMA 200 needs 200 trading days).

- After every market data sync each stock is recalculated over its whole stored history; unchanged days are not
  rewritten. Fine for hundreds of stocks; make it incremental before loading thousands with long histories.
- Indicators are derived from stored prices, so with the `mock` provider they describe sample data.
- The application reports where a value stands (for example "RSI at or above 70, the range conventionally called
  overbought"). It does not turn indicators into predictions or buy/sell advice.

| Endpoint | Who | Purpose |
|---|---|---|
| `GET /api/v1/stocks/{symbol}/indicators?from&to` | signed in | Daily indicators, oldest first, with the parameters used |
| `GET /api/v1/stocks/{symbol}/indicators/latest` | signed in | Indicators of the latest trading day, with its close and volume |
| `POST /api/v1/admin/indicators/recalculate` | admin | Recalculate all stocks from stored prices |

## Candlestick patterns

`backend/.../pattern/core` holds the detector as plain Java: Bullish and Bearish Engulfing, Doji, Hammer,
Shooting Star, Morning Star, Evening Star. Every threshold behind words such as "small body" or "after a decline"
is a named constant in `PatternRules`, and `GET /api/v1/patterns/catalogue` returns the rules in words.

- A pattern is reported on the day of its last candle and uses that day and earlier days only.
- Reversal patterns require the trend they are said to reverse: the close must have moved at least 2 % over the
  5 trading days before the pattern. Doji needs no trend.
- Each occurrence is stored in `detected_patterns` with its stock, timeframe, first and last day, and an explanation
  that quotes the figures which satisfied the rule.
- Detection runs after every market data sync over each stock's whole history and writes only the difference:
  nothing is duplicated, and a pattern that a corrected price no longer shows is removed.
- A detection says that past candles had a certain shape. "Bullish" and "bearish" are the traditional readings,
  shown as such; the application does not present them as forecasts or as buy/sell advice.

| Endpoint | Who | Purpose |
|---|---|---|
| `GET /api/v1/stocks/{symbol}/patterns?from&to` | signed in | Patterns of a stock, oldest first |
| `GET /api/v1/patterns?pattern&from&to&page&size` | signed in | Patterns of all active stocks, newest first; last 7 days by default |
| `GET /api/v1/patterns/catalogue` | signed in | The patterns detected and the rule of each |
| `POST /api/v1/admin/patterns/detect` | admin | Detect all stocks again from stored prices |

## Screening

A screen is a set of conditions; running it lists the stocks that meet them on one trading day.
`backend/.../screener/core` holds the rules and the evaluator as plain Java.

- **Conditions.** A field compared with a number ("RSI (14) is below 30"), with another field of the same kind
  ("EMA (20) is above EMA (50)", "Volume is above 1.5 × Average volume (20)"), a cross ("MACD line crossed above
  MACD signal line", "Close crossed above 20-day high"), or a candlestick pattern completed within the last
  1 to 20 trading days. Fields are the day's prices, the stored indicators, and the highest high / lowest low of
  the 20, 50 or 250 trading days *before* the day (a common way to define resistance and support).
- **Combining.** Conditions are joined by "all of" or "any of", and a screen can contain groups one level deep:
  "A and (B or C)". At most 20 conditions per screen.
- **A cross** means: at or below the other side on the previous trading day, above it on the screened day.
- **One day for all stocks.** The latest trading day up to `asOf` (today by default) is screened. A stock with no
  candle on that day is left out and counted. Nothing after the screened day is read.
- **Missing data.** A condition on a value that is not stored (a 200-day average on a shorter history) counts as
  not met, and the response says for how many stocks that happened.
- **Reasons.** Each match lists what was found for every condition it meets, with the figures.
- **Saved screens** belong to the user who saved them (table `screens`, at most 50 per user). Running a screen
  stores nothing.
- A match says that a stock met the conditions on a day. It is not a forecast or a recommendation.

| Endpoint | Who | Purpose |
|---|---|---|
| `POST /api/v1/screens/run?page&size` | signed in | Run a screen; body: `definition`, optional `asOf`, `sectors`, `sortBy`, `descending` |
| `GET /api/v1/screens/catalogue` | signed in | Fields, operators, patterns, limits and example screens |
| `GET /api/v1/screens`, `POST /api/v1/screens` | signed in | List and save the user's own screens |
| `GET`, `PUT`, `DELETE /api/v1/screens/{id}` | signed in | Read, replace and delete one of them |

A screen in JSON:

```json
{ "definition": { "type": "GROUP", "match": "ALL", "children": [
    { "type": "COMPARE", "field": "EMA_20", "operator": "GREATER_THAN", "compareTo": "EMA_50" },
    { "type": "GROUP", "match": "ANY", "children": [
        { "type": "COMPARE", "field": "RSI_14", "operator": "LESS_THAN", "value": 45 },
        { "type": "PATTERN", "direction": "BULLISH", "withinDays": 3 } ] } ] } }
```

## Scoring

Every stock gets a score from 0 to 100 for every stored trading day. `backend/.../scoring/core` holds the
calculator as plain Java.

- **Components.** Seven components are each rated from 0 to 100 points by a fixed rule: RSI, MACD against its
  signal line, EMA trend (close, EMA 20, EMA 50), volume confirmation, candlestick patterns of the last 3 trading
  days, breakout from the range of the 20 days before, and risk/reward (distance to the nearest 20/50/250-day
  high above the close, against twice the ATR). `GET /api/v1/scores/methodology` states every rule in words; the
  Scores screen shows them.
- **Score.** The average of the points, weighted by the scoring profile.
- **Missing data.** A component whose data is not stored is left out of the average, not counted as low. A day on
  which the rated components carry less than 50% of the total weight gets no score. Each score records its
  coverage.
- **Classification.** Strong Candidate (75 and above), Potential Candidate (60), Neutral (40), Weak Candidate
  (below 40) by default. These are research classifications of past data: not forecasts, and not recommendations
  to buy or sell.
- **Configurable.** Weights and thresholds are stored in `scoring_profiles` and changed by an administrator
  (Scoring screen). Saving recalculates every stored score, so scores never mix two profiles.
- **No look-ahead.** A day's score reads prices, indicators and patterns up to that day only.
- **Stored and explained.** `stock_scores` keeps one row per stock, profile and day with what each component
  found. Scores are recalculated after every sync (after indicators and patterns); recalculating is idempotent.

| Endpoint | Who | Purpose |
|---|---|---|
| `GET /api/v1/scores?classification&asOf&page&size` | signed in | All stocks on the latest scored day, highest first |
| `GET /api/v1/scores/methodology` | signed in | Weights, rules and classification thresholds |
| `GET /api/v1/stocks/{symbol}/score?asOf` | signed in | Latest score of a stock with its components |
| `GET /api/v1/stocks/{symbol}/scores?from&to` | signed in | Score history of a stock |
| `PUT /api/v1/admin/scoring/profile` | admin | Change weights and thresholds; recalculates all scores |
| `POST /api/v1/admin/scoring/recalculate` | admin | Recalculate all scores |

## Daily analysis and research watchlists

After the market closes the application runs one process, on a schedule (18:30 exchange time on weekdays by
default; `DAILY_ANALYSIS_CRON`, `DAILY_ANALYSIS_ENABLED`):

1. sync market data (stock list and daily prices) from the provider,
2. recalculate indicators, 3. detect candlestick patterns, 4. recalculate scores,
5. for every active strategy, check its conditions against every stock on the latest trading day,
6. combine that with the day's scores and pick the strategy's research watchlist,
7. store the result for every stock (`stock_analysis`) and record the run (`analysis_runs`).

The schedule starts the sync; steps 2 to 7 follow from the sync's "finished" event in a fixed order
(`SyncFollowUpOrder`), so they also run after a sync an administrator starts.

- **Strategies** (`trading_strategies`) consist of conditions in the screener's format, a lowest score, or both,
  and a maximum list size. Four are delivered: Highest scores, Trend with momentum, Breakout on volume, Oversold
  with a bullish pattern. Administrators switch them on and off (Analysis screen) and add their own through the API.
- **Selection.** A stock qualifies when it meets the conditions and the lowest score. Qualifying stocks are ordered
  by score, highest first, and the first N make the list (`analysis/core/WatchlistSelector`).
- **No duplicates.** `stock_analysis` has one row per stock, strategy and trading day (unique constraint). Running
  the analysis again updates a row only if its content changed and reports the rest as unchanged. Only one
  analysis runs at a time.
- **History.** Every analysed day stays stored: the watchlist of any past day can be read, and each stock page
  shows under which strategies it was listed or why not. An administrator can analyse a past day (`asOf`); only
  data up to that day is read.
- A research watchlist names stocks that met a rule on past prices. It is not a list of recommendations.

| Endpoint | Who | Purpose |
|---|---|---|
| `GET /api/v1/strategies` | signed in | Active strategies |
| `GET /api/v1/research-watchlist?strategyId&asOf` | signed in | Watchlist of a strategy on the latest analysed day |
| `GET /api/v1/research-watchlist/days?strategyId&page&size` | signed in | Analysed days with counts |
| `GET /api/v1/stocks/{symbol}/analysis?page&size` | signed in | Analysis history of a stock |
| `POST /api/v1/admin/analysis/run?asOf` | admin | Run the analysis now on stored data |
| `GET /api/v1/admin/analysis/runs` | admin | Run history |
| `GET`, `POST /api/v1/admin/strategies`, `PUT`, `DELETE /api/v1/admin/strategies/{id}` | admin | Maintain strategies |

## Dashboard and live updates

The home page shows the latest trading day at a glance. Everything on it is worked out from the
stocks StockPulse tracks: it is **not an index** and it is not live, prices are end-of-day.

| What | How it is worked out |
|---|---|
| Stocks that moved | Stocks that closed above / below / at the previous close. A stock rose if its price did, even when the move rounds to 0.00%. |
| Largest gains, largest losses | The five largest moves in percent; equal moves in symbol order. |
| Most traded | The five highest volumes of the day. |
| Sectors | The plain average of the percentage changes of the sector's stocks (not weighted by size). |
| Research scores | Stocks per classification and the five highest scores of the last scored day. |
| Candlestick patterns | Patterns that completed on the day, by their traditional reading. |
| Research watchlists | Per active strategy: how many stocks are listed and the first five. |

A stock whose latest candle is older than the day shown (its sync failed, or it stopped trading)
is left out, and a stock with only one candle has no change and is counted as "new".

| Endpoint | Access | Purpose |
|---|---|---|
| `GET /api/v1/dashboard?exchange=NSE` | signed in | Everything on the page in one response |
| WebSocket `/ws/events` | access token | Says when stored data has changed |

**Live updates.** The page does not poll. It keeps a WebSocket open, and the server sends a small
message when a market data sync or an analysis run has stored new data; the page then reads the
dashboard again through the REST API. The messages carry no data of their own.

```
client → {"type":"auth","token":"<access token>"}          first message, within 10 seconds
server → {"type":"READY","at":"…"}
server → {"type":"DATA_UPDATED","source":"MARKET_DATA_SYNC","at":"…"}
server → {"type":"DATA_UPDATED","source":"ANALYSIS","tradeDate":"2026-06-12","at":"…"}
```

A browser cannot send an `Authorization` header with a WebSocket handshake, so the token travels
in the first message rather than in the URL (URLs end up in logs). A connection that sends
anything else first, sends an invalid token, or stays silent is closed; so is one whose token has
expired, and the client then connects again with a fresh token. Behind a reverse proxy, `/ws/`
must be forwarded with the `Upgrade` headers. Connections are held in the memory of one
application instance; with several instances each would have to be told about new data (planned
with Kafka).

No migration: the dashboard only reads what other modules store.

## Watchlists and portfolios

Both belong to the signed-in user; another user's watchlist or portfolio is reported as not found.

**Watchlists** are the user's own named lists of stocks (at most 20 lists of 100 stocks), each stock
with an optional note. A list shows the latest end-of-day quote and the most recent research score
of its stocks. They are separate from the *research* watchlists, which the daily analysis produces.

**Portfolios** (at most 10, 5000 trades each) are a record of the user's own purchases and sales.
The trades are the source of truth; the position in each stock is worked out from them:

- Weighted average cost. A purchase adds its amount and its charges to the cost of the shares held.
- A sale takes shares out at the average cost of that moment; its profit or loss is the amount
  received less its charges less that cost. Selling everything takes out the whole remaining cost.
- Shares that are not held cannot be sold (no short positions). A trade may be dated in the past,
  so the whole history of the stock is replayed with it, by trading day and then in the order of
  entry; the trade is refused if any sale would then exceed what was held on its day. For the same
  reason a purchase cannot be removed while a later sale depends on it.
- Trades are never edited: a mistake is removed and entered again.
- Holdings are valued at the latest stored close. A holding without a price is listed without a
  value and left out of the market value. Quantities are whole shares.

The figures follow from what the user entered. They are not connected to a broker, do not handle
corporate actions (splits, bonuses, dividends) and are not tax advice (tax rules use FIFO lots).

| Endpoint | Purpose |
|---|---|
| `GET /api/v1/watchlists?symbol=` | The user's watchlists; with a symbol, whether each holds that stock |
| `POST /api/v1/watchlists`, `GET/PUT/DELETE /api/v1/watchlists/{id}` | Create, read with quotes and scores, rename, delete |
| `POST /api/v1/watchlists/{id}/stocks` | Add a stock `{symbol, note}` |
| `PUT/DELETE /api/v1/watchlists/{id}/stocks/{symbol}` | Change the note, take the stock off |
| `GET /api/v1/portfolios`, `POST /api/v1/portfolios` | List, create |
| `GET/PUT/DELETE /api/v1/portfolios/{id}` | Holdings and totals valued at the latest close; rename; delete with its trades |
| `GET /api/v1/portfolios/{id}/transactions?page&size` | Trades, newest first |
| `POST /api/v1/portfolios/{id}/transactions` | Record a trade `{symbol, type: BUY/SELL, tradeDate, quantity, price, charges, note}`; 409 when a sale would exceed the shares held |
| `DELETE /api/v1/portfolios/{id}/transactions/{transactionId}` | Remove a trade; 409 when a later sale depends on it |

Migration `V9` adds `watchlists`, `watchlist_stocks`, `portfolios`, `portfolio_transactions` and
`portfolio_holdings` (the stored result of replaying the transactions).

## Backtesting

A backtest replays a strategy over a period of stored history and reports what trading its signals
would have come to. It is a simulation under stated rules and costs. It describes the past and does
not predict future results; on sample data it describes nothing real at all, and says so.

**Signals.** On each day of the period, the signals are the stocks the strategy would have put on
its research watchlist at that day's close: the same condition evaluator and the same selection
(minimum score, highest score first, at most N stocks) as the daily analysis.

**No look-ahead.** A day's check is built only from that day's candle and the ones before it. A
signal seen at the close of day D is bought at the stock's next open, never on day D. The database
enforces `signal_date < entry_date` on every stored trade.

**Trading rules.**

- The initial capital is split into equal, fixed slots, one per position. Profits are not
  reinvested and losses do not shrink later positions.
- With more signals than free slots, the highest research score goes first, then the symbol. A
  stock already held is not bought again. A slot freed today can be used from tomorrow.
- A position ends at its stop, at its target, or at the close of its last allowed day. A stop or
  target is filled at its price; a position that opens beyond it is sold at the open. With daily
  candles the order within a day is unknown, so a day that reaches both counts as the stop.
- Every order is filled worse than the quoted price by the slippage and pays brokerage and taxes
  as a percentage of its amount. All three are settings of the run.
- Positions still open at the end are valued as if sold at their last close.

**Figures.** Total, winning and losing trades, win rate, net and average profit or loss, average
win and loss and their ratio (reward to risk), profit factor, largest drawdown of the daily equity
(percent and amount), final equity, return on the capital, costs paid and average holding time. A
figure that cannot be worked out (a win rate without trades) is absent, not zero.

**Limits to know.** Scores of past days are the stored ones, so they reflect the scoring weights in
force when they were calculated. Prices are not adjusted for corporate actions. Costs are flat
percentages, not a broker's fee schedule. A run covers at most 5 years and is calculated within
the request; a user keeps at most 50 results.

| Endpoint | Purpose |
|---|---|
| `GET /api/v1/backtests/defaults` | Starting values, limits, the days with stored prices and the simulation's rules |
| `POST /api/v1/backtests` | Run and store `{strategyId, from, to, symbols[], parameters{initialCapital, maxPositions, stopLossPercent?, targetPercent?, maxHoldingDays, brokeragePercent, taxesPercent, slippagePercent}}` |
| `GET /api/v1/backtests?page&size` | The user's results, newest first |
| `GET /api/v1/backtests/{id}` | A result with its figures and equity curve |
| `GET /api/v1/backtests/{id}/trades?page&size` | Its simulated trades in the order they were closed |
| `DELETE /api/v1/backtests/{id}` | Delete a result with its trades |

Migration `V10` adds `backtest_results` and `backtest_trades`. The simulator and the figures are
plain Java in `backtest/core` (`BacktestSimulator`, `BacktestMetrics`) and are tested on their own.

## Caching

The market dashboard is the same for every user and takes many queries to put together, so its
result is cached per exchange for at most 60 seconds and dropped as soon as a market data sync
or an analysis run finishes. With `CACHE_STORE=memory` each application instance caches for
itself; with `CACHE_STORE=redis` the instances share one cache, stored as JSON. A cache store
that cannot be reached slows the dashboard down and does not break it: the value is calculated.

## Running in containers

```
cp .env.example .env            # set DB_PASSWORD and JWT_SECRET
docker compose --profile app up -d --build
```

This starts PostgreSQL, Redis, the API and the web app; the app is at http://localhost:8088
(`WEB_PORT`). Only the web app's port is published. nginx serves the built app and passes `/api`
and `/ws` to the API, so the browser talks to one origin.

- `backend/Dockerfile` builds the jar and runs it as a non-root user on a JRE image.
- `frontend/Dockerfile` builds the app and serves it with nginx (`frontend/nginx.conf`), with a
  content security policy that allows scripts, fonts and connections from the app's own origin only.
- Put TLS in front for anything but a trial on your own machine: the refresh cookie is sent over
  HTTPS only, so sign-in over plain HTTP works on `localhost` and nowhere else.
- Swagger UI is off in this setup (`API_DOCS_ENABLED`).
- `docker compose up -d postgres` still starts only the database, for development from source.

**Not run on the machine this was written on** (it has no Docker): the two Dockerfiles, the
compose file and nginx itself. What was checked instead: the production build of the web app,
served locally with the response headers taken from `frontend/nginx.conf` and with `/api` and
`/ws` proxied, signs in, loads every lazy page and chart and reports no policy violation; and the
packaged backend jar starts and serves requests.

## Continuous integration

`.github/workflows/ci.yml` runs on every push to the main branch and on pull requests: the
backend build with all tests (`mvn verify`; the integration tests start their own PostgreSQL),
the frontend tests and production build, and then a build of both container images.

## One instance or several

Shared between instances: the database, and the cache when it is in Redis. Kept inside each
instance: the guard that lets only one market data sync and one analysis run at a time, the
schedule of the daily run, the live-update connections and their broadcasts, and the count
behind the sign-in request limit. Run one instance of the API until those are moved to a shared
place; several instances would each run the daily analysis and would notify only their own
connected pages.

## Test

```
cd backend  && mvn test
cd frontend && npm test -- --watch=false
```

## API conventions

- All endpoints are under `/api/v1`.
- Every response uses one envelope:

  ```json
  { "success": true,  "data": { }, "meta": { "page": 0, "size": 20, "totalElements": 0, "totalPages": 0 }, "timestamp": "..." }
  { "success": false, "error": { "code": "VALIDATION_FAILED", "message": "...", "details": [ { "field": "...", "message": "..." } ], "requestId": "..." }, "timestamp": "..." }
  ```

- Clients branch on `error.code`, never on the message text.
- Every response carries an `X-Request-Id` header; the same id is in the server logs.

## Backend structure

Each module is a package under `com.stockpulse` with `controller`, `service`, `repository`,
`entity` and `dto` sub-packages; calculation engines live in a `core` sub-package that must stay
free of Spring and JPA. `ArchitectureTest` enforces these rules in the build.

Database changes are made only through Flyway migrations in
`backend/src/main/resources/db/migration`; Hibernate validates the schema and never alters it.
