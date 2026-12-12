package com.spark.douyin;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.util.List;

/**
 * 设置界面：权限引导、服务启停、JSON 配置编辑、日志查看。
 */
public class MainActivity extends Activity {
    private TextView statusView;
    private TextView logView;
    private EditText configEdit;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable refresher = new Runnable() {
        @Override
        public void run() {
            refreshStatus();
            refreshLogs();
            handler.postDelayed(this, 2000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        buildUi();
        requestNotificationPermission();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshStatus();
        refreshLogs();
        handler.removeCallbacks(refresher);
        handler.postDelayed(refresher, 2000);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(refresher);
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(refresher);
        super.onDestroy();
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        root.setPadding(pad, pad, pad, pad);
        scroll.addView(root, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView title = new TextView(this);
        title.setText("抖音续火花");
        title.setTextSize(24);
        title.setGravity(Gravity.CENTER_HORIZONTAL);
        root.addView(title);

        TextView hint = new TextView(this);
        hint.setText("按 1、2、3 开启权限，然后点“启动服务”。只在亮屏且解锁时执行点击。"
                + "\n配置里的 name 必须和抖音通知标题里的昵称完全一致。");
        hint.setTextSize(13);
        hint.setPadding(0, dp(8), 0, dp(8));
        root.addView(hint);

        statusView = new TextView(this);
        statusView.setTextSize(14);
        statusView.setPadding(0, dp(8), 0, dp(12));
        root.addView(statusView);

        root.addView(button("1. 开启无障碍服务", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            }
        }));

        root.addView(button("2. 开启通知读取权限", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
            }
        }));

        root.addView(button("3. 关闭电池优化", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                requestIgnoreBattery();
            }
        }));

        root.addView(button("启动服务", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startServiceNow();
            }
        }));

        root.addView(button("停止服务", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                stopServiceNow();
            }
        }));

        TextView configLabel = new TextView(this);
        configLabel.setText("配置 JSON（改完点保存，再重启服务）");
        configLabel.setTextSize(14);
        configLabel.setPadding(0, dp(16), 0, dp(6));
        root.addView(configLabel);

        configEdit = new EditText(this);
        configEdit.setGravity(Gravity.TOP | Gravity.START);
        configEdit.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        configEdit.setTypeface(android.graphics.Typeface.MONOSPACE);
        configEdit.setTextSize(12);
        configEdit.setText(Config.getJson(this));
        LinearLayout.LayoutParams editParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(340));
        root.addView(configEdit, editParams);

        root.addView(button("保存配置", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                saveConfig();
            }
        }));

        root.addView(button("恢复示例配置", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                configEdit.setText(Config.defaultJson(MainActivity.this));
                Toast.makeText(MainActivity.this,
                        "已填入示例，点“保存配置”后生效", Toast.LENGTH_SHORT).show();
            }
        }));

        TextView logLabel = new TextView(this);
        logLabel.setText("运行日志");
        logLabel.setTextSize(14);
        logLabel.setPadding(0, dp(16), 0, dp(6));
        root.addView(logLabel);

        logView = new TextView(this);
        logView.setTextSize(11);
        logView.setTypeface(android.graphics.Typeface.MONOSPACE);
        logView.setText("暂无日志");
        root.addView(logView);

        setContentView(scroll);
    }

    private Button button(String text, View.OnClickListener listener) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(6);
        b.setLayoutParams(lp);
        b.setOnClickListener(listener);
        return b;
    }

    private void refreshStatus() {
        String accessibility = isAccessibilityEnabled() ? "已开启" : "未开启";
        String notification = isNotificationAccessEnabled() ? "已开启" : "未开启";
        String service = SparkService.isRunning() ? "运行中" : "已停止";
        String battery = isIgnoringBattery() ? "已忽略（推荐）" : "未忽略";

        statusView.setText("无障碍服务：" + accessibility
                + "\n通知读取：" + notification
                + "\n前台服务：" + service
                + "\n电池优化：" + battery);
    }

    private void refreshLogs() {
        List<String> logs = Util.recentLogs();
        if (logs.isEmpty()) {
            logView.setText("暂无日志");
            return;
        }
        int from = Math.max(0, logs.size() - 12);
        StringBuilder sb = new StringBuilder();
        for (int i = from; i < logs.size(); i++) {
            sb.append(logs.get(i)).append('\n');
        }
        logView.setText(sb.toString());
    }

    private boolean isAccessibilityEnabled() {
        if (DouyinAccessibilityService.getInstance() != null) return true;
        try {
            String enabled = Settings.Secure.getString(getContentResolver(),
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            if (enabled == null) return false;
            String full = getPackageName() + "/"
                    + DouyinAccessibilityService.class.getName();
            String shortName = getPackageName() + "/.DouyinAccessibilityService";
            return enabled.contains(full) || enabled.contains(shortName);
        } catch (Exception e) {
            return false;
        }
    }

    private boolean isNotificationAccessEnabled() {
        try {
            String flat = Settings.Secure.getString(getContentResolver(),
                    "enabled_notification_listeners");
            return flat != null && flat.contains(getPackageName());
        } catch (Exception e) {
            return false;
        }
    }

    private boolean isIgnoringBattery() {
        try {
            PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
            return pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
        } catch (Exception e) {
            return false;
        }
    }

    private void requestIgnoreBattery() {
        try {
            Intent intent = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
            intent.setData(Uri.parse("package:" + getPackageName()));
            startActivity(intent);
        } catch (Exception e) {
            try {
                startActivity(new Intent(
                        Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
            } catch (Exception ignored) {
            }
        }
    }

    private void startServiceNow() {
        try {
            Intent intent = new Intent(this, SparkService.class);
            if (Build.VERSION.SDK_INT >= 26) {
                startForegroundService(intent);
            } else {
                startService(intent);
            }
            Toast.makeText(this, "服务启动中", Toast.LENGTH_SHORT).show();
            handler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    refreshStatus();
                }
            }, 800);
        } catch (Exception e) {
            Toast.makeText(this, "启动失败：" + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void stopServiceNow() {
        stopService(new Intent(this, SparkService.class));
        Toast.makeText(this, "服务已停止", Toast.LENGTH_SHORT).show();
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                refreshStatus();
            }
        }, 500);
    }

    private void saveConfig() {
        String json = configEdit.getText().toString().trim();
        try {
            new JSONObject(json);
            Config.setJson(this, json);
            BotEngine.get(this).reloadConfig();
            Toast.makeText(this, "配置已保存，重启服务后生效",
                    Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(this, "JSON 格式错误：" + e.getMessage(),
                    Toast.LENGTH_LONG).show();
        }
    }

    private void requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(
                        new String[]{Manifest.permission.POST_NOTIFICATIONS}, 100);
            }
        }
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }
}
