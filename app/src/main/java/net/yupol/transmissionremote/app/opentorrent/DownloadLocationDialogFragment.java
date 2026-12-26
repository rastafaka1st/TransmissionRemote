package net.yupol.transmissionremote.app.opentorrent;

import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.method.LinkMovementMethod;
import android.text.method.MovementMethod;
import android.text.style.ClickableSpan;
import android.util.Log;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.ListPopupWindow;
import androidx.databinding.DataBindingUtil;
import androidx.fragment.app.DialogFragment;

import com.google.common.base.Strings;
import com.octo.android.robospice.persistence.exception.SpiceException;
import com.octo.android.robospice.request.listener.RequestListener;

import net.yupol.transmissionremote.app.R;
import net.yupol.transmissionremote.app.TransmissionRemote;
import net.yupol.transmissionremote.app.databinding.DownloadLocationDialogBinding;
import net.yupol.transmissionremote.app.model.TorrentFile;
import net.yupol.transmissionremote.app.model.TorrentFileParser;
import net.yupol.transmissionremote.app.model.json.FreeSpace;
import net.yupol.transmissionremote.app.model.json.ServerSettings;
import net.yupol.transmissionremote.app.server.Server;
import net.yupol.transmissionremote.app.transport.BaseSpiceActivity;
import net.yupol.transmissionremote.app.transport.TransportManager;
import net.yupol.transmissionremote.app.transport.request.FreeSpaceRequest;
import net.yupol.transmissionremote.app.transport.request.SessionGetRequest;
import net.yupol.transmissionremote.app.utils.SimpleTextWatcher;
import net.yupol.transmissionremote.app.utils.TextUtils;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.net.URLConnection;
import java.util.Collections;
import java.util.List;

public class DownloadLocationDialogFragment extends DialogFragment implements SelectFilesDialogFragment.Host {

    private static final String TAG = DownloadLocationDialogFragment.class.getSimpleName();

    public static final String KEY_REQUEST_CODE = "key_request_code";
    public static final int REQUEST_CODE_BY_LOCAL_FILE = 0;
    public static final int REQUEST_CODE_BY_REMOTE_FILE = 1;
    public static final int REQUEST_CODE_BY_MAGNET = 2;
    public static final String KEY_FILE_BYTES = "key_file_bytes";
    public static final String KEY_FILE_URI = "key_file_uri";
    public static final String KEY_MAGNET_URI = "key_magnet_uri";
    /** int[], indices of files that must not be downloaded */
    public static final String KEY_UNWANTED_FILES = "key_unwanted_files";
    /** boolean, whether to ask for files after the torrent is added */
    public static final String KEY_SELECT_FILES_AFTER_ADDING = "key_select_files_after_adding";

    private static final String TAG_SELECT_FILES_DIALOG = "tag_select_files_dialog";
    private static final int REMOTE_FILE_TIMEOUT_MS = 15_000;
    private static final int REMOTE_FILE_MAX_SIZE = 10 * 1024 * 1024;

    private static final String KEY_LOADING_IN_PROGRESS = "key_loading_in_progress";

    private OnDownloadLocationSelectedListener listener;
    private FreeSpaceRequest currentRequest;
    private FreeSpace freeSpace;
    private DownloadLocationDialogBinding binding;
    private SessionGetRequest sessionGetRequest;
    private TransmissionRemote app;

    private ListPopupWindow downloadLocationsPopup;

