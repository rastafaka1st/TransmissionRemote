package net.yupol.transmissionremote.app.torrentdetails;

import static com.google.common.base.Strings.nullToEmpty;
import static org.apache.commons.lang3.ArrayUtils.isNotEmpty;

import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.annotation.AnimRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;

import net.yupol.transmissionremote.app.ProgressbarFragment;
import net.yupol.transmissionremote.app.R;
import net.yupol.transmissionremote.app.TransmissionRemote;
import net.yupol.transmissionremote.app.model.Dir;
import net.yupol.transmissionremote.app.model.json.File;
import net.yupol.transmissionremote.app.model.json.TorrentInfo;
import net.yupol.transmissionremote.app.transport.BaseSpiceActivity;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Stack;

public class FilesPageFragment extends BasePageFragment implements DirectoryFragment.OnDirectorySelectedListener {

    private static final String TAG = FilesPageFragment.class.getSimpleName();
    private static final String TAG_PROGRESSBAR_FRAGMENT = "tag_progressbar_fragment";
    private static final String TAG_DIRECTORY_FRAGMENT = "tag_directory_fragment";
    private static final String KEY_PATH = "key_path";

    private boolean viewCreated;
    private final Stack<Dir> path = new Stack<>();
    private BreadcrumbView breadcrumbView;
    @Nullable private String[] savedPath;
    private Dir currentDir;

    private static final long SEARCH_DEBOUNCE_MS = 250;
    private EditText searchEdit;
    private ImageButton searchClearButton;
    private TextView searchStatusText;
    private boolean searchMode;
    private final Handler searchHandler = new Handler(Looper.getMainLooper());
    private final Runnable searchRunnable = this::applySearch;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        super.onCreateView(inflater, container, savedInstanceState);

        View view = inflater.inflate(R.layout.torrent_details_file_page_fragment, container, false);
        breadcrumbView = view.findViewById(R.id.breadcrumb_view);
        breadcrumbView.setOnNodeSelectedListener(position -> {
            if (position >= path.size() - 1) return;
            for (int i=path.size()-1; i>position; i--) {
                path.remove(i);
            }
            breadcrumbView.setPath(path);
            showDirectory(path.peek(), AnimationDirection.LEFT_TO_RIGHT);
        });

