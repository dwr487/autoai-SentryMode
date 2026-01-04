package com.autoai.sentrymode.ui.activity;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;

import com.autoai.sentrymode.R;
import com.autoai.sentrymode.core.statemachine.SentryState;
import com.autoai.sentrymode.core.video.watermark.WatermarkConfig;
import com.autoai.sentrymode.repository.SentryRepository;
import com.autoai.sentrymode.ui.viewmodel.SentryViewModel;
import com.autoai.sentrymode.ui.widget.WatermarkTestView;
import com.autoai.sentrymode.utils.Logger;

/**
 * Main Activity for testing Sentry Mode
 * <p>
 * 使用 MVVM 模式:
 * - ViewModel: 管理 UI 状态
 * - LiveData: 实时状态监听
 * - Repository: 业务逻辑封装
 */
public class MainActivity extends AppCompatActivity {
    private static final String TAG = "MainActivity";

    private SentryViewModel viewModel;
    private SentryRepository sentryRepository;
    private TextView statusText;
    private TextView stateDescriptionText;
    private TextView videoCountText;
    private TextView storageUsedText;
    private Button btnSentryMode;
    private Button btnVideoList;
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

        // 初始化 ViewModel
        viewModel = new ViewModelProvider(this).get(SentryViewModel.class);
        sentryRepository = SentryRepository.getInstance(this);

        initViews();
        setupListeners();
        observeViewModel();
    }

    private void initViews() {
        statusText = findViewById(R.id.status_text);
        stateDescriptionText = findViewById(R.id.state_description_text);
        videoCountText = findViewById(R.id.video_count_text);
        storageUsedText = findViewById(R.id.storage_used_text);
        btnSentryMode = findViewById(R.id.btn_sentry_mode);
        btnVideoList = findViewById(R.id.btn_video_list);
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
        // 哨兵模式主界面按钮点击
        btnSentryMode.setOnClickListener(v -> {
            Logger.i(TAG, "Sentry Mode clicked");
            Intent intent = new Intent(MainActivity.this, SentryModeActivity.class);
            startActivity(intent);
        });

        // 视频列表按钮点击
        btnVideoList.setOnClickListener(v -> {
            Logger.i(TAG, "Video list clicked");
            Intent intent = new Intent(MainActivity.this, VideoGridActivity.class);
            startActivity(intent);
        });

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

        btnStartLocal.setOnClickListener(v -> {
            Logger.i(TAG, "Start Local clicked");
            viewModel.startSentryMode(false); // 本地触发
        });

        btnStartRemote.setOnClickListener(v -> {
            Logger.i(TAG, "Start Remote clicked");
            viewModel.startSentryMode(true); // 远程触发
        });

        btnStopLocal.setOnClickListener(v -> {
            Logger.i(TAG, "Stop Local clicked");
            viewModel.stopSentryMode(false); // 本地停止
        });

        btnStopRemote.setOnClickListener(v -> {
            Logger.i(TAG, "Stop Remote clicked");
            viewModel.stopSentryMode(true); // 远程停止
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
     * 观察 ViewModel LiveData
     */
    private void observeViewModel() {
        // 观察 UI 状态变化
        viewModel.getUiState().observe(this, uiState -> {
            if (uiState == null) return;

            Logger.i(TAG, "UI State updated: " + uiState);

            // 更新状态描述
            if (stateDescriptionText != null) {
                stateDescriptionText.setText("状态: " + uiState.getStateDescription());

                // 根据状态设置颜色
                int color = getStateColor(uiState.state);
                stateDescriptionText.setTextColor(color);
            }

            // 更新录制状态
            String recordingStatus = uiState.isRecording ? "录制中..." : "未录制";
            updateStatus(uiState.getStateDescription() + " - " + recordingStatus);

            // 更新视频数量
            if (videoCountText != null) {
                videoCountText.setText("视频数量: " + uiState.videoCount);
            }

            // 更新存储使用量
            if (storageUsedText != null) {
                storageUsedText.setText("已用存储: " + uiState.getFormattedStorage());
            }

            // 根据状态更新按钮状态
            updateButtonStates(uiState.state);
        });

        // 观察错误消息
        viewModel.getErrorMessage().observe(this, errorMsg -> {
            if (errorMsg != null && !errorMsg.isEmpty()) {
                Logger.e(TAG, "Error: " + errorMsg);
                Toast.makeText(this, "错误: " + errorMsg, Toast.LENGTH_SHORT).show();
            }
        });

        // 观察 Toast 消息
        viewModel.getToastMessage().observe(this, toastMsg -> {
            if (toastMsg != null && !toastMsg.isEmpty()) {
                Logger.i(TAG, "Toast: " + toastMsg);
                Toast.makeText(this, toastMsg, Toast.LENGTH_SHORT).show();
            }
        });
    }

    /**
     * 根据状态获取颜色
     */
    private int getStateColor(SentryState state) {
        switch (state) {
            case INIT:
                return Color.GRAY;
            case INACTIVE:
                return Color.WHITE;
            case PRE_ARMED:
                return Color.YELLOW;
            case ACTIVE:
                return Color.GREEN;
            case PAUSED:
                return Color.rgb(255, 165, 0); // Orange
            default:
                return Color.WHITE;
        }
    }

    /**
     * 根据状态更新按钮状态
     */
    private void updateButtonStates(SentryState state) {
        boolean isActive = (state == SentryState.ACTIVE ||
                           state == SentryState.PRE_ARMED ||
                           state == SentryState.PAUSED);

        // 启动按钮
        if (btnStartLocal != null) {
            btnStartLocal.setEnabled(!isActive);
        }
        if (btnStartRemote != null) {
            btnStartRemote.setEnabled(!isActive);
        }

        // 停止按钮
        if (btnStopLocal != null) {
            btnStopLocal.setEnabled(isActive);
        }
        if (btnStopRemote != null) {
            btnStopRemote.setEnabled(isActive);
        }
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
