package com.autoai.sentrymode.ui;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.RadioGroup;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import com.autoai.sentrymode.R;
import com.autoai.sentrymode.core.video.watermark.WatermarkConfig;
import com.autoai.sentrymode.repository.SentryRepository;
import com.autoai.sentrymode.utils.Logger;

/**
 * Main Activity for testing Sentry Mode
 */
public class MainActivity extends AppCompatActivity {
    private static final String TAG = "MainActivity";

    private SentryRepository sentryRepository;
    private TextView statusText;
    private Button btnSettings;
    private Button btnTestWarningLow;
    private Button btnTestWarningHigh;
    private Button btnStartLocal;
    private Button btnStartRemote;
    private Button btnStopLocal;
    private Button btnStopRemote;

    // 水印测试相关
    private WatermarkTestView watermarkTestView;
    private RadioGroup radioGroupPosition;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        Logger.i(TAG, "MainActivity created");

        sentryRepository = SentryRepository.getInstance(this);

        initViews();
        setupListeners();
    }

    private void initViews() {
        statusText = findViewById(R.id.status_text);
        btnSettings = findViewById(R.id.btn_settings);
        btnTestWarningLow = findViewById(R.id.btn_test_warning_low);
        btnTestWarningHigh = findViewById(R.id.btn_test_warning_high);
        btnStartLocal = findViewById(R.id.btn_start_local);
        btnStartRemote = findViewById(R.id.btn_start_remote);
        btnStopLocal = findViewById(R.id.btn_stop_local);
        btnStopRemote = findViewById(R.id.btn_stop_remote);

        // 水印测试相关
        watermarkTestView = findViewById(R.id.watermark_test_view);
        radioGroupPosition = findViewById(R.id.radio_group_position);

        updateStatus("Ready");
    }

    private void setupListeners() {
        // 设置按钮点击
        btnSettings.setOnClickListener(v -> {
            Logger.i(TAG, "Settings clicked");
            Intent intent = new Intent(MainActivity.this, SettingsActivity.class);
            startActivity(intent);
        });

        // 低风险警示测试
        btnTestWarningLow.setOnClickListener(v -> {
            Logger.i(TAG, "Test low risk warning");
            Intent intent = new Intent(MainActivity.this, WarningActivity.class);
            intent.putExtra(WarningActivity.EXTRA_RISK_LEVEL, WarningActivity.RISK_LEVEL_LOW);
            startActivity(intent);
        });

        // 高风险警报测试
        btnTestWarningHigh.setOnClickListener(v -> {
            Logger.i(TAG, "Test high risk warning");
            Intent intent = new Intent(MainActivity.this, WarningActivity.class);
            intent.putExtra(WarningActivity.EXTRA_RISK_LEVEL, WarningActivity.RISK_LEVEL_HIGH);
            startActivity(intent);
        });

        btnStartLocal.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Logger.i(TAG, "Start Local clicked");
                sentryRepository.startSentryLocal();
                updateStatus("Started (Local)");
            }
        });

        btnStartRemote.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Logger.i(TAG, "Start Remote clicked");
                sentryRepository.startSentryRemote();
                updateStatus("Started (Remote)");
            }
        });

        btnStopLocal.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Logger.i(TAG, "Stop Local clicked");
                sentryRepository.stopSentryLocal();
                updateStatus("Stopped (Local)");
            }
        });

        btnStopRemote.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Logger.i(TAG, "Stop Remote clicked");
                sentryRepository.stopSentryRemote();
                updateStatus("Stopped (Remote)");
            }
        });

        // 水印位置切换监听
        radioGroupPosition.setOnCheckedChangeListener(new RadioGroup.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(RadioGroup group, int checkedId) {
                WatermarkConfig.Position position = getPositionFromRadioId(checkedId);
                updateWatermarkPosition(position);
            }
        });
    }

    private void updateStatus(String status) {
        statusText.setText("Status: " + status);
    }

    /**
     * 根据RadioButton ID获取水印位置
     */
    private WatermarkConfig.Position getPositionFromRadioId(int checkedId) {
        if (checkedId == R.id.radio_top_left) {
            return WatermarkConfig.Position.TOP_LEFT;
        } else if (checkedId == R.id.radio_top_right) {
            return WatermarkConfig.Position.TOP_RIGHT;
        } else if (checkedId == R.id.radio_bottom_left) {
            return WatermarkConfig.Position.BOTTOM_LEFT;
        } else if (checkedId == R.id.radio_bottom_right) {
            return WatermarkConfig.Position.BOTTOM_RIGHT;
        } else {
            return WatermarkConfig.Position.TOP_LEFT; // 默认
        }
    }

    /**
     * 更新水印位置
     */
    private void updateWatermarkPosition(WatermarkConfig.Position position) {
        Logger.i(TAG, "Update watermark position: " + position);

        // 创建新的水印配置
        WatermarkConfig config = new WatermarkConfig.Builder()
                .showTimestamp(true)
                .timestampFormat("yyyy-MM-dd HH:mm:ss")
                .showVin(true)
                .vin("LSVNU61E8KN123456")
                .customText("Sentry Mode Test")
                .position(position)
                .textSize(24)
                .textColor(Color.WHITE)
                .backgroundColor(0x80000000)  // 50%透明黑色
                .margin(16)
                .build();

        // 更新水印配置
        watermarkTestView.updateWatermarkConfig(config);

        updateStatus("Watermark position: " + position);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();

        // 清理水印资源
        if (watermarkTestView != null) {
            watermarkTestView.cleanup();
        }

        Logger.i(TAG, "MainActivity destroyed");
    }
}
