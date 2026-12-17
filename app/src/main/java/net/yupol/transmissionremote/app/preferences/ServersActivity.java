package net.yupol.transmissionremote.app.preferences;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;
import androidx.appcompat.app.ActionBar;
import android.util.Log;
import android.view.MenuItem;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import net.yupol.transmissionremote.app.BaseActivity;
import net.yupol.transmissionremote.app.R;
import net.yupol.transmissionremote.app.TransmissionRemote;
import net.yupol.transmissionremote.app.server.AddServerActivity;
import net.yupol.transmissionremote.app.server.Server;
import net.yupol.transmissionremote.app.server.ServerDetailsFragment;

public class ServersActivity extends BaseActivity {

    private static final String TAG = ServersActivity.class.getSimpleName();

    private static final String TAG_SERVERS = "tag_servers";
    private static final String TAG_SERVER_DETAILS = "tag_server_details";

    private static final int REQUEST_CODE_NEW_SERVER = 1;

    public static final String KEY_SERVER_UUID = "key_server_uuid";
    public static final String EXTRA_START_RESTORE = "extra_start_restore";

    private TransmissionRemote app;

    private final ActivityResultLauncher<String> exportLauncher = registerForActivityResult(
            new ActivityResultContracts.CreateDocument("application/json"),
            uri -> { if (uri != null) exportServers(uri); });

