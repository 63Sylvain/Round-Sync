package ca.pkay.rcloneexplorer.Activities;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.AsyncTask;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.IOException;

import ca.pkay.rcloneexplorer.R;
import ca.pkay.rcloneexplorer.Rclone;
import ca.pkay.rcloneexplorer.RuntimeConfiguration;
import ca.pkay.rcloneexplorer.util.ActivityHelper;
import ca.pkay.rcloneexplorer.util.FLog;
import es.dmoral.toasty.Toasty;

public class ConfigEditorActivity extends AppCompatActivity {

    private static final String TAG = "ConfigEditorActivity";

    private EditText editConfigContent;
    private TextView textConfigPath;
    private TextView textConfigStats;
    private ProgressBar loadingBar;
    private Rclone rclone;
    private String originalContent = "";
    private boolean isSaving = false;

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(RuntimeConfiguration.attach(this, newBase));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ActivityHelper.applyTheme(this);
        setContentView(R.layout.activity_config_editor);

        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        ActionBar actionBar = getSupportActionBar();
        if (actionBar != null) {
            actionBar.setDisplayHomeAsUpEnabled(true);
            actionBar.setDisplayShowHomeEnabled(true);
            actionBar.setTitle(R.string.title_activity_config_editor);
        }

        editConfigContent = findViewById(R.id.edit_config_content);
        textConfigPath = findViewById(R.id.text_config_path);
        textConfigStats = findViewById(R.id.text_config_stats);
        loadingBar = findViewById(R.id.loading_bar);

        rclone = new Rclone(this);
        textConfigPath.setText(rclone.getRcloneConfPath());

