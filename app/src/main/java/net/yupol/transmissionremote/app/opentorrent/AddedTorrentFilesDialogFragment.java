package net.yupol.transmissionremote.app.opentorrent;

import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.Lifecycle;

import com.octo.android.robospice.persistence.exception.SpiceException;
import com.octo.android.robospice.request.listener.RequestListener;

import net.yupol.transmissionremote.app.R;
import net.yupol.transmissionremote.app.model.TorrentFile;
import net.yupol.transmissionremote.app.model.json.File;
import net.yupol.transmissionremote.app.model.json.TorrentInfo;
import net.yupol.transmissionremote.app.transport.BaseSpiceActivity;
import net.yupol.transmissionremote.app.transport.TransportManager;
import net.yupol.transmissionremote.app.transport.request.StartTorrentRequest;
import net.yupol.transmissionremote.app.transport.request.StopTorrentRequest;
import net.yupol.transmissionremote.app.transport.request.TorrentInfoGetRequest;
import net.yupol.transmissionremote.app.transport.request.TorrentRemoveRequest;
import net.yupol.transmissionremote.app.transport.request.TorrentSetRequest;

import java.util.ArrayList;
import java.util.List;

/**
 * Selects files of a torrent added by a magnet link. The file list is known only after the server
 * has received it from peers, so the torrent has to be running until then. It is paused while
 * the user selects files.
 */
public class AddedTorrentFilesDialogFragment extends FilePickerDialogFragment {

    private static final String TAG = AddedTorrentFilesDialogFragment.class.getSimpleName();

    private static final String ARG_TORRENT_ID = "arg_torrent_id";
    private static final String ARG_START = "arg_start";
    private static final long POLL_INTERVAL_MS = 2000;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable pollRunnable = this::requestFiles;
    private boolean isFirstStart;

    public static AddedTorrentFilesDialogFragment newInstance(int torrentId, boolean startWhenSelected) {
        Bundle args = new Bundle();
        args.putInt(ARG_TORRENT_ID, torrentId);
        args.putBoolean(ARG_START, startWhenSelected);
        AddedTorrentFilesDialogFragment fragment = new AddedTorrentFilesDialogFragment();
        fragment.setArguments(args);
        return fragment;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        isFirstStart = savedInstanceState == null;
    }

    @Override
    public void onStart() {
        super.onStart();
        if (hasFiles()) return;
        if (!isFirstStart) {
            requestFiles();
            return;
        }

        // A torrent waiting in the download queue never receives its file list
        isFirstStart = false;
        getTransportManager().doRequest(new StartTorrentRequest(new int[] { getTorrentId() }, true), new RequestListener<Void>() {
            @Override
            public void onRequestSuccess(Void aVoid) {
                if (isWaiting()) requestFiles();
            }

            @Override
            public void onRequestFailure(SpiceException spiceException) {
                if (isWaiting()) requestFiles();
            }
        });
    }

    @Override
    public void onStop() {
        handler.removeCallbacks(pollRunnable);
        super.onStop();
    }

    private void requestFiles() {
        handler.removeCallbacks(pollRunnable);
        getTransportManager().doRequest(new TorrentInfoGetRequest(getTorrentId()), new RequestListener<TorrentInfo>() {
            @Override
            public void onRequestSuccess(TorrentInfo torrentInfo) {
                if (!isWaiting()) return;
                File[] files = torrentInfo.getFiles();
                if (files == null || files.length == 0) {
                    handler.postDelayed(pollRunnable, POLL_INTERVAL_MS);
                } else {
                    onFilesReceived(files);
                }
            }

            @Override
            public void onRequestFailure(SpiceException spiceException) {
                if (isWaiting()) handler.postDelayed(pollRunnable, POLL_INTERVAL_MS);
            }
        });
    }

    private boolean isWaiting() {
        return isAdded() && !hasFiles() && getLifecycle().getCurrentState().isAtLeast(Lifecycle.State.STARTED);
    }

    private void onFilesReceived(File[] files) {
        if (files.length == 1) {
            Toast.makeText(requireContext().getApplicationContext(), R.string.select_files_single, Toast.LENGTH_SHORT).show();
            if (!isStartRequested()) stopTorrent();
            dismiss();
            return;
        }
        stopTorrent();
        List<TorrentFile> torrentFiles = new ArrayList<>(files.length);
        for (File file : files) {
            torrentFiles.add(new TorrentFile(file.getPath(), file.getLength(), false));
        }
        setFiles(torrentFiles, null);
    }

    @Override
    protected void onFilesConfirmed(@NonNull int[] unwanted) {
        final int id = getTorrentId();
        final boolean start = isStartRequested();
        final TransportManager transportManager = getTransportManager();
        if (unwanted.length == 0) {
            if (start) transportManager.doRequest(new StartTorrentRequest(id), null);
            return;
        }

        final Context appContext = requireContext().getApplicationContext();
        transportManager.doRequest(TorrentSetRequest.builder(id).filesUnwanted(unwanted).build(), new RequestListener<Void>() {
            @Override
            public void onRequestSuccess(Void aVoid) {
                if (start) transportManager.doRequest(new StartTorrentRequest(id), null);
            }

            @Override
            public void onRequestFailure(SpiceException spiceException) {
                Log.e(TAG, "Failed to select files", spiceException);
                Toast.makeText(appContext, R.string.select_files_failed, Toast.LENGTH_LONG).show();
            }
        });
    }

    /** The torrent was added only a moment ago, so cancelling removes it with everything it has downloaded. */
    @Override
    protected void onPickerCancelled() {
        final int id = getTorrentId();
        final TransportManager transportManager = getTransportManager();
        final Context appContext = requireContext().getApplicationContext();
        transportManager.doRequest(new TorrentInfoGetRequest(id), new RequestListener<TorrentInfo>() {
            @Override
            public void onRequestSuccess(TorrentInfo info) {
                if (info.getFiles() == null) return; // Already removed
                // If there is more data than was downloaded, the files existed before the torrent was added
                boolean hadData = info.getHaveValid() + info.getHaveUnchecked() > info.getDownloadedEver();
                removeTorrent(transportManager, appContext, id, !hadData);
            }

            @Override
            public void onRequestFailure(SpiceException spiceException) {
                Log.e(TAG, "Failed to get torrent info", spiceException);
                Toast.makeText(appContext, R.string.remove_failed, Toast.LENGTH_LONG).show();
            }
        });
    }

    private static void removeTorrent(TransportManager transportManager, Context appContext, int id, boolean removeData) {
        transportManager.doRequest(new TorrentRemoveRequest(new int[] { id }, removeData), new RequestListener<Void>() {
            @Override
            public void onRequestSuccess(Void aVoid) {
                Toast.makeText(appContext,
                        removeData ? R.string.select_files_cancelled : R.string.select_files_cancelled_data_kept,
                        Toast.LENGTH_LONG).show();
            }

            @Override
            public void onRequestFailure(SpiceException spiceException) {
                Log.e(TAG, "Failed to remove torrent", spiceException);
                Toast.makeText(appContext, R.string.remove_failed, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void stopTorrent() {
        getTransportManager().doRequest(new StopTorrentRequest(getTorrentId()), null);
    }

    private int getTorrentId() {
        return requireArguments().getInt(ARG_TORRENT_ID);
    }

    private boolean isStartRequested() {
        return requireArguments().getBoolean(ARG_START);
    }

    private TransportManager getTransportManager() {
        return ((BaseSpiceActivity) requireActivity()).getTransportManager();
    }
}