    private final ActivityResultLauncher<String[]> restoreLauncher = registerForActivityResult(
            new ActivityResultContracts.OpenDocument(),
            uri -> { if (uri != null) restoreServers(uri); });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.servers_activity_layout);

        app = TransmissionRemote.getApplication(this);

        ActionBar actionBar = getSupportActionBar();
        if (actionBar != null) {
            actionBar.setDisplayHomeAsUpEnabled(true);
            actionBar.setElevation(0);
        }

        FragmentManager fm = getSupportFragmentManager();
        if (savedInstanceState == null) {
            if (getIntent().hasExtra(KEY_SERVER_UUID)) {
                String id = getIntent().getStringExtra(KEY_SERVER_UUID);
                showServerDetails(app.getServerById(id), false);
            } else {
                ServersFragment serversFragment = (ServersFragment) fm.findFragmentByTag(TAG_SERVERS);
                if (serversFragment == null) {
                    serversFragment = new ServersFragment();
                }
                FragmentTransaction ft = fm.beginTransaction();
                ft.replace(R.id.fragment_container, serversFragment, TAG_SERVERS);
                ft.commit();

                serversFragment.setOnServerSelectedListener(new ServersFragment.OnServerSelectedListener() {
                    @Override
                    public void onServerSelected(Server server) {
                        showServerDetails(server);
                    }
                });
            }
        }

        invalidateOptionsMenu();

        if (savedInstanceState == null && getIntent().getBooleanExtra(EXTRA_START_RESTORE, false)) {
            startRestore();
        }

        fm.addOnBackStackChangedListener(new FragmentManager.OnBackStackChangedListener() {
            @Override
            public void onBackStackChanged() {
                invalidateOptionsMenu();
            }
        });
    }

    private void showServerDetails(Server server) {
        showServerDetails(server, true);
    }

    private void showServerDetails(Server server, boolean saveBackStack) {
        FragmentManager fm = getSupportFragmentManager();
        ServerDetailsFragment serverDetailsFragment = (ServerDetailsFragment) fm.findFragmentByTag(TAG_SERVER_DETAILS);
        if (serverDetailsFragment == null) {
            serverDetailsFragment = new ServerDetailsFragment();
            Bundle arguments = new Bundle();
            arguments.putParcelable(ServerDetailsFragment.ARGUMENT_SERVER, server);
            serverDetailsFragment.setArguments(arguments);
        }

        FragmentTransaction ft = fm.beginTransaction();
        ft.replace(R.id.fragment_container, serverDetailsFragment, TAG_SERVER_DETAILS);
        if (saveBackStack) ft.addToBackStack(null);
        ft.commit();
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        switch (item.getItemId()) {
            case R.id.action_add:
                startActivityForResult(new Intent(this, AddServerActivity.class), REQUEST_CODE_NEW_SERVER);
                return true;
            case R.id.action_backup_servers:
                if (app.getServers().isEmpty()) {
                    Toast.makeText(this, R.string.servers_backup_nothing_to_save, Toast.LENGTH_SHORT).show();
                } else {
                    String date = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
                    exportLauncher.launch("transmission-remote-servers-" + date + ".json");
                }
                return true;
            case R.id.action_restore_servers:
                startRestore();
                return true;
            case R.id.action_remove:
                new AlertDialog.Builder(this)
                    .setMessage(R.string.remove_server_confirmation)
                    .setPositiveButton(R.string.remove, new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            ServerDetailsFragment detailsFragment = (ServerDetailsFragment) getSupportFragmentManager().findFragmentByTag(TAG_SERVER_DETAILS);
                            if (detailsFragment != null) {
                                Server server = detailsFragment.getServerArgument();
                                if (server != null) {
                                    app.removeServer(server);
                                    onBackPressed();
                                }
                            }
                        }
                    })
                    .setNegativeButton(android.R.string.no, null)
                    .create().show();
                return true;
            case R.id.action_save:
                ServerDetailsFragment detailsFragment = (ServerDetailsFragment) getSupportFragmentManager().findFragmentByTag(TAG_SERVER_DETAILS);
                if (detailsFragment != null) {
                    detailsFragment.saveServer();
                    app.updateServer(detailsFragment.getServerArgument());
                    onBackPressed();
                    Toast.makeText(this, R.string.saved, Toast.LENGTH_SHORT).show();
                } else {
                    Log.e(TAG, "ServerDetailsFragment is not active while save server action performed");
                }
                return true;
            default:
                return super.onOptionsItemSelected(item);
        }
    }

    @Override
    public boolean onSupportNavigateUp() {
        boolean handled = handleBackPressByFragments();
        if (handled) {
            return false;
        } else {
            FragmentManager fm = getSupportFragmentManager();
            if (fm.getBackStackEntryCount() > 0) {
                fm.popBackStack();
                return false;
            } else {
                finish();
                return true;
            }
        }
    }

    private void startRestore() {
        restoreLauncher.launch(new String[] {"application/json", "text/plain", "application/octet-stream", "*/*"});
    }

    private void exportServers(android.net.Uri uri) {
        byte[] data;
        try {
            data = ServerBackup.export(new java.util.ArrayList<>(app.getServers()), app.getActiveServer())
                    .getBytes(StandardCharsets.UTF_8);
        } catch (Exception e) {
            Log.e(TAG, "Failed to serialize servers", e);
            showBackupError(e);
            deleteDocumentQuietly(uri);
            return;
        }

        // Not every storage provider supports the "wt" (write + truncate) mode,
        // so fall back to plain "w" and then to a raw file descriptor.
        Exception lastError = null;
        for (String mode : new String[] {"wt", "w"}) {
            try (OutputStream out = getContentResolver().openOutputStream(uri, mode)) {
                if (out == null) throw new IllegalStateException("Can't open " + uri);
                out.write(data);
                out.flush();
                lastError = null;
                break;
            } catch (Exception e) {
                Log.w(TAG, "Failed to write backup with mode " + mode, e);
                lastError = e;
            }
        }
        if (lastError != null) {
            try (android.os.ParcelFileDescriptor pfd = getContentResolver().openFileDescriptor(uri, "w");
                 java.io.FileOutputStream out = new java.io.FileOutputStream(pfd.getFileDescriptor())) {
                out.write(data);
                out.getFD().sync();
                lastError = null;
            } catch (Exception e) {
                Log.e(TAG, "Failed to write backup through file descriptor", e);
                lastError = e;
            }
        }

        if (lastError != null) {
            showBackupError(lastError);
            deleteDocumentQuietly(uri);
            return;
        }

        new AlertDialog.Builder(this)
                .setMessage(getString(R.string.servers_backup_saved_count, app.getServers().size(), data.length)
                        + "\n\n" + getString(R.string.servers_backup_saved))
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }

    private void showBackupError(Exception e) {
        new AlertDialog.Builder(this)
                .setTitle(R.string.servers_backup_save_failed)
                .setMessage(e.getClass().getSimpleName() + ": " + e.getMessage())
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }

    private void deleteDocumentQuietly(android.net.Uri uri) {
        try {
            android.provider.DocumentsContract.deleteDocument(getContentResolver(), uri);
        } catch (Exception ignored) {
        }
    }

    private void restoreServers(android.net.Uri uri) {
        StringBuilder content = new StringBuilder();
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            if (in == null) throw new IllegalStateException("Can't open " + uri);
            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            char[] buffer = new char[8192];
            int read;
            while ((read = reader.read(buffer)) != -1) {
                content.append(buffer, 0, read);
                if (content.length() > 5_000_000) throw new IllegalArgumentException("File is too big");
            }
            int count = ServerBackup.restore(app, content.toString());
            Toast.makeText(this, getString(R.string.servers_backup_restored, count), Toast.LENGTH_LONG).show();
            FragmentManager fm = getSupportFragmentManager();
            ServersFragment serversFragment = (ServersFragment) fm.findFragmentByTag(TAG_SERVERS);
            if (serversFragment != null && serversFragment.getListAdapter() != null) {
                ((android.widget.BaseAdapter) serversFragment.getListAdapter()).notifyDataSetChanged();
            }
            if (getIntent().getBooleanExtra(EXTRA_START_RESTORE, false)) {
                finish();
            }
        } catch (Exception e) {
            Log.e(TAG, "Failed to restore servers backup", e);
            Toast.makeText(this, R.string.servers_backup_restore_failed, Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        // Must call super: it delivers results to registerForActivityResult launchers
        // (backup file pickers).
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_CODE_NEW_SERVER) {
            if (resultCode == RESULT_OK) {
                Server server = data.getParcelableExtra(AddServerActivity.EXTRA_SEVER);
                app.addServer(server);
                app.setActiveServer(server);
            }
        }
    }
}
