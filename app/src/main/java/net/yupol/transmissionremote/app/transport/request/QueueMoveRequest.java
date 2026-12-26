package net.yupol.transmissionremote.app.transport.request;

public class QueueMoveRequest extends TorrentActionRequest {

    public enum Direction {
        TOP("queue-move-top"),
        UP("queue-move-up"),
        DOWN("queue-move-down"),
        BOTTOM("queue-move-bottom");

        private final String method;

        Direction(String method) {
            this.method = method;
        }
    }

    public QueueMoveRequest(Direction direction, int... torrentIds) {
        super(direction.method, torrentIds);
    }
}