    /** Content of a remote torrent file. Not saved in arguments because it may be too large. */
    @Nullable private byte[] remoteFileBytes;
    @Nullable private List<TorrentFile> torrentFiles;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        app = TransmissionRemote.getApplication(requireContext());
        if (requireArguments().getInt(KEY_REQUEST_CODE) == REQUEST_CODE_BY_REMOTE_FILE) {
            retrieveRemoteFile();
        }
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(Bundle savedInstanceState) {
        binding = DataBindingUtil.inflate(getLayoutInflater(),
                R.layout.download_location_dialog, null, false);

        AlertDialog dialog = new AlertDialog.Builder(requireContext())
                .setView(binding.getRoot())
                .setPositiveButton(R.string.add, null)
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        dialog.setCanceledOnTouchOutside(false);

        String defaultDownloadDir = TransmissionRemote.getInstance().defaultDownloadDir;
        boolean loadDefaultDownloadDir = defaultDownloadDir == null ||
                (savedInstanceState != null && savedInstanceState.getBoolean(KEY_LOADING_IN_PROGRESS, false));
        if (!loadDefaultDownloadDir) {
            binding.downloadLocationText.setText(defaultDownloadDir);
        } else {
            binding.setLoadingInProgress(true);
            dialog.setOnShowListener(new DialogInterface.OnShowListener() {
                @Override
                public void onShow(DialogInterface dialog) {
                    if (binding.getLoadingInProgress()) {
                        final AlertDialog alertDialog = (AlertDialog) getDialog();
                        if (alertDialog != null) {
                            alertDialog.getButton(DialogInterface.BUTTON_POSITIVE).setEnabled(false);
                        }
                    }
                }
            });
            sessionGetRequest = new SessionGetRequest();
            getTransportManager().doRequest(new SessionGetRequest(), new RequestListener<>() {
                @Override
                public void onRequestSuccess(ServerSettings serverSettings) {
                    binding.setLoadingInProgress(false);
                    binding.downloadLocationText.setText(Strings.nullToEmpty(serverSettings.getDownloadDir()));
                    AlertDialog dialog = (AlertDialog) getDialog();
                    if (dialog != null)
                        dialog.getButton(DialogInterface.BUTTON_POSITIVE).setEnabled(true);
                }

                @Override
                public void onRequestFailure(SpiceException spiceException) {
                    binding.setLoadingInProgress(false);
                    AlertDialog dialog = (AlertDialog) getDialog();
                    if (dialog != null)
                        dialog.getButton(DialogInterface.BUTTON_POSITIVE).setEnabled(true);
                }
            });
        }

        binding.downloadLocationDropdownButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!isDownloadLocationSuggestionsShown()) {
                    showDownloadLocationSuggestions(app.getActiveServer());
                } else {
                    hideDownloadLocationSuggestions();
                }
            }
        });

        binding.downloadLocationText.addTextChangedListener(new SimpleTextWatcher() {
            @Override
            public void afterTextChanged(Editable s) {
                if (!binding.getLoadingInProgress()) {
                    updateFreeSpaceInfo();
                }
            }
        });

        binding.selectFilesButton.setOnClickListener(v -> {
            if (getChildFragmentManager().findFragmentByTag(TAG_SELECT_FILES_DIALOG) == null) {
                new SelectFilesDialogFragment().show(getChildFragmentManager(), TAG_SELECT_FILES_DIALOG);
            }
        });
        updateSelectFilesButton();
        binding.selectFilesAfterAddingCheckbox.setVisibility(
                requireArguments().getInt(KEY_REQUEST_CODE) == REQUEST_CODE_BY_MAGNET ? View.VISIBLE : View.GONE);

        List<Server> servers = app.getServers();
        if (servers.size() > 1) {
            Server activeServer = app.getActiveServer();
            final ServerSpinnerAdapter serverAdapter = new ServerSpinnerAdapter(getContext(), servers);
            binding.serverSpinner.setAdapter(serverAdapter);
            binding.serverSpinner.setSelection(servers.indexOf(activeServer));
            binding.serverSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
                @Override
                public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                    Server server = serverAdapter.getItem(position);
                    if (server != null) {
                        listener.onServerSelected(server);
                        updateFreeSpaceInfo();
                    }
                }

                @Override
                public void onNothingSelected(AdapterView<?> parent) {
                }
            });
        } else {
            binding.serverSpinnerLayout.setVisibility(View.GONE);
        }

        return dialog;
    }

    @NonNull
    @Override
    public List<TorrentFile> getTorrentFiles() {
        if (torrentFiles == null) {
            byte[] bytes = remoteFileBytes != null ? remoteFileBytes : requireArguments().getByteArray(KEY_FILE_BYTES);
            if (bytes == null) return Collections.emptyList();
            torrentFiles = TorrentFileParser.parse(bytes);
        }
        return torrentFiles;
    }

    @Nullable
    @Override
    public int[] getUnwantedFiles() {
        return requireArguments().getIntArray(KEY_UNWANTED_FILES);
    }

    @Override
    public void onFilesSelected(@NonNull int[] unwanted) {
        requireArguments().putIntArray(KEY_UNWANTED_FILES, unwanted);
        updateSelectFilesButton();
    }

    private void updateSelectFilesButton() {
        FilePickerDialogFragment.Selection selection =
                FilePickerDialogFragment.Selection.of(getTorrentFiles(), getUnwantedFiles());
        binding.selectFilesButton.setVisibility(selection.totalCount > 1 ? View.VISIBLE : View.GONE);
        binding.selectFilesButton.setText(getString(R.string.select_files_button,
                selection.selectedCount, selection.totalCount, TextUtils.displayableSize(selection.selectedSize)));
    }

    /**
     * Downloads the torrent file in advance to show its files. If it fails, the torrent can still be
     * added without selecting files.
     */
    private void retrieveRemoteFile() {
        final Uri uri = requireArguments().getParcelable(KEY_FILE_URI);
        if (uri == null) return;
        final Handler mainHandler = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            final byte[] bytes = downloadFile(uri.toString());
            if (bytes == null || TorrentFileParser.parse(bytes).isEmpty()) return;
            mainHandler.post(() -> {
                if (!isAdded() || binding == null) return;
                remoteFileBytes = bytes;
                torrentFiles = null;
                updateSelectFilesButton();
            });
        }, "Torrent file download").start();
    }

    @Nullable
    private static byte[] downloadFile(String url) {
        try {
            URLConnection connection = new URL(url).openConnection();
            connection.setConnectTimeout(REMOTE_FILE_TIMEOUT_MS);
            connection.setReadTimeout(REMOTE_FILE_TIMEOUT_MS);
            try (InputStream stream = connection.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                int count;
                while ((count = stream.read(buffer)) >= 0) {
                    out.write(buffer, 0, count);
                    if (out.size() > REMOTE_FILE_MAX_SIZE) return null;
                }
                return out.toByteArray();
            }
        } catch (IOException | RuntimeException e) {
            Log.e(TAG, "Failed to retrieve torrent file", e);
            return null;
        }
    }

    private void showDownloadLocationSuggestions(Server server) {
        if (downloadLocationsPopup != null && downloadLocationsPopup.isShowing()) return;
        downloadLocationsPopup = new ListPopupWindow(requireContext());
        downloadLocationsPopup.setModal(false);

        final ArrayAdapter<String> downloadLocationAdapter = new ArrayAdapter<>(requireContext(),
                android.R.layout.simple_spinner_dropdown_item, server.getSavedDownloadLocations());
        downloadLocationsPopup.setAdapter(downloadLocationAdapter);
        downloadLocationsPopup.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                String location = downloadLocationAdapter.getItem(position);
                binding.downloadLocationText.setText(location);
                downloadLocationsPopup.dismiss();
            }
        });

        downloadLocationsPopup.setAnchorView(binding.downloadLocationText);
        downloadLocationsPopup.show();
    }

    private boolean isDownloadLocationSuggestionsShown() {
        return downloadLocationsPopup != null && downloadLocationsPopup.isShowing();
    }

    private void hideDownloadLocationSuggestions() {
        if (isDownloadLocationSuggestionsShown()) {
            downloadLocationsPopup.dismiss();
        }
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean(KEY_LOADING_IN_PROGRESS, binding.getLoadingInProgress());
    }

    @Override
    public void onStart() {
        super.onStart();
        final AlertDialog dialog = (AlertDialog) getDialog();
        if (dialog != null) {
            Button addButton = dialog.getButton(Dialog.BUTTON_POSITIVE);
            addButton.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    if (freeSpace != null && freeSpace.getSizeInBytes() >= 0
                            || TransmissionRemote.getInstance().isFreeSpaceCheckDisabled()) {
                        notifyListener();
                        dialog.dismiss();
                    } else {
                        new AlertDialog.Builder(requireContext())
                                .setMessage(R.string.unknown_free_space_confirmation)
                                .setPositiveButton(R.string.add, new DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(DialogInterface thisDialog, int which) {
                                        notifyListener();
                                        dialog.dismiss();
                                    }
                                })
                                .setNegativeButton(android.R.string.cancel, null)
                                .show();
                    }
                }

                private void notifyListener() {
                    String downloadDir = binding.downloadLocationText.getText().toString();
                    Bundle args = requireArguments();
                    args.putBoolean(KEY_SELECT_FILES_AFTER_ADDING, binding.selectFilesAfterAddingCheckbox.isChecked());
                    if (remoteFileBytes != null) {
                        args.putInt(KEY_REQUEST_CODE, REQUEST_CODE_BY_LOCAL_FILE);
                        args.putByteArray(KEY_FILE_BYTES, remoteFileBytes);
                    }
                    listener.onDownloadLocationSelected(
                            args,
                            downloadDir,
                            binding.startWhenAddedCheckbox.isChecked());

                    Server activeServer = app.getActiveServer();
                    activeServer.addSavedDownloadLocations(downloadDir);
                }
            });
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (!binding.getLoadingInProgress()) {
            updateFreeSpaceInfo();
        }
    }

    @Override
    public void onDismiss(@NonNull DialogInterface dialog) {
        if (currentRequest != null) currentRequest.cancel();
        if (sessionGetRequest != null) sessionGetRequest.cancel();
        super.onDismiss(dialog);
    }

    @Override
    public void onAttach(@NonNull Context context) {
        super.onAttach(context);
        try {
            listener = (OnDownloadLocationSelectedListener) getActivity();
        } catch (ClassCastException e) {
            throw new ClassCastException("Activity must implement " + OnDownloadLocationSelectedListener.class.getSimpleName());
        }
    }

    private void updateFreeSpaceInfo() {
        if (currentRequest != null) currentRequest.cancel();
        if (getDialog() == null) return;
        freeSpace = null;

        binding.freeSpaceText.setVisibility(View.INVISIBLE);
        binding.freeSpaceProgressBar.setVisibility(View.VISIBLE);
        if (!TransmissionRemote.getInstance().isFreeSpaceCheckDisabled()) {
            ((AlertDialog) getDialog()).getButton(DialogInterface.BUTTON_POSITIVE).setEnabled(false);
        }

        final String path = binding.downloadLocationText.getText().toString();
        currentRequest = new FreeSpaceRequest(path);
        getTransportManager().doRequest(currentRequest,
            new RequestListener<FreeSpace>() {
                @Override
                public void onRequestFailure(SpiceException spiceException) {
                    Log.e(TAG, "Can't fetch free space for '" + path + "'. " + spiceException.getMessage());

                    AlertDialog dialog = (AlertDialog) getDialog();
                    if (dialog != null) {
                        binding.freeSpaceProgressBar.setVisibility(View.INVISIBLE);
                        binding.freeSpaceText.setVisibility(View.VISIBLE);
                        binding.freeSpaceText.setText(R.string.free_space_unknown);
                        dialog.getButton(DialogInterface.BUTTON_POSITIVE).setEnabled(true);
                    }
                    currentRequest = null;
                }

                @Override
                public void onRequestSuccess(FreeSpace freeSpace) {
                    DownloadLocationDialogFragment.this.freeSpace = freeSpace;
                    AlertDialog dialog = (AlertDialog) getDialog();
                    if (dialog != null) {
                        dialog.getButton(DialogInterface.BUTTON_POSITIVE).setEnabled(true);
                        if (freeSpace.getSizeInBytes() >= 0) {
                            binding.freeSpaceText.setText(getString(
                                    R.string.free_space, TextUtils.displayableSize(freeSpace.getSizeInBytes())));
                        } else {
                            String useDefaultText = getString(R.string.use_default_directory);
                            binding.freeSpaceText.setText(getString(R.string.no_directory) + ". " + useDefaultText);
                            clickify(binding.freeSpaceText, useDefaultText, new ClickSpan.OnClickListener() {
                                @Override
                                public void onClick() {
                                    TransmissionRemote app = (TransmissionRemote) requireActivity().getApplicationContext();
                                    binding.downloadLocationText.setText(Strings.nullToEmpty(app.defaultDownloadDir));
                                }
                            });
                        }
                        binding.freeSpaceProgressBar.setVisibility(View.INVISIBLE);
                        binding.freeSpaceText.setVisibility(View.VISIBLE);
                    }
                    currentRequest = null;
                }
            });
    }

    public interface OnDownloadLocationSelectedListener {
        void onDownloadLocationSelected(Bundle args, String downloadDir, boolean startWhenAdded);
        void onServerSelected(Server server);
    }

    private static void clickify(TextView view, String clickableText,
                                ClickSpan.OnClickListener listener) {

        CharSequence text = view.getText();
        String string = text.toString();
        ClickableSpan span = new ClickSpan(listener);

        int start = string.indexOf(clickableText);
        int end = start + clickableText.length();
        if (start == -1) return;

        if (text instanceof Spannable) {
            ((Spannable)text).setSpan(span, start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        } else {
            SpannableString s = SpannableString.valueOf(text);
            s.setSpan(span, start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            view.setText(s);
        }

        MovementMethod m = view.getMovementMethod();
        if (!(m instanceof LinkMovementMethod)) {
            view.setMovementMethod(LinkMovementMethod.getInstance());
        }
    }

    private TransportManager getTransportManager() {
        return ((BaseSpiceActivity) getActivity()).getTransportManager();
    }

    private static class ClickSpan extends ClickableSpan {

        private final OnClickListener mListener;

        ClickSpan(OnClickListener listener) {
            mListener = listener;
        }

        @Override
        public void onClick(@NonNull View widget) {
            if (mListener != null) mListener.onClick();
        }

        interface OnClickListener {
            void onClick();
        }
    }
}
