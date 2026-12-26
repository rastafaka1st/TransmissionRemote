package net.yupol.transmissionremote.app.model;

/** A file listed inside a torrent. Its position in the list is the index used by Transmission. */
public final class TorrentFile {

    public final String path;
    public final long length;
    /** Alignment filler (BEP 47), of no interest to the user. */
    public final boolean isPadding;

    public TorrentFile(String path, long length, boolean isPadding) {
        this.path = path;
        this.length = length;
        this.isPadding = isPadding;
    }
}
