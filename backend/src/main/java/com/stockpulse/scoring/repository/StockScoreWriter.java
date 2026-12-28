package com.stockpulse.scoring.repository;

import com.stockpulse.common.market.Timeframe;
import com.stockpulse.scoring.core.Classification;
import java.math.BigDecimal;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * Stores scores in bulk with one batched "insert or update" statement, like
 * the indicator writer: scoring again never duplicates a row and leaves a row
 * whose content did not change untouched.
 */
@Repository
public class StockScoreWriter {

    private static final String UPSERT = """
            INSERT INTO stock_scores (stock_id, profile_id, timeframe, trade_date, score, classification,
                                      coverage_percent, components, calculated_at, created_at, updated_at,
                                      created_by, updated_by, version)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0)
            ON CONFLICT (stock_id, profile_id, timeframe, trade_date) DO UPDATE
            SET score = EXCLUDED.score,
                classification = EXCLUDED.classification,
                coverage_percent = EXCLUDED.coverage_percent,
                components = EXCLUDED.components,
                calculated_at = EXCLUDED.calculated_at,
                updated_at = EXCLUDED.updated_at,
                updated_by = EXCLUDED.updated_by,
                version = stock_scores.version + 1
            WHERE (stock_scores.score, stock_scores.classification, stock_scores.coverage_percent,
                   stock_scores.components)
                  IS DISTINCT FROM
                  (EXCLUDED.score, EXCLUDED.classification, EXCLUDED.coverage_percent, EXCLUDED.components)
            """;

    private static final String COUNT =
            "SELECT count(*) FROM stock_scores WHERE stock_id = ? AND profile_id = ? AND timeframe = ?";

    /** Removes the scores of days that are no longer scored: their candle is gone, or too little can be rated now. */
    private static final String DELETE_OTHERS = """
            DELETE FROM stock_scores
            WHERE stock_id = ? AND profile_id = ? AND timeframe = ? AND NOT (trade_date = ANY (?))
            """;

    private final JdbcTemplate jdbcTemplate;

    public StockScoreWriter(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * Makes the stored scores of a stock under a profile equal to the given rows.
     *
     * @param rows one per scored day
     */
    @Transactional
    public WriteResult replace(long stockId, long profileId, Timeframe timeframe, List<Row> rows, String auditor,
                               Instant calculatedAt) {
        Date[] days = rows.stream().map(row -> Date.valueOf(row.tradeDate())).toArray(Date[]::new);
        int deleted = jdbcTemplate.update(connection -> {
            PreparedStatement statement = connection.prepareStatement(DELETE_OTHERS);
            statement.setLong(1, stockId);
            statement.setLong(2, profileId);
            statement.setString(3, timeframe.name());
            statement.setArray(4, connection.createArrayOf("date", days));
            return statement;
        });
        if (rows.isEmpty()) {
            return new WriteResult(0, 0, deleted);
        }
        OffsetDateTime timestamp = calculatedAt.atOffset(ZoneOffset.UTC);
        int before = count(stockId, profileId, timeframe);
        int[][] affected = jdbcTemplate.batchUpdate(UPSERT, rows, 500, (statement, row) -> {
            statement.setLong(1, stockId);
            statement.setLong(2, profileId);
            statement.setString(3, timeframe.name());
            statement.setObject(4, row.tradeDate());
            statement.setBigDecimal(5, row.score());
            statement.setString(6, row.classification().name());
            statement.setInt(7, row.coveragePercent());
            statement.setString(8, row.components());
            statement.setObject(9, timestamp);
            statement.setObject(10, timestamp);
            statement.setObject(11, timestamp);
            statement.setString(12, auditor);
            statement.setString(13, auditor);
        });
        int after = count(stockId, profileId, timeframe);

        // Each statement reports 1 for an inserted or changed row and 0 for an unchanged one.
        int insertedOrUpdated = 0;
        for (int[] batch : affected) {
            for (int changed : batch) {
                insertedOrUpdated += Math.max(changed, 0);
            }
        }
        int inserted = after - before;
        return new WriteResult(inserted, Math.max(insertedOrUpdated - inserted, 0), deleted);
    }

    private int count(long stockId, long profileId, Timeframe timeframe) {
        Integer count = jdbcTemplate.queryForObject(COUNT, Integer.class, stockId, profileId, timeframe.name());
        return count == null ? 0 : count;
    }

    /** @param components the component ratings as JSON */
    public record Row(LocalDate tradeDate, BigDecimal score, Classification classification, int coveragePercent,
                      String components) {
    }

    public record WriteResult(int inserted, int updated, int deleted) {
    }
}