        searchMode = false;
        searchEdit = view.findViewById(R.id.search_edit);
        searchClearButton = view.findViewById(R.id.search_clear);
        searchStatusText = view.findViewById(R.id.search_status);
        searchEdit.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                searchClearButton.setVisibility(s.length() > 0 ? View.VISIBLE : View.GONE);
                searchHandler.removeCallbacks(searchRunnable);
                searchHandler.postDelayed(searchRunnable, SEARCH_DEBOUNCE_MS);
            }
        });
        searchEdit.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                searchHandler.removeCallbacks(searchRunnable);
                applySearch();
                hideKeyboard();
                return true;
            }
            return false;
        });
        searchClearButton.setOnClickListener(v -> searchEdit.setText(""));

        if (savedInstanceState != null) {
            savedPath = savedInstanceState.getStringArray(KEY_PATH);
        }

        if (getTorrentInfo() != null) {
            if (path.isEmpty()) {
                showRootDir();
            } else {
                showDirectory(path.peek(), null);
            }
        } else {
            showProgressbarFragment();
        }

        viewCreated = true;

        return view;
    }

    @Override
    public void onResume() {
        super.onResume();
        TransmissionRemote.getInstance().getAnalytics().logScreenView(
                "Files page",
                FilesPageFragment.class
        );
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        searchHandler.removeCallbacks(searchRunnable);
        viewCreated = false;
    }

    @Override
    public void onAttach(@NonNull Context context) {
        super.onAttach(context);
        if (!(getActivity() instanceof BaseSpiceActivity)) {
            Log.e(TAG, "Fragment should be used with BaseSpiceActivity");
        }
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        String[] pathNames = path.stream().map(Dir::getName).toArray(String[]::new);
        outState.putStringArray(KEY_PATH, pathNames);
    }


    @Override
    public void setTorrentInfo(TorrentInfo torrentInfo) {
        boolean isUpdate = getTorrentInfo() != null;
        super.setTorrentInfo(torrentInfo);
        if (viewCreated) {
            if (!isUpdate) {
                if (isNotEmpty(savedPath)) {
                    restoreSavedPath();
                } else {
                    showRootDir();
                }
                applySearch();
            } else {
                updateFileStats();
            }
        }
    }

    public Dir getCurrentDir() {
        return currentDir;
    }

    public boolean isSearchMode() {
        return searchMode;
    }

    private void applySearch() {
        if (!viewCreated || searchEdit == null || getTorrentInfo() == null) return;
        String query = searchEdit.getText().toString().trim();

        if (query.isEmpty()) {
            searchStatusText.setVisibility(View.GONE);
            breadcrumbView.setVisibility(View.VISIBLE);
            if (searchMode) {
                searchMode = false;
                if (!path.isEmpty()) showDirectory(path.peek(), null);
            }
            return;
        }

        Dir results = searchFiles(getTorrentInfo().getFiles(), query);
        int count = results.getFileIndices().size();
        searchStatusText.setText(count > 0
                ? getString(R.string.files_search_found, count)
                : getString(R.string.files_search_nothing_found));
        searchStatusText.setVisibility(View.VISIBLE);
        breadcrumbView.setVisibility(View.GONE);
        searchMode = true;
        showDirectory(results, null);
    }

    /**
     * Finds files whose path contains every word of the query (case-insensitive).
     * Results are sorted by path so files from the same folder stay together.
     */
    private static Dir searchFiles(@Nullable File[] files, String query) {
        Dir results = new Dir("");
        if (files == null) return results;

        String[] words = query.toLowerCase(Locale.getDefault()).split("\\s+");
        List<Integer> matches = new ArrayList<>();
        for (int i = 0; i < files.length; i++) {
            String filePath = nullToEmpty(files[i].getPath()).toLowerCase(Locale.getDefault());
            boolean matchesAll = true;
            for (String word : words) {
                if (!filePath.contains(word)) {
                    matchesAll = false;
                    break;
                }
            }
            if (matchesAll) matches.add(i);
        }
        matches.sort((a, b) -> nullToEmpty(files[a].getPath()).compareToIgnoreCase(nullToEmpty(files[b].getPath())));
        results.getFileIndices().addAll(matches);
        return results;
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) requireContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(searchEdit.getWindowToken(), 0);
    }

    private void restoreSavedPath() {
        path.clear();

        if (isNotEmpty(savedPath)) {

            final Dir root = Dir.createFileTree(getTorrentInfo().getFiles());

            Dir dir = null;
            for (String dirName : savedPath) {
                Dir subDir;
                if (dir == null) {
                    subDir = root;
                } else {
                    subDir = dir.findDir(nullToEmpty(dirName));
                }
                if (subDir != null) {
                    path.push(subDir);
                    dir = subDir;
                } else {
                    path.clear();
                    break;
                }
            }

            breadcrumbView.setPath(path);

            if (path.isEmpty()) {
                showRootDir();
            } else {
                showDirectory(path.peek(), null);
            }
        }

        savedPath = null;
    }

    public void updateFileStats() {
        DirectoryFragment directoryFragment = (DirectoryFragment)
                getChildFragmentManager().findFragmentByTag(TAG_DIRECTORY_FRAGMENT);
        directoryFragment.setFiles(getTorrentInfo().getFiles());
        directoryFragment.setFileStats(getTorrentInfo().getFileStats());
    }

    @Override
    public void onDirectorySelected(Dir dir) {
        path.push(dir);
        breadcrumbView.setPath(path);
        showDirectory(dir, AnimationDirection.RIGHT_TO_LEFT);
    }

    @Override
    public boolean onBackPressed() {
        if (getUserVisibleHint() && searchMode && searchEdit != null) {
            searchEdit.setText("");
            searchHandler.removeCallbacks(searchRunnable);
            applySearch();
            return true;
        }
        if (getUserVisibleHint() && path.size() > 1) {
            path.pop();
            breadcrumbView.setPath(path);
            showDirectory(path.peek(), AnimationDirection.LEFT_TO_RIGHT);
            return true;
        }
        return super.onBackPressed();
    }

    private void showRootDir() {
        Dir rootDir = Dir.createFileTree(getTorrentInfo().getFiles());
        showDirectory(rootDir, null);
        path.clear();
        path.push(rootDir);
        breadcrumbView.setPath(path);
    }

    private void showProgressbarFragment() {
        FragmentManager fm = getChildFragmentManager();
        ProgressbarFragment progressbarFragment = (ProgressbarFragment) fm.findFragmentByTag(TAG_PROGRESSBAR_FRAGMENT);
        if (progressbarFragment == null) {
            progressbarFragment = new ProgressbarFragment();
            FragmentTransaction ft = fm.beginTransaction();
            ft.replace(R.id.content, progressbarFragment, TAG_PROGRESSBAR_FRAGMENT);
            ft.commitAllowingStateLoss();
        }
    }

    private void showDirectory(Dir dir, @Nullable AnimationDirection animation) {
        currentDir = dir;
        DirectoryFragment fragment = DirectoryFragment.newInstance(getTorrent().getId());
        FragmentTransaction ft = getChildFragmentManager().beginTransaction();
        if (animation != null) {
            ft.setCustomAnimations(animation.enter, animation.exit);
        }
        ft.replace(R.id.content, fragment, TAG_DIRECTORY_FRAGMENT);
        ft.commitAllowingStateLoss();
    }

    private enum AnimationDirection {
        RIGHT_TO_LEFT(R.anim.enter_from_right, R.anim.exit_to_left),
        LEFT_TO_RIGHT(R.anim.enter_from_left, R.anim.exit_to_right);

        @AnimRes public final int enter;
        @AnimRes public final int exit;

        AnimationDirection(@AnimRes int enter, @AnimRes int exit) {
            this.enter = enter;
            this.exit = exit;
        }
    }
}
