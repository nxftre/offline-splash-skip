package com.offlineadskip.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.text.method.ScrollingMovementMethod;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import com.offlineadskip.app.core.AppPreferences;
import com.offlineadskip.app.core.EngineOptions;
import com.offlineadskip.app.core.LocalLogger;
import com.offlineadskip.app.core.RuleParser;
import com.offlineadskip.app.core.RuleRepository;
import com.offlineadskip.app.core.RuleSet;
import com.offlineadskip.app.core.SkipRule;
import com.offlineadskip.app.core.Selector;
import com.offlineadskip.app.service.AdSkipAccessibilityService;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** 本地控制台：状态、设置、规则维护、日志与自检入口。 */
public class MainActivity extends Activity {

    private static final int REQUEST_IMPORT = 1001;
    private static final int REQUEST_EXPORT = 1002;
    private static final Charset UTF8 = Charset.forName("UTF-8");

    private AppPreferences preferences;
    private RuleRepository repository;
    private LocalLogger logger;
    private EngineOptions options;
    private List<SkipRule> userRules = new ArrayList<SkipRule>();
    private boolean uiLoading = true;

    private TextView stateView;
    private TextView ruleCountView;
    private TextView logView;
    private LinearLayout rulesContainer;
    private Switch masterSwitch;
    private CheckBox instantBox;
    private CheckBox genericBox;
    private CheckBox strictBox;
    private CheckBox debugBox;
    private EditText countdownEdit;
    private EditText dwellEdit;
    private EditText intervalEdit;
    private final Handler uiHandler = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        preferences = new AppPreferences(this);
        repository = new RuleRepository(this);
        logger = new LocalLogger(this);
        options = preferences.options();

        stateView = (TextView) findViewById(R.id.tv_service_state);
        ruleCountView = (TextView) findViewById(R.id.tv_rule_count);
        logView = (TextView) findViewById(R.id.tv_logs);
        rulesContainer = (LinearLayout) findViewById(R.id.rules_container);
        masterSwitch = (Switch) findViewById(R.id.switch_master);
        instantBox = (CheckBox) findViewById(R.id.cb_instant);
        genericBox = (CheckBox) findViewById(R.id.cb_generic);
        strictBox = (CheckBox) findViewById(R.id.cb_strict);
        debugBox = (CheckBox) findViewById(R.id.cb_debug_log);
        countdownEdit = (EditText) findViewById(R.id.et_countdown);
        dwellEdit = (EditText) findViewById(R.id.et_dwell);
        intervalEdit = (EditText) findViewById(R.id.et_interval);
        logView.setMovementMethod(new ScrollingMovementMethod());

