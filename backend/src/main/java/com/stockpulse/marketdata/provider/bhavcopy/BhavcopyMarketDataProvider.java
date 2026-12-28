package com.stockpulse.marketdata.provider.bhavcopy;

import com.stockpulse.common.market.Candle;
import com.stockpulse.common.market.Exchange;
import com.stockpulse.marketdata.provider.InstrumentInfo;
import com.stockpulse.marketdata.provider.MarketDataException;
import com.stockpulse.marketdata.provider.MarketDataProvider;
import com.stockpulse.marketdata.provider.ProviderCapabilities;
import com.stockpulse.marketdata.provider.bhavcopy.BhavcopyFileParser.Day;
import com.stockpulse.marketdata.provider.bhavcopy.BhavcopyFileParser.Row;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Real end-of-day data of the NSE, read from the daily files ("bhavcopy") the exchange publishes.
 *
 * <p>The application does not fetch the files. Whoever runs it obtains them under the exchange's
 * terms and puts them into a directory, one file per trading day, as {@code .csv} or as a
 * {@code .zip} holding the CSV. The day is taken from the eight digits {@code yyyyMMdd} in the
 * file name and checked against the rows. A day without a file is a day without data: nothing
 * is invented for it.
 *
 * <p>The files carry no sector, so stocks from this provider have none. Prices are as traded, not
 * adjusted for splits or bonuses.
 */
@Component
public class BhavcopyMarketDataProvider implements MarketDataProvider {

    public static final String ID = "bhavcopy";

    private static final Logger log = LoggerFactory.getLogger(BhavcopyMarketDataProvider.class);
    private static final Pattern DATE_IN_NAME = Pattern.compile("(?<!\\d)(\\d{8})(?!\\d)");
    private static final DateTimeFormatter NAME_DATE = DateTimeFormatter.BASIC_ISO_DATE;

    private final BhavcopyProperties properties;
    private final BhavcopyFileParser parser;
    private final Set<String> wanted;
    private final Map<Path, CachedDay> cache;

    /** A parsed file, valid for as long as the file itself is unchanged. */
    private record CachedDay(long modified, long size, Day day) {
    }

    public BhavcopyMarketDataProvider(BhavcopyProperties properties) {
        this.properties = properties;
        this.parser = new BhavcopyFileParser(properties);
        this.wanted = new TreeSet<>();
        properties.symbols().forEach(symbol -> wanted.add(symbol.trim().toUpperCase(Locale.ROOT)));
        int capacity = properties.cacheDays();
        this.cache = new LinkedHashMap<>(64, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<Path, CachedDay> eldest) {
                return size() > capacity;
            }
        };
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public ProviderCapabilities capabilities() {
        return new ProviderCapabilities(false, false, false);
    }

    /** The stocks of the newest file: what was listed and traded on the latest day there is data for. */
    @Override
    public List<InstrumentInfo> listInstruments(Exchange exchange) {
        if (exchange != Exchange.NSE) {
            return List.of();
        }
        NavigableMap<LocalDate, Path> files = files();
        if (files.isEmpty()) {
            throw new MarketDataException("There is no end-of-day file in " + directory() + ".", false);
        }
        Day newest = day(files.lastEntry().getValue(), files.lastKey());
        List<InstrumentInfo> instruments = new ArrayList<>();
        for (Row row : newest.rows().values()) {
            if (wanted.isEmpty() || wanted.contains(row.instrument().symbol())) {
                instruments.add(row.instrument());
            }
        }
        if (!wanted.isEmpty() && instruments.size() < wanted.size()) {
            Set<String> absent = new TreeSet<>(wanted);
            instruments.forEach(instrument -> absent.remove(instrument.symbol()));
            log.warn("Not in the end-of-day file of {}: {}", newest.date(), absent);
        }
        return instruments;
    }

