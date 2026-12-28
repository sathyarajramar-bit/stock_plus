package com.stockpulse.marketdata.repository;

import com.stockpulse.common.market.Candle;
import com.stockpulse.common.market.Timeframe;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * Stores candles in bulk with one batched "insert or update" statement.
 *
 * <p>Plain JDBC is used instead of JPA entities because a history load writes
 * hundreds of thousands of rows, and Hibernate cannot batch inserts into a
 * table with identity keys. The statement is also what makes a sync safe to
 * repeat: a candle that is already stored unchanged is left alone, a changed
 * one (a provider correction) is updated, a new one is inserted.
 */
@Repository
public class StockPriceWriter {

    private static final String UPSERT = """
            INSERT INTO stock_prices (stock_id, timeframe, trade_date, open_price, high_price, low_price, close_price,
                                      volume, data_source, fetched_at, created_at, updated_at, created_by, updated_by,
                                      version)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0)
            ON CONFLICT (stock_id, timeframe, trade_date) DO UPDATE
            SET open_price = EXCLUDED.open_price,
                high_price = EXCLUDED.high_price,
                low_price = EXCLUDED.low_price,
                close_price = EXCLUDED.close_price,
                volume = EXCLUDED.volume,
                data_source = EXCLUDED.data_source,
                fetched_at = EXCLUDED.fetched_at,
                updated_at = EXCLUDED.updated_at,
                updated_by = EXCLUDED.updated_by,
                version = stock_prices.version + 1
            WHERE (stock_prices.open_price, stock_prices.high_price, stock_prices.low_price, stock_prices.close_price,
                   stock_prices.volume)
                  IS DISTINCT FROM
                  (EXCLUDED.open_price, EXCLUDED.high_price, EXCLUDED.low_price, EXCLUDED.close_price, EXCLUDED.volume)
            """;

    private static final String COUNT_IN_RANGE =
            "SELECT count(*) FROM stock_prices WHERE stock_id = ? AND timeframe = ? AND trade_date BETWEEN ? AND ?";

    private final JdbcTemplate jdbcTemplate;

    public StockPriceWriter(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * @param candles   validated candles with one candle per date
     * @param auditor   recorded as the creator or modifier of the rows
     * @param fetchedAt when the candles were obtained from the provider
     */
    @Transactional
    public WriteResult upsert(long stockId, Timeframe timeframe, List<Candle> candles, String dataSource,
                              String auditor, Instant fetchedAt) {
        if (candles.isEmpty()) {
            return new WriteResult(0, 0);
        }
        LocalDate first = candles.stream().map(Candle::date).min(Comparator.naturalOrder()).orElseThrow();
        LocalDate last = candles.stream().map(Candle::date).max(Comparator.naturalOrder()).orElseThrow();
        OffsetDateTime timestamp = fetchedAt.atOffset(ZoneOffset.UTC);

        int before = countInRange(stockId, timeframe, first, last);
        int[][] affected = jdbcTemplate.batchUpdate(UPSERT, candles, 500, (statement, candle) -> {
            statement.setLong(1, stockId);
            statement.setString(2, timeframe.name());
            statement.setObject(3, candle.date());
            statement.setBigDecimal(4, candle.open());
            statement.setBigDecimal(5, candle.high());
            statement.setBigDecimal(6, candle.low());
            statement.setBigDecimal(7, candle.close());
            statement.setLong(8, candle.volume());
            statement.setString(9, dataSource);
            statement.setObject(10, timestamp);
            statement.setObject(11, timestamp);
            statement.setObject(12, timestamp);
            statement.setString(13, auditor);
            statement.setString(14, auditor);
        });
        int after = countInRange(stockId, timeframe, first, last);

        // Each statement reports 1 for an inserted or changed row and 0 for an unchanged one.
        int insertedOrUpdated = 0;
        for (int[] batch : affected) {
            for (int count : batch) {
                insertedOrUpdated += Math.max(count, 0);
            }
        }
        int inserted = after - before;
        return new WriteResult(inserted, Math.max(insertedOrUpdated - inserted, 0));
    }

    private int countInRange(long stockId, Timeframe timeframe, LocalDate from, LocalDate to) {
        Integer count = jdbcTemplate.queryForObject(COUNT_IN_RANGE, Integer.class, stockId, timeframe.name(), from, to);
        return count == null ? 0 : count;
    }

    public record WriteResult(int inserted, int updated) {
    }
}
