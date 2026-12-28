package com.stockpulse.marketdata.provider.bhavcopy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.stockpulse.common.market.Candle;
import com.stockpulse.common.market.Exchange;
import com.stockpulse.marketdata.provider.InstrumentInfo;
import com.stockpulse.marketdata.provider.MarketDataException;
import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The files written here are test fixtures in the layout of an end-of-day file. Their symbols and
 * numbers are made up for the test and are not market data.
 */
class BhavcopyMarketDataProviderTest {

    private static final String HEADER = "TradDt,BizDt,Sgmt,Src,FinInstrmTp,FinInstrmId,ISIN,TckrSymb,SctySrs,"
            + "FinInstrmNm,OpnPric,HghPric,LwPric,ClsPric,LastPric,PrvsClsgPric,TtlTradgVol,TtlTrfVal";
    private static final LocalDate MONDAY = LocalDate.of(2025, 3, 3);
    private static final LocalDate TUESDAY = LocalDate.of(2025, 3, 4);
    private static final LocalDate WEDNESDAY = LocalDate.of(2025, 3, 5);

    @TempDir
    Path directory;

    @Test
    void candlesComeFromTheFilesOfTheAskedDaysOldestFirst() throws IOException {
        write(MONDAY, row(MONDAY, "AAA", "EQ", "100.00", "104.50", "99.00", "103.25", "150000"));
        write(TUESDAY, row(TUESDAY, "AAA", "EQ", "103.00", "106.00", "102.50", "105.00", "120000"));
        write(WEDNESDAY, row(WEDNESDAY, "AAA", "EQ", "105.00", "105.50", "101.00", "101.75", "90000"));

        List<Candle> candles = provider().dailyCandles(Exchange.NSE, "AAA", MONDAY, TUESDAY);

        assertThat(candles).containsExactly(
                new Candle(MONDAY, new BigDecimal("100.00"), new BigDecimal("104.50"), new BigDecimal("99.00"),
                        new BigDecimal("103.25"), 150000),
                new Candle(TUESDAY, new BigDecimal("103.00"), new BigDecimal("106.00"), new BigDecimal("102.50"),
                        new BigDecimal("105.00"), 120000));
    }

    @Test
    void aDayWithoutAFileOrWithoutTheStockIsADayWithoutData() throws IOException {
        write(MONDAY, row(MONDAY, "AAA", "EQ", "100", "104", "99", "103", "1000"));
        // No file for Tuesday; on Wednesday the stock did not trade.
        write(WEDNESDAY, row(WEDNESDAY, "BBB", "EQ", "50", "51", "49", "50", "700"));

        assertThat(provider().dailyCandles(Exchange.NSE, "AAA", MONDAY, WEDNESDAY)).extracting(Candle::date)
                .containsExactly(MONDAY);
        assertThat(provider().dailyCandles(Exchange.NSE, "AAA", TUESDAY, TUESDAY)).isEmpty();
        assertThat(provider().dailyCandles(Exchange.NSE, "UNKNOWN", MONDAY, WEDNESDAY)).isEmpty();
        assertThat(provider().dailyCandles(Exchange.BSE, "AAA", MONDAY, WEDNESDAY)).isEmpty();
    }

    @Test
    void onlyTheConfiguredSeriesIsRead() throws IOException {
        write(MONDAY,
                row(MONDAY, "AAA", "EQ", "100", "104", "99", "103", "1000"),
                row(MONDAY, "AAA", "BE", "900", "901", "899", "900", "5"),
                row(MONDAY, "GOLDETF", "GB", "60", "61", "59", "60", "10"));

        BhavcopyMarketDataProvider provider = provider();

        assertThat(provider.listInstruments(Exchange.NSE)).extracting(InstrumentInfo::symbol).containsExactly("AAA");
        assertThat(provider.dailyCandles(Exchange.NSE, "AAA", MONDAY, MONDAY)).extracting(Candle::close)
                .containsExactly(new BigDecimal("103"));
    }

