package net.yupol.transmissionremote.app.opentorrent;

import android.os.Bundle;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import net.yupol.transmissionremote.app.model.TorrentFile;

import java.util.List;

/** Selects files of a torrent that is not added yet. Must be a child of a {@link Host} fragment. */
public class SelectFilesDialogFragment extends FilePickerDialogFragment {

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        Host host = getSelectionHost();
        // The files may be missing if they were downloaded and must be downloaded again
        if (host == null || host.getTorrentFiles().isEmpty()) {
            dismissAllowingStateLoss();
        } else {
            setFiles(host.getTorrentFiles(), host.getUnwantedFiles());
        }
    }

    @Override
    protected void onFilesConfirmed(@NonNull int[] unwanted) {
        Host host = getSelectionHost();
        if (host != null) host.onFilesSelected(unwanted);
    }

    @Nullable
    private Host getSelectionHost() {
        Fragment parent = getParentFragment();
        return parent instanceof Host ? (Host) parent : null;
    }

    public interface Host {
        @NonNull List<TorrentFile> getTorrentFiles();
        @Nullable int[] getUnwantedFiles();
        void onFilesSelected(@NonNull int[] unwanted);
    }
}
