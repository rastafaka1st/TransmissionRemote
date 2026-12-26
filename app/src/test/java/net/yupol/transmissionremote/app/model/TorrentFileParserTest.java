package net.yupol.transmissionremote.app.model;

import static com.google.common.truth.Truth.assertThat;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

public class TorrentFileParserTest {

    private static String str(String s) {
        return s.getBytes(StandardCharsets.UTF_8).length + ":" + s;
    }

    private static List<TorrentFile> parse(String torrent) {
        return TorrentFileParser.parse(torrent.getBytes(StandardCharsets.UTF_8));
    }

    private static final String MULTI = "d" + str("announce") + str("http://t") + str("info") + "d" + str("files") + "l"
            + "d" + str("length") + "i10e" + str("path") + "l" + str("Сезон 1") + str("b.mkv") + "ee"
            + "d" + str("attr") + str("p") + str("length") + "i5e" + str("path") + "l" + str(".pad") + str("5") + "ee"
            + "d" + str("length") + "i5000000000e" + str("path") + "l" + str("a.mkv") + "ee"
            + "e" + str("name") + str("Сериал") + str("pieces") + str("i1e") + "ee";

    @Test
    public void multipleFilesKeepOrder() {
        List<TorrentFile> files = parse(MULTI);
        assertThat(files).hasSize(3);
        assertThat(files.get(0).path).isEqualTo("Сериал/Сезон 1/b.mkv");
        assertThat(files.get(0).length).isEqualTo(10);
        assertThat(files.get(1).isPadding).isTrue();
        assertThat(files.get(2).path).isEqualTo("Сериал/a.mkv");
        assertThat(files.get(2).length).isEqualTo(5000000000L);
        assertThat(files.get(2).isPadding).isFalse();
    }

    @Test
    public void singleFile() {
        List<TorrentFile> files = parse("d4:infod6:lengthi7e4:name5:a.isoee");
        assertThat(files).hasSize(1);
        assertThat(files.get(0).path).isEqualTo("a.iso");
    }

    @Test
    public void invalidContentGivesEmptyList() {
        assertThat(parse("")).isEmpty();
        assertThat(parse("<html></html>")).isEmpty();
        assertThat(parse("d4:info")).isEmpty();
        assertThat(parse("999999999999:a")).isEmpty();
        assertThat(parse("d4:infoi1ee")).isEmpty();
        char[] nested = new char[100000];
        Arrays.fill(nested, 'l');
        assertThat(parse(new String(nested))).isEmpty();
        byte[] full = MULTI.getBytes(StandardCharsets.UTF_8);
        for (int i = 0; i < full.length; i++) {
            assertThat(TorrentFileParser.parse(Arrays.copyOf(full, i))).isEmpty();
        }
    }
}