    @Test
    void theStockListIsThatOfTheNewestFile() throws IOException {
        write(MONDAY, row(MONDAY, "OLD", "EQ", "10", "11", "9", "10", "100"));
        write(TUESDAY,
                "2025-03-04,2025-03-04,CM,NSE,STK,1,INE000A01001,AAA,EQ,\"Alpha, Beta & Co Ltd\",100,104,99,103,103,"
                        + "100,1000,103000",
                row(TUESDAY, "BBB", "EQ", "50", "51", "49", "50", "700"));

        List<InstrumentInfo> instruments = provider().listInstruments(Exchange.NSE);

        assertThat(instruments).containsExactly(
                new InstrumentInfo("AAA", "Alpha, Beta & Co Ltd", "INE000A01001", null, "EQ"),
                new InstrumentInfo("BBB", "BBB Ltd", "INE000BBB", null, "EQ"));
        assertThat(provider().listInstruments(Exchange.BSE)).isEmpty();
    }

    @Test
    void theStockListCanBeLimitedToNamedSymbols() throws IOException {
        write(MONDAY,
                row(MONDAY, "AAA", "EQ", "100", "104", "99", "103", "1000"),
                row(MONDAY, "BBB", "EQ", "50", "51", "49", "50", "700"),
                row(MONDAY, "CCC", "EQ", "20", "21", "19", "20", "300"));

        BhavcopyMarketDataProvider provider = new BhavcopyMarketDataProvider(
                properties(directory.toString(), List.of("ccc", "AAA", "NOTLISTED")));

        assertThat(provider.listInstruments(Exchange.NSE)).extracting(InstrumentInfo::symbol)
                .containsExactly("AAA", "CCC");
    }

    @Test
    void zippedFilesAreRead() throws IOException {
        Path zip = directory.resolve("BhavCopy_NSE_CM_0_0_0_20250303_F_0000.csv.zip");
        try (OutputStream out = Files.newOutputStream(zip); ZipOutputStream archive = new ZipOutputStream(out)) {
            archive.putNextEntry(new ZipEntry("BhavCopy_NSE_CM_0_0_0_20250303_F_0000.csv"));
            archive.write((HEADER + "\n" + row(MONDAY, "AAA", "EQ", "100", "104", "99", "103", "1000") + "\n")
                    .getBytes(StandardCharsets.UTF_8));
            archive.closeEntry();
        }

        assertThat(provider().dailyCandles(Exchange.NSE, "AAA", MONDAY, MONDAY)).hasSize(1);
    }

    @Test
    void aChangedFileIsReadAgain() throws IOException {
        Path file = write(MONDAY, row(MONDAY, "AAA", "EQ", "100", "104", "99", "103", "1000"));
        BhavcopyMarketDataProvider provider = provider();
        assertThat(provider.dailyCandles(Exchange.NSE, "AAA", MONDAY, MONDAY)).extracting(Candle::close)
                .containsExactly(new BigDecimal("103"));

        Files.writeString(file, HEADER + "\n" + row(MONDAY, "AAA", "EQ", "100", "104", "99", "101.5", "1000") + "\n");

        assertThat(provider.dailyCandles(Exchange.NSE, "AAA", MONDAY, MONDAY)).extracting(Candle::close)
                .containsExactly(new BigDecimal("101.5"));
    }

    @Test
    void aRowWithAnUnreadableNumberIsLeftOutAndTheRestIsKept() throws IOException {
        write(MONDAY,
                row(MONDAY, "AAA", "EQ", "100", "-", "99", "103", "1000"),
                row(MONDAY, "BBB", "EQ", "50", "51", "49", "50", "700.5"),
                row(MONDAY, "CCC", "EQ", "20", "21", "19", "20", "300"));

        assertThat(provider().listInstruments(Exchange.NSE)).extracting(InstrumentInfo::symbol)
                .containsExactly("CCC");
    }

    @Test
    void aFileWithOtherColumnsIsRefusedNamingThem() throws IOException {
        Files.writeString(directory.resolve("cm_20250303.csv"), "SYMBOL,SERIES,OPEN,HIGH,LOW,CLOSE\nAAA,EQ,1,2,1,2\n");

        assertThatThrownBy(() -> provider().listInstruments(Exchange.NSE))
                .isInstanceOfSatisfying(MarketDataException.class, e -> assertThat(e.isRetryable()).isFalse())
                .hasMessageContaining("cm_20250303.csv")
                .hasMessageContaining("no column TradDt, TckrSymb")
                .hasMessageContaining("stockpulse.market-data.bhavcopy.columns");
    }