    @Override
    public List<Candle> dailyCandles(Exchange exchange, String symbol, LocalDate from, LocalDate to) {
        if (exchange != Exchange.NSE || from.isAfter(to)) {
            return List.of();
        }
        List<Candle> candles = new ArrayList<>();
        files().subMap(from, true, to, true).forEach((date, file) -> {
            Row row = day(file, date).rows().get(symbol.toUpperCase(Locale.ROOT));
            if (row != null) {
                candles.add(row.candle());
            }
        });
        return candles;
    }

    /** The files of the directory by the day in their name. */
    private NavigableMap<LocalDate, Path> files() {
        Path directory = directory();
        NavigableMap<LocalDate, Path> files = new TreeMap<>();
        try (Stream<Path> entries = Files.list(directory)) {
            entries.filter(Files::isRegularFile).forEach(file -> {
                String name = file.getFileName().toString();
                String lower = name.toLowerCase(Locale.ROOT);
                if (!lower.endsWith(".csv") && !lower.endsWith(".zip")) {
                    return;
                }
                LocalDate date = dateIn(name);
                if (date == null) {
                    log.warn("Ignoring {}: no date (yyyyMMdd) in its name", name);
                    return;
                }
                Path other = files.get(date);
                // Two files for one day: the plain CSV wins, then the name, so the choice is stable.
                if (other == null || preferred(file, other)) {
                    files.put(date, file);
                }
            });
        } catch (IOException e) {
            // A directory that cannot be listed may be a network drive that comes back.
            throw new MarketDataException("The directory " + directory + " cannot be read: " + e.getMessage(),
                    true, e);
        }
        return files;
    }

    private Path directory() {
        if (properties.directory().isBlank()) {
            throw new MarketDataException(
                    "No directory is set for end-of-day files (stockpulse.market-data.bhavcopy.directory).", false);
        }
        Path directory = Path.of(properties.directory());
        if (!Files.isDirectory(directory)) {
            throw new MarketDataException("The directory for end-of-day files does not exist: " + directory, false);
        }
        return directory;
    }

    private static boolean preferred(Path candidate, Path current) {
        boolean candidateCsv = candidate.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".csv");
        boolean currentCsv = current.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".csv");
        if (candidateCsv != currentCsv) {
            return candidateCsv;
        }
        return candidate.getFileName().toString().compareTo(current.getFileName().toString()) < 0;
    }

    static LocalDate dateIn(String fileName) {
        Matcher matcher = DATE_IN_NAME.matcher(fileName);
        while (matcher.find()) {
            try {
                return LocalDate.parse(matcher.group(1), NAME_DATE);
            } catch (DateTimeParseException e) {
                // eight digits that are not a date; look further
            }
        }
        return null;
    }

    private Day day(Path file, LocalDate date) {
        try {
            BasicFileAttributes attributes = Files.readAttributes(file, BasicFileAttributes.class);
            long modified = attributes.lastModifiedTime().toMillis();
            synchronized (cache) {
                CachedDay cached = cache.get(file);
                if (cached != null && cached.modified() == modified && cached.size() == attributes.size()) {
                    return cached.day();
                }
            }
            Day day = parser.parse(file.getFileName().toString(), date, read(file));
            if (day.skipped() > 0) {
                log.warn("{}: {} rows could not be read and were left out", file.getFileName(), day.skipped());
            }
            synchronized (cache) {
                cache.put(file, new CachedDay(modified, attributes.size(), day));
            }
            return day;
        } catch (IOException e) {
            throw new MarketDataException("The file " + file.getFileName() + " cannot be read: " + e.getMessage(),
                    true, e);
        }
    }

    private static List<String> read(Path file) throws IOException {
        if (!file.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".zip")) {
            return Files.readAllLines(file, StandardCharsets.UTF_8);
        }
        try (InputStream in = Files.newInputStream(file); ZipInputStream zip = new ZipInputStream(in)) {
            for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                if (!entry.isDirectory() && entry.getName().toLowerCase(Locale.ROOT).endsWith(".csv")) {
                    BufferedReader reader = new BufferedReader(new InputStreamReader(zip, StandardCharsets.UTF_8));
                    return reader.lines().toList();
                }
            }
        }
        throw new MarketDataException("The archive " + file.getFileName() + " holds no CSV file.", false);
    }
}
