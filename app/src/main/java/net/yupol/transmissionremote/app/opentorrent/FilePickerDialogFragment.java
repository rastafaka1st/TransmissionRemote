package net.yupol.transmissionremote.app.opentorrent;

import android.app.Dialog;
import android.content.DialogInterface;
import android.os.Bundle;
import android.text.Editable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatDialogFragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import net.yupol.transmissionremote.app.R;
import net.yupol.transmissionremote.app.model.TorrentFile;
import net.yupol.transmissionremote.app.utils.SimpleTextWatcher;
import net.yupol.transmissionremote.app.utils.TextUtils;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import me.zhanghai.android.fastscroll.FastScrollerBuilder;

/**
 * Full size dialog with a searchable list of files, where the user marks files to download.
 */
public abstract class FilePickerDialogFragment extends AppCompatDialogFragment {

    private static final String KEY_WANTED = "key_wanted";

    private List<TorrentFile> files;
    private boolean[] wanted;
    /** Indices of files matching the search, in the order they are displayed */
    private final List<Integer> displayed = new ArrayList<>();

    private View loadingLayout;
    private View filesLayout;
    private EditText searchEdit;
    private TextView statusText;
    private Button okButton;
    private FilesAdapter adapter;

    /** @param unwanted indices of files that must not be downloaded */
    protected abstract void onFilesConfirmed(@NonNull int[] unwanted);

