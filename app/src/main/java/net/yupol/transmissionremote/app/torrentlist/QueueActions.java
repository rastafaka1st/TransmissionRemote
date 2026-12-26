package net.yupol.transmissionremote.app.torrentlist;

import android.content.Context;
import android.util.Log;
import android.widget.Toast;

import androidx.annotation.IdRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.octo.android.robospice.persistence.exception.SpiceException;
import com.octo.android.robospice.request.listener.RequestListener;

import net.yupol.transmissionremote.app.R;
import net.yupol.transmissionremote.app.transport.TransportManager;
import net.yupol.transmissionremote.app.transport.request.QueueMoveRequest;
import net.yupol.transmissionremote.app.transport.request.QueueMoveRequest.Direction;

/** Handles items of the "Queue" submenu. */
public final class QueueActions {

    private static final String TAG = QueueActions.class.getSimpleName();

    private QueueActions() {}

    /** @return {@code null} if the menu item doesn't belong to the "Queue" submenu */
    @Nullable
    public static Direction directionForMenuItem(@IdRes int itemId) {
        if (itemId == R.id.action_queue_top) return Direction.TOP;
        if (itemId == R.id.action_queue_up) return Direction.UP;
        if (itemId == R.id.action_queue_down) return Direction.DOWN;
        if (itemId == R.id.action_queue_bottom) return Direction.BOTTOM;
        return null;
    }

    public static void move(@NonNull Context context, @NonNull TransportManager transportManager,
                            @NonNull Direction direction, @Nullable Runnable onMoved, int... torrentIds) {
        final Context appContext = context.getApplicationContext();
        transportManager.doRequest(new QueueMoveRequest(direction, torrentIds), new RequestListener<Void>() {
            @Override
            public void onRequestSuccess(Void aVoid) {
                Toast.makeText(appContext, R.string.queue_moved, Toast.LENGTH_SHORT).show();
                if (onMoved != null) onMoved.run();
            }

            @Override
            public void onRequestFailure(SpiceException spiceException) {
                Log.e(TAG, "Failed to change queue position", spiceException);
                Toast.makeText(appContext, R.string.queue_move_failed, Toast.LENGTH_LONG).show();
            }
        });
    }
}
