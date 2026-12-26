package net.yupol.transmissionremote.app.model;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads the list of files from the content of a .torrent file.
 */
public final class TorrentFileParser {

    private static final int MAX_DEPTH = 64;

    private final byte[] data;
    private int pos = 0;

    private TorrentFileParser(byte[] data) {
        this.data = data;
    }

    /**
     * @return files in the order used by Transmission, or an empty list if the content
     * is not a valid torrent or its files can't be determined
     */
    public static List<TorrentFile> parse(byte[] data) {
        try {
            return readFiles(new TorrentFileParser(data).readValue(0));
        } catch (IllegalArgumentException e) {
            return new ArrayList<>();
        }
    }

    private static List<TorrentFile> readFiles(Object root) {
        Map<?, ?> info = asMap(asMap(root).get("info"));
        String name = firstString(info, "name.utf-8", "name");
        List<TorrentFile> result = new ArrayList<>();

        if (!info.containsKey("files")) {
            if (info.get("length") instanceof Long) {
                result.add(new TorrentFile(name, (Long) info.get("length"), false));
            }
            return result;
        }

        for (Object item : asList(info.get("files"))) {
            Map<?, ?> file = asMap(item);
            Object parts = file.containsKey("path.utf-8") ? file.get("path.utf-8") : file.get("path");
            StringBuilder path = new StringBuilder(name);
            for (Object part : asList(parts)) {
                path.append('/').append(asString(part));
            }
            Object length = file.get("length");
            if (!(length instanceof Long)) throw new IllegalArgumentException("No file length");
            boolean isPadding = file.containsKey("attr") && asString(file.get("attr")).contains("p");
            result.add(new TorrentFile(path.toString(), (Long) length, isPadding));
        }
        return result;
    }

    private Object readValue(int depth) {
        if (depth > MAX_DEPTH) throw new IllegalArgumentException("Too many nested values");
        byte type = peek();
        if (type == 'i') {
            pos++;
            return readNumber('e');
        }
        if (type == 'l') {
            pos++;
            List<Object> list = new ArrayList<>();
            while (peek() != 'e') list.add(readValue(depth + 1));
            pos++;
            return list;
        }
        if (type == 'd') {
            pos++;
            Map<String, Object> map = new HashMap<>();
            while (peek() != 'e') {
                String key = readBytes().toString();
                map.put(key, readValue(depth + 1));
            }
            pos++;
            return map;
        }
        return readBytes();
    }

    private Bytes readBytes() {
        long length = readNumber(':');
        if (length < 0 || length > data.length - pos) throw new IllegalArgumentException("Wrong string length");
        Bytes bytes = new Bytes(data, pos, (int) length);
        pos += (int) length;
        return bytes;
    }

    private long readNumber(char terminator) {
        int start = pos;
        while (peek() != terminator) pos++;
        // NumberFormatException is an IllegalArgumentException
        long number = Long.parseLong(new String(data, start, pos - start, StandardCharsets.US_ASCII));
        pos++;
        return number;
    }

    private byte peek() {
        if (pos >= data.length) throw new IllegalArgumentException("Unexpected end of data");
        return data[pos];
    }

    private static Map<?, ?> asMap(Object value) {
        if (value instanceof Map) return (Map<?, ?>) value;
        throw new IllegalArgumentException("Dictionary expected");
    }

    private static List<?> asList(Object value) {
        if (value instanceof List) return (List<?>) value;
        throw new IllegalArgumentException("List expected");
    }

    private static String asString(Object value) {
        if (value instanceof Bytes) return value.toString();
        throw new IllegalArgumentException("String expected");
    }

    private static String firstString(Map<?, ?> map, String... keys) {
        for (String key : keys) {
            if (map.containsKey(key)) return asString(map.get(key));
        }
        throw new IllegalArgumentException("No value for " + keys[0]);
    }

    /** Piece hashes take most of a torrent file, so strings are not copied until needed. */
    private static final class Bytes {
        private final byte[] data;
        private final int offset;
        private final int length;

        Bytes(byte[] data, int offset, int length) {
            this.data = data;
            this.offset = offset;
            this.length = length;
        }

        @Override
        public String toString() {
            return new String(data, offset, length, StandardCharsets.UTF_8);
        }
    }
}
