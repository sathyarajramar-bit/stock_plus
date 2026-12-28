package com.stockpulse.marketdata.provider.bhavcopy;

import com.stockpulse.common.market.Candle;
import com.stockpulse.marketdata.provider.InstrumentInfo;
import com.stockpulse.marketdata.provider.MarketDataException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Reads one end-of-day file: a CSV text with a header row and one row per security.
 *
 * <p>Nothing is repaired here. A file that cannot be read as a whole (a missing column, a row of
 * another day) is refused, because a half-read day would look like a day on which some stocks did
 * not trade. A single row with an unreadable number is skipped and counted: the price checks that
 * follow every provider would refuse it anyway.
 */
final class BhavcopyFileParser {

    /** One row of the wanted series. */
    record Row(InstrumentInfo instrument, Candle candle) {
    }

    /**
     * @param rows    by symbol, in file order
     * @param skipped rows of the wanted series that could not be read
     */
    record Day(LocalDate date, Map<String, Row> rows, int skipped) {
    }

    private final BhavcopyProperties.Columns columns;
    private final String series;
    private final DateTimeFormatter dateFormat;

    BhavcopyFileParser(BhavcopyProperties properties) {
        this.columns = properties.columns();
        this.series = properties.series();
        this.dateFormat = DateTimeFormatter.ofPattern(properties.dateFormat(), Locale.ENGLISH);
    }

    /**
     * @param fileName for messages
     * @param expected the day the file is for, taken from its name
     */
    Day parse(String fileName, LocalDate expected, List<String> lines) {
        if (lines.isEmpty()) {
            throw unreadable(fileName, "it is empty");
        }
        Map<String, Integer> header = new HashMap<>();
        List<String> names = split(stripByteOrderMark(lines.get(0)));
        for (int i = 0; i < names.size(); i++) {
            header.putIfAbsent(names.get(i).trim(), i);
        }
        List<String> missing = new ArrayList<>();
        for (String wanted : List.of(columns.date(), columns.symbol(), columns.series(), columns.name(),
                columns.isin(), columns.open(), columns.high(), columns.low(), columns.close(), columns.volume())) {
            if (!header.containsKey(wanted)) {
                missing.add(wanted);
            }
        }
        if (!missing.isEmpty()) {
            throw unreadable(fileName, "it has no column " + String.join(", ", missing)
                    + ". Its columns can be named under stockpulse.market-data.bhavcopy.columns");
        }

        Map<String, Row> rows = new LinkedHashMap<>();
        int skipped = 0;
        for (int number = 1; number < lines.size(); number++) {
            String line = lines.get(number);
            if (line.isBlank()) {
                continue;
            }
            List<String> cells = split(line);
            if (!series.equalsIgnoreCase(cell(cells, header, columns.series()))) {
                continue;
            }
            String symbol = cell(cells, header, columns.symbol()).toUpperCase(Locale.ROOT);
            LocalDate date;
            try {
                date = LocalDate.parse(cell(cells, header, columns.date()), dateFormat);
            } catch (DateTimeParseException e) {
                throw unreadable(fileName, "the date in row " + (number + 1) + " is not written as "
                        + dateFormat + " (stockpulse.market-data.bhavcopy.date-format)");
            }
            if (!date.equals(expected)) {
                throw unreadable(fileName, "row " + (number + 1) + " is for " + date
                        + ", but the file name says " + expected);
            }
            try {
                Candle candle = new Candle(date,
                        new BigDecimal(cell(cells, header, columns.open())),
                        new BigDecimal(cell(cells, header, columns.high())),
                        new BigDecimal(cell(cells, header, columns.low())),
                        new BigDecimal(cell(cells, header, columns.close())),
                        new BigDecimal(cell(cells, header, columns.volume())).longValueExact());
                if (symbol.isEmpty()) {
                    skipped++;
                    continue;
                }
                String name = cell(cells, header, columns.name());
                String isin = cell(cells, header, columns.isin());
                rows.putIfAbsent(symbol, new Row(new InstrumentInfo(symbol, name.isEmpty() ? symbol : name,
                        isin.isEmpty() ? null : isin, null, series), candle));
            } catch (ArithmeticException | NumberFormatException e) {
                skipped++;
            }
        }
        return new Day(expected, rows, skipped);
    }

    private static String cell(List<String> cells, Map<String, Integer> header, String column) {
        int index = header.get(column);
        return index < cells.size() ? cells.get(index).trim() : "";
    }

    /** Splits a CSV line; a cell in double quotes may hold commas, and "" inside it is one quote. */
    static List<String> split(String line) {
        List<String> cells = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (quoted) {
                if (c == '"' && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    cell.append('"');
                    i++;
                } else if (c == '"') {
                    quoted = false;
                } else {
                    cell.append(c);
                }
            } else if (c == '"') {
                quoted = true;
            } else if (c == ',') {
                cells.add(cell.toString());
                cell.setLength(0);
            } else {
                cell.append(c);
            }
        }
        cells.add(cell.toString());
        return cells;
    }

    private static String stripByteOrderMark(String line) {
        return line.startsWith("\uFEFF") ? line.substring(1) : line;
    }

    private static MarketDataException unreadable(String fileName, String why) {
        return new MarketDataException("The file " + fileName + " cannot be used: " + why + ".", false);
    }
}