        loadSettingsIntoUi();
        userRules = new ArrayList<SkipRule>(repository.userRules());
        renderRules();
        wireButtons();
        uiLoading = false;
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshState();
        refreshLogs();
    }

    private void wireButtons() {
        findViewById(R.id.btn_open_settings).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            }
        });

        findViewById(R.id.btn_demo).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, DemoSplashActivity.class));
            }
        });

        masterSwitch.setOnCheckedChangeListener(new CompoundListener() {
            @Override
            public void onCheckedChanged(CompoundButton button, boolean checked) {
                if (uiLoading) {
                    return;
                }
                options.masterEnabled = checked;
                preferences.save(options);
                AdSkipAccessibilityService.reloadRules();
            }
        });

        findViewById(R.id.btn_save_settings).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                options.instantMode = instantBox.isChecked();
                options.genericEnabled = genericBox.isChecked();
                options.strictMode = strictBox.isChecked();
                options.debugLogEnabled = debugBox.isChecked();
                options.countdownThresholdSec = parseInt(countdownEdit, 1);
                options.minDwellMs = parseInt(dwellEdit, 1200);
                options.globalMinIntervalMs = parseInt(intervalEdit, 700);
                options.masterEnabled = masterSwitch.isChecked();
                preferences.save(options);
                AdSkipAccessibilityService.reloadRules();
                toast(R.string.toast_settings_saved);
            }
        });

        findViewById(R.id.btn_sync_apps).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    int count = repository.syncDeviceRules(DeviceAppScanner.scan(MainActivity.this));
                    userRules = new ArrayList<SkipRule>(repository.userRules());
                    renderRules();
                    AdSkipAccessibilityService.reloadRules();
                    Toast.makeText(MainActivity.this,
                            getString(R.string.toast_synced, count), Toast.LENGTH_SHORT).show();
                } catch (RuntimeException e) {
                    toast(R.string.toast_invalid_json);
                }
            }
        });

        findViewById(R.id.btn_add_rule).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showRuleDialog(null);
            }
        });

        findViewById(R.id.btn_import_rules).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                intent.setType("application/json");
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                startActivityForResult(intent, REQUEST_IMPORT);
            }
        });

        findViewById(R.id.btn_export_rules).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                intent.setType("application/json");
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.putExtra(Intent.EXTRA_TITLE, "offline-splash-skip-rules.json");
                startActivityForResult(intent, REQUEST_EXPORT);
            }
        });

        findViewById(R.id.btn_restore_rules).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                new AlertDialog.Builder(MainActivity.this)
                        .setMessage(R.string.restore_confirm)
                        .setPositiveButton(android.R.string.ok, new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                repository.restoreBuiltin();
                                userRules = new ArrayList<SkipRule>();
                                renderRules();
                                AdSkipAccessibilityService.reloadRules();
                                toast(R.string.toast_restored);
                            }
                        })
                        .setNegativeButton(android.R.string.cancel, null)
                        .show();
            }
        });

        findViewById(R.id.btn_clear_logs).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                logger.clear();
                refreshLogs();
            }
        });
    }

    private void loadSettingsIntoUi() {
        masterSwitch.setChecked(options.masterEnabled);
        instantBox.setChecked(options.instantMode);
        genericBox.setChecked(options.genericEnabled);
        strictBox.setChecked(options.strictMode);
        debugBox.setChecked(options.debugLogEnabled);
        countdownEdit.setText(String.valueOf(options.countdownThresholdSec));
        dwellEdit.setText(String.valueOf(options.minDwellMs));
        intervalEdit.setText(String.valueOf(options.globalMinIntervalMs));
    }

    private void refreshState() {
        boolean running = AdSkipAccessibilityService.isServiceRunning();
        stateView.setText(running ? R.string.service_on : R.string.service_off);
    }

    private void refreshLogs() {
        logView.setText(logger.recent());
        uiHandler.post(new Runnable() {
            @Override
            public void run() {
                logView.scrollTo(0, logView.getHeight());
            }
        });
    }

    private void renderRules() {
        rulesContainer.removeAllViews();
        RuleSet merged = repository.load();
        ruleCountView.setText(getString(R.string.rule_count, merged.rules.size()));
        if (merged.rules.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText(R.string.no_rules);
            rulesContainer.addView(empty);
            return;
        }
        for (final SkipRule rule : merged.rules) {
            rulesContainer.addView(createRuleRow(rule));
        }
    }

    private View createRuleRow(final SkipRule rule) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(4, 8, 4, 8);
        row.setBackgroundColor(getResources().getColor(R.color.divider));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setPadding(8, 6, 8, 6);

        final CheckBox toggle = new CheckBox(this);
        toggle.setChecked(rule.enabled);
        toggle.setText((rule.generic ? getString(R.string.rule_generic_tag) + " " : "")
                + rule.displayName()
                + (rule.enabled ? "" : " " + getString(R.string.rule_disabled)));
        toggle.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        toggle.setOnCheckedChangeListener(new CompoundListener() {
            @Override
            public void onCheckedChanged(CompoundButton button, boolean checked) {
                if (uiLoading) {
                    return;
                }
                setRuleEnabled(rule.id, checked);
            }
        });
        top.addView(toggle);
        row.addView(top);

        TextView detail = new TextView(this);
        detail.setPadding(44, 0, 8, 4);
        detail.setTextSize(11f);
        detail.setText("pkg=" + TextUtils.join(",", rule.packages));
        row.addView(detail);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setPadding(8, 0, 8, 6);
        Button edit = new Button(this);
        edit.setText(R.string.btn_edit);
        edit.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showRuleDialog(rule);
            }
        });
        Button delete = new Button(this);
        delete.setText(R.string.btn_delete);
        delete.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                confirmDelete(rule);
            }
        });
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        edit.setLayoutParams(params);
        delete.setLayoutParams(params);
        actions.addView(edit);
        actions.addView(delete);
        row.addView(actions);
        return row;
    }

    private void setRuleEnabled(String id, boolean enabled) {
        int index = indexOfUserRule(id);
        SkipRule target;
        if (index >= 0) {
            target = userRules.get(index);
        } else {
            target = repository.load().find(id);
        }
        if (target == null) {
            return;
        }
        SkipRule updated = RuleParser.withEnabled(target, enabled);
        if (index >= 0) {
            userRules.set(index, updated);
        } else {
            userRules.add(updated);
        }
        commitRules();
    }

    private void confirmDelete(final SkipRule rule) {
        new AlertDialog.Builder(this)
                .setMessage(getString(R.string.delete_confirm, rule.displayName()))
                .setPositiveButton(android.R.string.ok, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        int index = indexOfUserRule(rule.id);
                        if (index >= 0) {
                            userRules.remove(index);
                        } else {
                            // 内置规则通过「停用覆盖」删除，保留可恢复性。
                            userRules.add(RuleParser.withEnabled(rule, false));
                        }
                        commitRules();
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private int indexOfUserRule(String id) {
        for (int i = 0; i < userRules.size(); i++) {
            if (id.equals(userRules.get(i).id)) {
                return i;
            }
        }
        return -1;
    }

    private void commitRules() {
        try {
            repository.saveUserRules(userRules);
            AdSkipAccessibilityService.reloadRules();
            renderRules();
            toast(R.string.toast_saved);
        } catch (RuntimeException e) {
            toast(R.string.toast_invalid_json);
        }
    }

    private void showRuleDialog(SkipRule existing) {
        ScrollView scroll = new ScrollView(this);
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(16, 8, 16, 8);
        scroll.addView(form);

        String id = existing == null ? "" : existing.id;
        String name = existing == null ? "" : existing.name;
        String packages = existing == null ? "" : TextUtils.join(",", existing.packages);
        String activities = existing == null ? "" : TextUtils.join(",", existing.activities);
        String texts = "";
        String descs = "";
        String ids = "";
        String region = Selector.REGION_ANY;
        int priority = 80;
        int dwell = 1500;
        int clicks = 2;
        if (existing != null && !existing.selectors.isEmpty()) {
            Selector selector = existing.selectors.get(0);
            texts = TextUtils.join(",", selector.textPatternStrings);
            descs = TextUtils.join(",", selector.descPatternStrings);
            ids = TextUtils.join(",", selector.idPatternStrings);
            if (!selector.regions.isEmpty()) {
                region = selector.regions.get(0);
            }
            priority = existing.priority;
            dwell = existing.minDwellMs;
            clicks = existing.maxClicks;
        }

        final EditText idEdit = addField(form, R.string.field_id, id);
        final EditText nameEdit = addField(form, R.string.field_name, name);
        final EditText packageEdit = addField(form, R.string.field_packages, packages);
        final EditText activityEdit = addField(form, R.string.field_activities, activities);
        final EditText textEdit = addField(form, R.string.field_texts, texts);
        final EditText descEdit = addField(form, R.string.field_descs, descs);
        final EditText idPatternEdit = addField(form, R.string.field_ids, ids);
        final EditText regionEdit = addField(form, R.string.field_region, region);
        final EditText priorityEdit = addField(form, R.string.field_priority, String.valueOf(priority));
        final EditText dwellEditLocal = addField(form, R.string.field_dwell, String.valueOf(dwell));
        final EditText clicksEdit = addField(form, R.string.field_clicks, String.valueOf(clicks));

        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle(existing == null ? R.string.dialog_add_title : R.string.dialog_edit_title);
        builder.setView(scroll);
        builder.setPositiveButton(R.string.save, new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface dialog, int which) {
                try {
                    SkipRule created = RuleParser.createRule(
                            idEdit.getText().toString(),
                            nameEdit.getText().toString(),
                            split(packageEdit),
                            split(activityEdit),
                            split(textEdit),
                            split(descEdit),
                            split(idPatternEdit),
                            regionEdit.getText().toString(),
                            parseInt(priorityEdit, 80),
                            parseInt(dwellEditLocal, 1500),
                            parseInt(clicksEdit, 2));
                    int index = indexOfUserRule(created.id);
                    if (index >= 0) {
                        userRules.set(index, created);
                    } else {
                        userRules.add(created);
                    }
                    commitRules();
                } catch (IllegalArgumentException e) {
                    toast(R.string.toast_invalid_json);
                }
            }
        });
        builder.setNegativeButton(R.string.cancel, null);
        builder.show();
    }

    private EditText addField(LinearLayout parent, int labelRes, String value) {
        TextView label = new TextView(this);
        label.setText(labelRes);
        label.setTextSize(12f);
        parent.addView(label);
        EditText edit = new EditText(this);
        edit.setText(value);
        edit.setSingleLine(true);
        parent.addView(edit);
        return edit;
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        Uri uri = data.getData();
        try {
            if (requestCode == REQUEST_IMPORT) {
                InputStream input = getContentResolver().openInputStream(uri);
                String json = readAll(input);
                repository.importRules(json);
                userRules = new ArrayList<SkipRule>(repository.userRules());
                renderRules();
                AdSkipAccessibilityService.reloadRules();
                toast(R.string.toast_imported);
            } else if (requestCode == REQUEST_EXPORT) {
                OutputStream output = getContentResolver().openOutputStream(uri);
                if (output == null) {
                    throw new IllegalStateException("无法打开本地输出流");
                }
                output.write(repository.exportJson().getBytes(UTF8));
                output.flush();
                output.close();
                toast(R.string.toast_exported);
            }
        } catch (Exception e) {
            toast(R.string.toast_invalid_json);
        }
    }

    private static List<String> split(EditText edit) {
        return com.offlineadskip.app.util.StringUtil.splitComma(edit.getText().toString());
    }

    private static int parseInt(EditText edit, int fallback) {
        try {
            return Integer.parseInt(edit.getText().toString().trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static String readAll(InputStream input) throws Exception {
        if (input == null) {
            throw new IllegalStateException("无法读取本地文件");
        }
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int count;
        try {
            while ((count = input.read(buffer)) != -1) {
                output.write(buffer, 0, count);
            }
        } finally {
            input.close();
        }
        return new String(output.toByteArray(), UTF8);
    }

    private void toast(int resId) {
        Toast.makeText(this, resId, Toast.LENGTH_SHORT).show();
    }

    /** 兼容匿名内部类的监听器基类，避免重复 import。 */
    private abstract static class CompoundListener
            implements android.widget.CompoundButton.OnCheckedChangeListener {
    }
}