    protected void onPickerCancelled() {}

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) wanted = savedInstanceState.getBooleanArray(KEY_WANTED);
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        Dialog dialog = super.onCreateDialog(savedInstanceState);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setCanceledOnTouchOutside(false);
        return dialog;
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.select_files_dialog, container, false);
        loadingLayout = view.findViewById(R.id.loading_layout);
        filesLayout = view.findViewById(R.id.files_layout);
        searchEdit = view.findViewById(R.id.search_edit);
        statusText = view.findViewById(R.id.status_text);
        okButton = view.findViewById(R.id.ok_button);

        adapter = new FilesAdapter();
        RecyclerView recyclerView = view.findViewById(R.id.recycler_view);
        recyclerView.setLayoutManager(new LinearLayoutManager(requireContext()));
        recyclerView.setItemAnimator(null);
        recyclerView.setAdapter(adapter);
        new FastScrollerBuilder(recyclerView).useMd2Style().build();

        searchEdit.addTextChangedListener(new SimpleTextWatcher() {
            @Override
            public void afterTextChanged(Editable s) {
                updateDisplayedFiles();
            }
        });
        view.findViewById(R.id.select_all_button).setOnClickListener(v -> markDisplayed(true));
        view.findViewById(R.id.select_none_button).setOnClickListener(v -> markDisplayed(false));
        view.findViewById(R.id.cancel_button).setOnClickListener(v -> {
            onPickerCancelled();
            dismiss();
        });
        okButton.setOnClickListener(v -> {
            onFilesConfirmed(getUnwantedFiles());
            dismiss();
        });

        showFiles();
        return view;
    }

    @Override
    public void onStart() {
        super.onStart();
        Dialog dialog = getDialog();
        Window window = dialog != null ? dialog.getWindow() : null;
        if (window != null) {
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                    | WindowManager.LayoutParams.SOFT_INPUT_STATE_UNCHANGED);
        }
    }

    @Override
    public void onCancel(@NonNull DialogInterface dialog) {
        super.onCancel(dialog);
        onPickerCancelled();
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBooleanArray(KEY_WANTED, wanted);
    }

    protected boolean hasFiles() {
        return files != null;
    }

    protected void setFiles(@NonNull List<TorrentFile> files, @Nullable int[] unwanted) {
        this.files = files;
        // Keep the selection restored after screen rotation
        if (wanted == null || wanted.length != files.size()) {
            wanted = new boolean[files.size()];
            Arrays.fill(wanted, true);
            if (unwanted != null) {
                for (int index : unwanted) {
                    if (index < wanted.length) wanted[index] = false;
                }
            }
        }
        if (filesLayout != null) showFiles();
    }

    private void showFiles() {
        loadingLayout.setVisibility(hasFiles() ? View.GONE : View.VISIBLE);
        filesLayout.setVisibility(hasFiles() ? View.VISIBLE : View.GONE);
        updateDisplayedFiles();
    }

    private void updateDisplayedFiles() {
        displayed.clear();
        if (hasFiles()) {
            String[] words = searchEdit.getText().toString().trim().toLowerCase(Locale.getDefault()).split("\\s+");
            for (int i = 0; i < files.size(); i++) {
                if (!files.get(i).isPadding && matches(files.get(i), words)) displayed.add(i);
            }
            displayed.sort((a, b) -> files.get(a).path.compareToIgnoreCase(files.get(b).path));
        }
        adapter.notifyDataSetChanged();
        updateStatus();
    }

    private static boolean matches(TorrentFile file, String[] words) {
        String path = file.path.toLowerCase(Locale.getDefault());
        for (String word : words) {
            if (!path.contains(word)) return false;
        }
        return true;
    }

    private void markDisplayed(boolean isWanted) {
        for (int index : displayed) wanted[index] = isWanted;
        adapter.notifyDataSetChanged();
        updateStatus();
    }

    private void updateStatus() {
        if (!hasFiles()) {
            okButton.setEnabled(false);
            return;
        }
        Selection selection = Selection.of(files, getUnwantedFiles());
        statusText.setText(getString(R.string.select_files_status,
                selection.selectedCount, selection.totalCount, TextUtils.displayableSize(selection.selectedSize)));
        okButton.setEnabled(selection.selectedCount > 0);
    }

    private int[] getUnwantedFiles() {
        int[] unwanted = new int[wanted.length];
        int count = 0;
        for (int i = 0; i < wanted.length; i++) {
            if (!wanted[i]) unwanted[count++] = i;
        }
        return Arrays.copyOf(unwanted, count);
    }

    /** Summary of the selected files, not counting padding files. */
    static final class Selection {
        int selectedCount;
        int totalCount;
        long selectedSize;

        static Selection of(@NonNull List<TorrentFile> files, @Nullable int[] unwanted) {
            Selection result = new Selection();
            boolean[] skipped = new boolean[files.size()];
            if (unwanted != null) {
                for (int index : unwanted) {
                    if (index < skipped.length) skipped[index] = true;
                }
            }
            for (int i = 0; i < files.size(); i++) {
                TorrentFile file = files.get(i);
                if (file.isPadding) continue;
                result.totalCount++;
                if (skipped[i]) continue;
                result.selectedCount++;
                result.selectedSize += file.length;
            }
            return result;
        }
    }

    private class FilesAdapter extends RecyclerView.Adapter<FileViewHolder> {

        @NonNull
        @Override
        public FileViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            FileViewHolder holder = new FileViewHolder(LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.select_files_item, parent, false));
            holder.itemView.setOnClickListener(v -> {
                int position = holder.getAdapterPosition();
                if (position == RecyclerView.NO_POSITION) return;
                int index = displayed.get(position);
                wanted[index] = !wanted[index];
                holder.checkBox.setChecked(wanted[index]);
                updateStatus();
            });
            return holder;
        }

        @Override
        public void onBindViewHolder(@NonNull FileViewHolder holder, int position) {
            int index = displayed.get(position);
            TorrentFile file = files.get(index);
            int nameStart = file.path.lastIndexOf('/') + 1;
            holder.checkBox.setChecked(wanted[index]);
            holder.nameText.setText(file.path.substring(nameStart));
            holder.pathText.setText(nameStart > 0 ? file.path.substring(0, nameStart - 1) : "");
            holder.pathText.setVisibility(nameStart > 0 ? View.VISIBLE : View.GONE);
            holder.sizeText.setText(TextUtils.displayableSize(file.length));
        }

        @Override
        public int getItemCount() {
            return displayed.size();
        }
    }

    private static class FileViewHolder extends RecyclerView.ViewHolder {
        final CheckBox checkBox;
        final TextView nameText;
        final TextView pathText;
        final TextView sizeText;

        FileViewHolder(View itemView) {
            super(itemView);
            checkBox = itemView.findViewById(R.id.checkbox);
            nameText = itemView.findViewById(R.id.name_text);
            pathText = itemView.findViewById(R.id.path_text);
            sizeText = itemView.findViewById(R.id.size_text);
        }
    }
}
