package com.stockpulse.pattern.repository;

import com.stockpulse.common.market.Timeframe;
import com.stockpulse.pattern.core.CandlestickPattern;
import com.stockpulse.pattern.core.PatternMatch;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * Makes the stored patterns of a stock equal to what the detector found. It
 * compares with what is stored and writes only the difference, so detecting
 * again neither duplicates nor rewrites rows, and a pattern that no longer
 * exists after a price correction is removed.
 */
@Repository
public class DetectedPatternWriter {

    private static final String SELECT = """
            SELECT id, pattern, detected_date, start_date, direction, explanation
            FROM detected_patterns WHERE stock_id = ? AND timeframe = ?
            """;

    private static final String INSERT = """
            INSERT INTO detected_patterns (stock_id, timeframe, pattern, direction, start_date, detected_date,
                                           explanation, detected_at, created_at, updated_at, created_by, updated_by,
                                           version)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0)
            """;

    private static final String UPDATE = """
            UPDATE detected_patterns
            SET direction = ?, start_date = ?, explanation = ?, detected_at = ?, updated_at = ?, updated_by = ?,
                version = version + 1
            WHERE id = ?
            """;

    private static final String DELETE = "DELETE FROM detected_patterns WHERE id = ?";

    private final JdbcTemplate jdbcTemplate;

    public DetectedPatternWriter(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * @param matches    everything the detector found in the stock's stored candles
     * @param auditor    recorded as the creator or modifier of the rows
     * @param detectedAt when the detection ran
     */
    @Transactional
    public WriteResult replace(long stockId, Timeframe timeframe, List<PatternMatch> matches, String auditor,
                               Instant detectedAt) {
        Map<Key, Stored> stored = new HashMap<>();
        jdbcTemplate.query(SELECT, row -> {
            Key key = new Key(row.getString("pattern"), row.getObject("detected_date", LocalDate.class));
            stored.put(key, new Stored(row.getLong("id"), row.getObject("start_date", LocalDate.class),
                    row.getString("direction"), row.getString("explanation")));
        }, stockId, timeframe.name());

        OffsetDateTime timestamp = detectedAt.atOffset(ZoneOffset.UTC);
        List<Object[]> inserts = new ArrayList<>();
        List<Object[]> updates = new ArrayList<>();
        for (PatternMatch match : matches) {
            CandlestickPattern pattern = match.pattern();
            String direction = pattern.direction().name();
            Stored existing = stored.remove(new Key(pattern.name(), match.endDate()));
            if (existing == null) {
                inserts.add(new Object[] {stockId, timeframe.name(), pattern.name(), direction, match.startDate(),
                    match.endDate(), match.explanation(), timestamp, timestamp, timestamp, auditor, auditor});
            } else if (!existing.startDate().equals(match.startDate()) || !existing.direction().equals(direction)
                    || !existing.explanation().equals(match.explanation())) {
                updates.add(new Object[] {direction, match.startDate(), match.explanation(), timestamp, timestamp,
                    auditor, existing.id()});
            }
        }
        // Whatever is left in the map was not found this time.
        List<Object[]> deletes = stored.values().stream().map(row -> new Object[] {row.id()}).toList();

        if (!deletes.isEmpty()) {
            jdbcTemplate.batchUpdate(DELETE, deletes);
        }
        if (!updates.isEmpty()) {
            jdbcTemplate.batchUpdate(UPDATE, updates);
        }
        if (!inserts.isEmpty()) {
            jdbcTemplate.batchUpdate(INSERT, inserts);
        }
        return new WriteResult(inserts.size(), updates.size(), deletes.size());
    }

    private record Key(String pattern, LocalDate detectedDate) {
    }

    private record Stored(long id, LocalDate startDate, String direction, String explanation) {
    }

    public record WriteResult(int inserted, int updated, int deleted) {
    }
}
