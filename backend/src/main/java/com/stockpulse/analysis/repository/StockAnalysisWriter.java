package com.stockpulse.analysis.repository;

import com.stockpulse.common.market.Timeframe;
import com.stockpulse.scoring.core.Classification;
import java.math.BigDecimal;
import java.sql.PreparedStatement;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * Stores the analysis of one strategy for one day.
 *
 * <p>This is where duplicate processing is prevented. The table allows one row
 * per stock, strategy and trading day; a row that already exists is updated
 * only when its content differs, and left untouched (and counted as unchanged)
 * when the analysis found the same again.
 */
@Repository
public class StockAnalysisWriter {

    private static final String UPSERT = """
            INSERT INTO stock_analysis (stock_id, strategy_id, timeframe, trade_date, run_id, close_price, score,
                                        classification, conditions_met, missing_data, score_met, selected,
                                        watchlist_rank, reasons, analysed_at, created_at, updated_at, created_by,
                                        updated_by, version)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0)
            ON CONFLICT (stock_id, strategy_id, timeframe, trade_date) DO UPDATE
            SET run_id = EXCLUDED.run_id,
                close_price = EXCLUDED.close_price,
                score = EXCLUDED.score,
                classification = EXCLUDED.classification,
                conditions_met = EXCLUDED.conditions_met,
                missing_data = EXCLUDED.missing_data,
                score_met = EXCLUDED.score_met,
                selected = EXCLUDED.selected,
                watchlist_rank = EXCLUDED.watchlist_rank,
                reasons = EXCLUDED.reasons,
                analysed_at = EXCLUDED.analysed_at,
                updated_at = EXCLUDED.updated_at,
                updated_by = EXCLUDED.updated_by,
                version = stock_analysis.version + 1
            WHERE (stock_analysis.close_price, stock_analysis.score, stock_analysis.classification,
                   stock_analysis.conditions_met, stock_analysis.missing_data, stock_analysis.score_met,
                   stock_analysis.selected, stock_analysis.watchlist_rank, stock_analysis.reasons)
                  IS DISTINCT FROM
                  (EXCLUDED.close_price, EXCLUDED.score, EXCLUDED.classification, EXCLUDED.conditions_met,
                   EXCLUDED.missing_data, EXCLUDED.score_met, EXCLUDED.selected, EXCLUDED.watchlist_rank,
                   EXCLUDED.reasons)
            """;

    private static final String COUNT = """
            SELECT count(*) FROM stock_analysis WHERE strategy_id = ? AND timeframe = ? AND trade_date = ?
            """;

    /** Removes the rows of stocks that are no longer part of the day's analysis. */
    private static final String DELETE_OTHERS = """
            DELETE FROM stock_analysis
            WHERE strategy_id = ? AND timeframe = ? AND trade_date = ? AND NOT (stock_id = ANY (?))
            """;

    private final JdbcTemplate jdbcTemplate;

    public StockAnalysisWriter(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /** Makes the stored analysis of a strategy on a day equal to the given rows. */
    @Transactional
    public WriteResult replace(long strategyId, Timeframe timeframe, LocalDate tradeDate, List<Row> rows,
                               long runId, String auditor, Instant analysedAt) {
        Long[] stockIds = rows.stream().map(Row::stockId).toArray(Long[]::new);
        int deleted = jdbcTemplate.update(connection -> {
            PreparedStatement statement = connection.prepareStatement(DELETE_OTHERS);
            statement.setLong(1, strategyId);
            statement.setString(2, timeframe.name());
            statement.setObject(3, tradeDate);
            statement.setArray(4, connection.createArrayOf("bigint", stockIds));
            return statement;
        });
        if (rows.isEmpty()) {
            return new WriteResult(0, 0, 0, deleted);
        }
        OffsetDateTime timestamp = analysedAt.atOffset(ZoneOffset.UTC);
        int before = count(strategyId, timeframe, tradeDate);
        int[][] affected = jdbcTemplate.batchUpdate(UPSERT, rows, 500, (statement, row) -> {
            statement.setLong(1, row.stockId());
            statement.setLong(2, strategyId);
            statement.setString(3, timeframe.name());
            statement.setObject(4, tradeDate);
            statement.setLong(5, runId);
            statement.setBigDecimal(6, row.closePrice());
            statement.setBigDecimal(7, row.score());
            statement.setString(8, row.classification() == null ? null : row.classification().name());
            statement.setBoolean(9, row.conditionsMet());
            statement.setBoolean(10, row.missingData());
            statement.setBoolean(11, row.scoreMet());
            statement.setBoolean(12, row.selected());
            if (row.watchlistRank() == null) {
                statement.setNull(13, Types.INTEGER);
            } else {
                statement.setInt(13, row.watchlistRank());
            }
            statement.setString(14, row.reasons());
            statement.setObject(15, timestamp);
            statement.setObject(16, timestamp);
            statement.setObject(17, timestamp);
            statement.setString(18, auditor);
            statement.setString(19, auditor);
        });
        int after = count(strategyId, timeframe, tradeDate);

        // Each statement reports 1 for an inserted or changed row and 0 for an unchanged one.
        int insertedOrUpdated = 0;
        for (int[] batch : affected) {
            for (int changed : batch) {
                insertedOrUpdated += Math.max(changed, 0);
            }
        }
        int inserted = after - before;
        int updated = Math.max(insertedOrUpdated - inserted, 0);
        return new WriteResult(inserted, updated, rows.size() - inserted - updated, deleted);
    }

    private int count(long strategyId, Timeframe timeframe, LocalDate tradeDate) {
        Integer count = jdbcTemplate.queryForObject(COUNT, Integer.class, strategyId, timeframe.name(), tradeDate);
        return count == null ? 0 : count;
    }

    /** @param reasons a JSON array of sentences */
    public record Row(long stockId, BigDecimal closePrice, BigDecimal score, Classification classification,
                      boolean conditionsMet, boolean missingData, boolean scoreMet, boolean selected,
                      Integer watchlistRank, String reasons) {
    }

    public record WriteResult(int inserted, int updated, int unchanged, int deleted) {
    }
}