    @Test
    void otherColumnNamesAndDateFormatsCanBeConfigured() throws IOException {
        Files.writeString(directory.resolve("cm_20250303.csv"),
                "SYMBOL,SERIES,NAME,ISIN,OPEN,HIGH,LOW,CLOSE,QTY,DAY\nAAA,EQ,Alpha Ltd,,1,2,1,2,10,03-Mar-2025\n");
        BhavcopyProperties configured = new BhavcopyProperties(directory.toString(), List.of(), "EQ", "dd-MMM-yyyy",
                10, new BhavcopyProperties.Columns("DAY", "SYMBOL", "SERIES", "NAME", "ISIN", "OPEN", "HIGH", "LOW",
                "CLOSE", "QTY"));

        BhavcopyMarketDataProvider provider = new BhavcopyMarketDataProvider(configured);

        assertThat(provider.listInstruments(Exchange.NSE))
                .containsExactly(new InstrumentInfo("AAA", "Alpha Ltd", null, null, "EQ"));
        assertThat(provider.dailyCandles(Exchange.NSE, "AAA", MONDAY, MONDAY)).hasSize(1);
    }

    @Test
    void aFileWhoseRowsAreForAnotherDayIsRefused() throws IOException {
        Files.writeString(directory.resolve("BhavCopy_NSE_CM_0_0_0_20250303_F_0000.csv"),
                HEADER + "\n" + row(TUESDAY, "AAA", "EQ", "100", "104", "99", "103", "1000") + "\n");

        assertThatThrownBy(() -> provider().dailyCandles(Exchange.NSE, "AAA", MONDAY, MONDAY))
                .isInstanceOf(MarketDataException.class)
                .hasMessageContaining("is for 2025-03-04, but the file name says 2025-03-03");
    }

    @Test
    void aMissingDirectoryOrAnEmptyOneIsReportedPlainly() {
        assertThatThrownBy(() -> new BhavcopyMarketDataProvider(properties("", List.of()))
                .listInstruments(Exchange.NSE))
                .isInstanceOf(MarketDataException.class).hasMessageContaining("No directory is set");
        assertThatThrownBy(() -> new BhavcopyMarketDataProvider(
                properties(directory.resolve("absent").toString(), List.of())).listInstruments(Exchange.NSE))
                .isInstanceOf(MarketDataException.class).hasMessageContaining("does not exist");
        assertThatThrownBy(() -> provider().listInstruments(Exchange.NSE))
                .isInstanceOf(MarketDataException.class).hasMessageContaining("no end-of-day file");
    }

    @Test
    void theDayIsTakenFromTheFileName() {
        assertThat(BhavcopyMarketDataProvider.dateIn("BhavCopy_NSE_CM_0_0_0_20250303_F_0000.csv")).isEqualTo(MONDAY);
        assertThat(BhavcopyMarketDataProvider.dateIn("cm_20250304.zip")).isEqualTo(TUESDAY);
        assertThat(BhavcopyMarketDataProvider.dateIn("notes_99999999.csv")).isNull();
        assertThat(BhavcopyMarketDataProvider.dateIn("readme.csv")).isNull();
    }

    @Test
    void theDataIsNotSampleData() {
        assertThat(provider().capabilities().sampleData()).isFalse();
        assertThat(provider().id()).isEqualTo("bhavcopy");
    }

    @Test
    void csvCellsMayBeQuoted() {
        assertThat(BhavcopyFileParser.split("a,\"b, c\",\"say \"\"hi\"\"\",,e"))
                .containsExactly("a", "b, c", "say \"hi\"", "", "e");
    }

    private BhavcopyMarketDataProvider provider() {
        return new BhavcopyMarketDataProvider(properties(directory.toString(), List.of()));
    }

    private static BhavcopyProperties properties(String directory, List<String> symbols) {
        return new BhavcopyProperties(directory, symbols, "EQ", "yyyy-MM-dd", 10, new BhavcopyProperties.Columns(
                "TradDt", "TckrSymb", "SctySrs", "FinInstrmNm", "ISIN", "OpnPric", "HghPric", "LwPric", "ClsPric",
                "TtlTradgVol"));
    }

    private Path write(LocalDate day, String... rows) throws IOException {
        Path file = directory.resolve("BhavCopy_NSE_CM_0_0_0_" + day.toString().replace("-", "") + "_F_0000.csv");
        Files.writeString(file, HEADER + "\n" + String.join("\n", rows) + "\n");
        return file;
    }

    private static String row(LocalDate day, String symbol, String series, String open, String high, String low,
                              String close, String volume) {
        return String.join(",", day.toString(), day.toString(), "CM", "NSE", "STK", "1", "INE000" + symbol, symbol,
                series, symbol + " Ltd", open, high, low, close, close, open, volume, "0");
    }
}
