package net.yupol.transmissionremote.app.transport.request;

import android.util.Base64;
import android.util.Log;

import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

public class AddTorrentByFileRequest extends AddTorrentRequest {

    private static final String TAG = AddTorrentByFileRequest.class.getSimpleName();

    private String metaInfo;
    private final int[] unwantedFiles;

    public AddTorrentByFileRequest(byte[] torrentFileContent, String destination, boolean paused) {
        this(torrentFileContent, destination, paused, null);
    }

    /** @param unwantedFiles indices of files that must not be downloaded */
    public AddTorrentByFileRequest(byte[] torrentFileContent, String destination, boolean paused, @Nullable int[] unwantedFiles) {
        super(destination, paused);
        this.unwantedFiles = unwantedFiles;
        metaInfo = Base64.encodeToString(torrentFileContent, Base64.DEFAULT);
    }

    @Override
    protected JSONObject getArguments() {
        JSONObject args = super.getArguments();
        try {
            args.put("metainfo", metaInfo);
            if (unwantedFiles != null && unwantedFiles.length > 0) {
                JSONArray indices = new JSONArray();
                for (int index : unwantedFiles) indices.put(index);
                args.put("files-unwanted", indices);
            }
        } catch (JSONException e) {
            Log.e(TAG, "Error while creating json object");
        }
        return args;
    }
}
