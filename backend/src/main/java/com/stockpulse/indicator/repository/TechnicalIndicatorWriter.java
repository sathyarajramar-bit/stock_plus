package com.stockpulse.indicator.repository;

import com.stockpulse.common.market.Timeframe;
import com.stockpulse.indicator.core.IndicatorSnapshot;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * Stores indicator snapshots in bulk with one batched "insert or update"
 * statement, for the same reasons as the price writer: volume, and a
 * recalculation that can be repeated without duplicating or rewriting rows.
 * A row whose values are unchanged is left alone.
 */
@Repository
public class TechnicalIndicatorWriter {

    private static final String UPSERT = """
            INSERT INTO technical_indicators (stock_id, timeframe, trade_date, sma_20, sma_50, sma_200, ema_20, ema_50,
                                              rsi_14, macd, macd_signal, macd_histogram, bollinger_upper,
                                              bollinger_middle, bollinger_lower, atr_14, stochastic_k, stochastic_d,
                                              avg_volume_20, calculated_at, created_at, updated_at, created_by,
                                              updated_by, version)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0)
            ON CONFLICT (stock_id, timeframe, trade_date) DO UPDATE
            SET sma_20 = EXCLUDED.sma_20,
                sma_50 = EXCLUDED.sma_50,
                sma_200 = EXCLUDED.sma_200,
                ema_20 = EXCLUDED.ema_20,
                ema_50 = EXCLUDED.ema_50,
                rsi_14 = EXCLUDED.rsi_14,
                macd = EXCLUDED.macd,
                macd_signal = EXCLUDED.macd_signal,
                macd_histogram = EXCLUDED.macd_histogram,
                bollinger_upper = EXCLUDED.bollinger_upper,
                bollinger_middle = EXCLUDED.bollinger_middle,
                bollinger_lower = EXCLUDED.bollinger_lower,
                atr_14 = EXCLUDED.atr_14,
                stochastic_k = EXCLUDED.stochastic_k,
                stochastic_d = EXCLUDED.stochastic_d,
                avg_volume_20 = EXCLUDED.avg_volume_20,
                calculated_at = EXCLUDED.calculated_at,
                updated_at = EXCLUDED.updated_at,
                updated_by = EXCLUDED.updated_by,
                version = technical_indicators.version + 1
            WHERE (technical_indicators.sma_20, technical_indicators.sma_50, technical_indicators.sma_200,
                   technical_indicators.ema_20, technical_indicators.ema_50, technical_indicators.rsi_14,
                   technical_indicators.macd, technical_indicators.macd_signal, technical_indicators.macd_histogram,
                   technical_indicators.bollinger_upper, technical_indicators.bollinger_middle,
                   technical_indicators.bollinger_lower, technical_indicators.atr_14,
                   technical_indicators.stochastic_k, technical_indicators.stochastic_d,
                   technical_indicators.avg_volume_20)
                  IS DISTINCT FROM
                  (EXCLUDED.sma_20, EXCLUDED.sma_50, EXCLUDED.sma_200, EXCLUDED.ema_20, EXCLUDED.ema_50,
                   EXCLUDED.rsi_14, EXCLUDED.macd, EXCLUDED.macd_signal, EXCLUDED.macd_histogram,
                   EXCLUDED.bollinger_upper, EXCLUDED.bollinger_middle, EXCLUDED.bollinger_lower, EXCLUDED.atr_14,
                   EXCLUDED.stochastic_k, EXCLUDED.stochastic_d, EXCLUDED.avg_volume_20)
            """;

    private static final String COUNT = "SELECT count(*) FROM technical_indicators WHERE stock_id = ? AND timeframe = ?";

    /** Removes rows for days whose candle no longer exists, so indicators never outlive their prices. */
    private static final String DELETE_ORPHANS = """
            DELETE FROM technical_indicators i
            WHERE i.stock_id = ? AND i.timeframe = ?
              AND NOT EXISTS (SELECT 1 FROM stock_prices p
                              WHERE p.stock_id = i.stock_id AND p.timeframe = i.timeframe
                                AND p.trade_date = i.trade_date)
            """;

    private final JdbcTemplate jdbcTemplate;

    public TechnicalIndicatorWriter(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * Makes the stored indicators of a stock equal to the given snapshots.
     *
     * @param snapshots    one per stored candle of the stock
     * @param auditor      recorded as the creator or modifier of the rows
     * @param calculatedAt when the snapshots were calculated
     */
    @Transactional
    public WriteResult replace(long stockId, Timeframe timeframe, List<IndicatorSnapshot> snapshots, String auditor,
                               Instant calculatedAt) {
        int deleted = jdbcTemplate.update(DELETE_ORPHANS, stockId, timeframe.name());
        if (snapshots.isEmpty()) {
            return new WriteResult(0, 0, deleted);
        }
        OffsetDateTime timestamp = calculatedAt.atOffset(ZoneOffset.UTC);
        int before = count(stockId, timeframe);
        int[][] affected = jdbcTemplate.batchUpdate(UPSERT, snapshots, 500, (statement, snapshot) -> {
            statement.setLong(1, stockId);
            statement.setString(2, timeframe.name());
            statement.setObject(3, snapshot.date());
            statement.setBigDecimal(4, snapshot.sma20());
            statement.setBigDecimal(5, snapshot.sma50());
            statement.setBigDecimal(6, snapshot.sma200());
            statement.setBigDecimal(7, snapshot.ema20());
            statement.setBigDecimal(8, snapshot.ema50());
            statement.setBigDecimal(9, snapshot.rsi14());
            statement.setBigDecimal(10, snapshot.macd());
            statement.setBigDecimal(11, snapshot.macdSignal());
            statement.setBigDecimal(12, snapshot.macdHistogram());
            statement.setBigDecimal(13, snapshot.bollingerUpper());
            statement.setBigDecimal(14, snapshot.bollingerMiddle());
            statement.setBigDecimal(15, snapshot.bollingerLower());
            statement.setBigDecimal(16, snapshot.atr14());
            statement.setBigDecimal(17, snapshot.stochasticK());
            statement.setBigDecimal(18, snapshot.stochasticD());
            statement.setBigDecimal(19, snapshot.averageVolume20());
            statement.setObject(20, timestamp);
            statement.setObject(21, timestamp);
            statement.setObject(22, timestamp);
            statement.setString(23, auditor);
            statement.setString(24, auditor);
        });
        int after = count(stockId, timeframe);

        // Each statement reports 1 for an inserted or changed row and 0 for an unchanged one.
        int insertedOrUpdated = 0;
        for (int[] batch : affected) {
            for (int rows : batch) {
                insertedOrUpdated += Math.max(rows, 0);
            }
        }
        int inserted = after - before;
        return new WriteResult(inserted, Math.max(insertedOrUpdated - inserted, 0), deleted);
    }

    private int count(long stockId, Timeframe timeframe) {
        Integer count = jdbcTemplate.queryForObject(COUNT, Integer.class, stockId, timeframe.name());
        return count == null ? 0 : count;
    }

    public record WriteResult(int inserted, int updated, int deleted) {
    }
}