        editConfigContent.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                updateStats(s != null ? s.toString() : "");
            }
        });

        loadConfig();
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.config_editor_menu, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        int id = item.getItemId();
        if (id == android.R.id.home) {
            onBackPressed();
            return true;
        } else if (id == R.id.action_save) {
            saveConfig(false);
            return true;
        } else if (id == R.id.action_copy) {
            copyConfigToClipboard();
            return true;
        } else if (id == R.id.action_share) {
            shareConfig();
            return true;
        } else if (id == R.id.action_restore_backup) {
            confirmRestoreBackup();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    @Override
    public boolean onSupportNavigateUp() {
        onBackPressed();
        return true;
    }

    @Override
    public void onBackPressed() {
        if (isModified()) {
            new MaterialAlertDialogBuilder(this, R.style.RoundedCornersDialog)
                    .setTitle(R.string.config_editor_unsaved_dialog_title)
                    .setMessage(R.string.config_editor_unsaved_dialog_message)
                    .setPositiveButton(R.string.config_editor_save_and_exit, (dialog, which) -> saveConfig(true))
                    .setNegativeButton(R.string.config_editor_discard, (dialog, which) -> super.onBackPressed())
                    .setNeutralButton(android.R.string.cancel, null)
                    .show();
        } else {
            super.onBackPressed();
        }
    }

    private boolean isModified() {
        String current = editConfigContent.getText() != null ? editConfigContent.getText().toString() : "";
        return !current.equals(originalContent);
    }

    private void updateStats(String text) {
        int lines = text.isEmpty() ? 0 : text.split("\r\n|\r|\n", -1).length;
        int chars = text.length();
        textConfigStats.setText(getString(R.string.config_editor_stats, lines, chars));
    }

    private void loadConfig() {
        new AsyncTask<Void, Void, String>() {
            @Override
            protected void onPreExecute() {
                loadingBar.setVisibility(View.VISIBLE);
            }

            @Override
            protected String doInBackground(Void... voids) {
                try {
                    return rclone.getRcloneConfContent();
                } catch (IOException e) {
                    FLog.e(TAG, "Error reading rclone.conf", e);
                    return "";
                }
            }

            @Override
            protected void onPostExecute(String content) {
                loadingBar.setVisibility(View.GONE);
                originalContent = content != null ? content : "";
                editConfigContent.setText(originalContent);
                updateStats(originalContent);
            }
        }.executeOnExecutor(AsyncTask.THREAD_POOL_EXECUTOR);
    }

    private void saveConfig(final boolean exitOnSuccess) {
        if (isSaving) {
            return;
        }

        final String contentToSave = editConfigContent.getText() != null ? editConfigContent.getText().toString() : "";
        if (!isModified()) {
            Toasty.success(this, getString(R.string.config_saved_success), Toast.LENGTH_SHORT, true).show();
            if (exitOnSuccess) {
                finish();
            }
            return;
        }

        isSaving = true;
        loadingBar.setVisibility(View.VISIBLE);

        new AsyncTask<Void, Void, Boolean>() {
            @Override
            protected Boolean doInBackground(Void... voids) {
                try {
                    return rclone.saveRcloneConfContent(contentToSave);
                } catch (IOException e) {
                    FLog.e(TAG, "Error saving rclone.conf", e);
                    return false;
                }
            }

            @Override
            protected void onPostExecute(Boolean isValid) {
                isSaving = false;
                loadingBar.setVisibility(View.GONE);

                if (Boolean.TRUE.equals(isValid)) {
                    originalContent = contentToSave;
                    setResult(RESULT_OK);
                    Toasty.success(ConfigEditorActivity.this, getString(R.string.config_saved_success), Toast.LENGTH_SHORT, true).show();
                    if (exitOnSuccess) {
                        finish();
                    }
                } else {
                    showInvalidSyntaxDialog(contentToSave, exitOnSuccess);
                }
            }
        }.executeOnExecutor(AsyncTask.THREAD_POOL_EXECUTOR);
    }

    private void showInvalidSyntaxDialog(final String contentToSave, final boolean exitOnSuccess) {
        new MaterialAlertDialogBuilder(this, R.style.RoundedCornersDialog)
                .setTitle(R.string.config_editor_invalid_syntax_title)
                .setMessage(R.string.config_editor_invalid_syntax_message)
                .setPositiveButton(R.string.config_editor_save_anyway, (dialog, which) -> forceSave(contentToSave, exitOnSuccess))
                .setNegativeButton(R.string.config_editor_keep_editing, null)
                .show();
    }

    private void forceSave(final String contentToSave, final boolean exitOnSuccess) {
        loadingBar.setVisibility(View.VISIBLE);
        new AsyncTask<Void, Void, Boolean>() {
            @Override
            protected Boolean doInBackground(Void... voids) {
                try {
                    rclone.forceSaveRcloneConfContent(contentToSave);
                    return true;
                } catch (IOException e) {
                    FLog.e(TAG, "Error force saving rclone.conf", e);
                    return false;
                }
            }

            @Override
            protected void onPostExecute(Boolean success) {
                loadingBar.setVisibility(View.GONE);
                if (Boolean.TRUE.equals(success)) {
                    originalContent = contentToSave;
                    setResult(RESULT_OK);
                    Toasty.success(ConfigEditorActivity.this, getString(R.string.config_saved_success), Toast.LENGTH_SHORT, true).show();
                    if (exitOnSuccess) {
                        finish();
                    }
                } else {
                    Toasty.error(ConfigEditorActivity.this, getString(R.string.config_save_error), Toast.LENGTH_SHORT, true).show();
                }
            }
        }.executeOnExecutor(AsyncTask.THREAD_POOL_EXECUTOR);
    }

    private void copyConfigToClipboard() {
        String content = editConfigContent.getText() != null ? editConfigContent.getText().toString() : "";
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) {
            ClipData clip = ClipData.newPlainText("rclone.conf", content);
            clipboard.setPrimaryClip(clip);
            Toasty.info(this, getString(R.string.config_copied_to_clipboard), Toast.LENGTH_SHORT, true).show();
        }
    }

    private void shareConfig() {
        String content = editConfigContent.getText() != null ? editConfigContent.getText().toString() : "";
        Intent shareIntent = new Intent(Intent.ACTION_SEND);
        shareIntent.setType("text/plain");
        shareIntent.putExtra(Intent.EXTRA_SUBJECT, "rclone.conf");
        shareIntent.putExtra(Intent.EXTRA_TEXT, content);
        startActivity(Intent.createChooser(shareIntent, getString(R.string.config_editor_share)));
    }

    private void confirmRestoreBackup() {
        if (!rclone.hasConfigBackup()) {
            Toasty.info(this, getString(R.string.config_backup_not_found), Toast.LENGTH_SHORT, true).show();
            return;
        }

        new MaterialAlertDialogBuilder(this, R.style.RoundedCornersDialog)
                .setTitle(R.string.config_editor_restore_backup)
                .setMessage(R.string.config_editor_restore_backup)
                .setPositiveButton(R.string.ok, (dialog, which) -> restoreBackup())
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void restoreBackup() {
        loadingBar.setVisibility(View.VISIBLE);
        new AsyncTask<Void, Void, Boolean>() {
            @Override
            protected Boolean doInBackground(Void... voids) {
                try {
                    return rclone.restoreConfigBackup();
                } catch (IOException e) {
                    FLog.e(TAG, "Error restoring rclone.conf backup", e);
                    return false;
                }
            }

            @Override
            protected void onPostExecute(Boolean success) {
                loadingBar.setVisibility(View.GONE);
                if (Boolean.TRUE.equals(success)) {
                    setResult(RESULT_OK);
                    Toasty.success(ConfigEditorActivity.this, getString(R.string.config_backup_restored_success), Toast.LENGTH_SHORT, true).show();
                    loadConfig();
                } else {
                    Toasty.error(ConfigEditorActivity.this, getString(R.string.config_save_error), Toast.LENGTH_SHORT, true).show();
                }
            }
        }.executeOnExecutor(AsyncTask.THREAD_POOL_EXECUTOR);
    }
}
