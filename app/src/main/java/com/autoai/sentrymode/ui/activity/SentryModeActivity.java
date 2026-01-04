package com.autoai.sentrymode.ui.activity;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;

import com.autoai.sentrymode.R;
import com.autoai.sentrymode.core.statemachine.SentryState;
import com.autoai.sentrymode.repository.SentryRepository;
import com.autoai.sentrymode.ui.viewmodel.SentryViewModel;
import com.autoai.sentrymode.utils.Logger;

/**
 * 哨兵模式主界面
 * <p>
 * 功能:
 * 1. 展示哨兵模式说明
 * 2. 立即开启哨兵模式
 * 3. 预约开启哨兵模式
 * 4. 显示当前状态
 * <p>
 * 使用 MVVM 模式:
 * - ViewModel: 管理 UI 状态
 * - LiveData: 实时状态监听
 * - Repository: 业务逻辑封装
 *
 * @author ICC Team
 * @version 1.0
 */
public class SentryModeActivity extends AppCompatActivity {
    private static final String TAG = "SentryModeActivity";

    private SentryViewModel viewModel;
    private SentryRepository sentryRepository;

    // UI Components
    private ImageButton btnBack;
    private Button btnSchedule;
    private Button btnStartNow;
    private LinearLayout layoutCurrentStatus;
    private TextView tvCurrentState;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_sentry_mode);

        Logger.i(TAG, "SentryModeActivity created");

        // 初始化 ViewModel
        viewModel = new ViewModelProvider(this).get(SentryViewModel.class);
        sentryRepository = SentryRepository.getInstance(this);

        initViews();
        setupListeners();
        observeViewModel();
    }

    /**
     * 初始化视图组件
     */
    private void initViews() {
        btnBack = findViewById(R.id.btn_back);
        btnSchedule = findViewById(R.id.btn_schedule);
        btnStartNow = findViewById(R.id.btn_start_now);
        layoutCurrentStatus = findViewById(R.id.layout_current_status);
        tvCurrentState = findViewById(R.id.tv_current_state);
    }

    /**
     * 设置监听器
     */
    private void setupListeners() {
        // 返回按钮
        btnBack.setOnClickListener(v -> {
            Logger.i(TAG, "Back button clicked");
            finish();
        });

        // 预约开启按钮
        btnSchedule.setOnClickListener(v -> {
            Logger.i(TAG, "Schedule button clicked");
            // 跳转到预约设置界面
            Intent intent = new Intent(SentryModeActivity.this, SettingsActivity.class);
            startActivity(intent);
        });

        // 立即开启按钮
        btnStartNow.setOnClickListener(v -> {
            Logger.i(TAG, "Start Now button clicked");
            startSentryModeNow();
        });
    }

    /**
     * 立即开启哨兵模式
     */
    private void startSentryModeNow() {
        Logger.i(TAG, "Starting Sentry Mode immediately (local trigger)");

        // 通过 ViewModel 启动哨兵模式
        viewModel.startSentryMode(false); // false = 本地触发

        // 显示提示
        Toast.makeText(this, "正在启动哨兵模式...", Toast.LENGTH_SHORT).show();
    }

    /**
     * 观察 ViewModel LiveData
     */
    private void observeViewModel() {
        // 观察 UI 状态变化
        viewModel.getUiState().observe(this, uiState -> {
            if (uiState == null) return;

            Logger.i(TAG, "UI State updated: " + uiState);

            // 更新当前状态显示
            updateCurrentStateDisplay(uiState.state, uiState.getStateDescription());

            // 根据状态更新按钮状态
            updateButtonStates(uiState.state);
        });

        // 观察错误消息
        viewModel.getErrorMessage().observe(this, errorMsg -> {
            if (errorMsg != null && !errorMsg.isEmpty()) {
                Logger.e(TAG, "Error: " + errorMsg);
                Toast.makeText(this, "错误: " + errorMsg, Toast.LENGTH_LONG).show();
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
     * 更新当前状态显示
     *
     * @param state       当前状态
     * @param description 状态描述
     */
    private void updateCurrentStateDisplay(SentryState state, String description) {
        if (state == SentryState.INIT || state == SentryState.INACTIVE) {
            // INIT 或 INACTIVE 状态隐藏状态显示
            layoutCurrentStatus.setVisibility(View.GONE);
        } else {
            // 其他状态显示当前状态
            layoutCurrentStatus.setVisibility(View.VISIBLE);
            tvCurrentState.setText(description);

            // 根据状态设置颜色
            int color = getStateColor(state);
            tvCurrentState.setTextColor(color);
        }
    }

    /**
     * 根据状态获取颜色
     */
    private int getStateColor(SentryState state) {
        switch (state) {
            case INIT:
                return Color.GRAY;
            case INACTIVE:
                return Color.parseColor("#666666");
            case PRE_ARMED:
                return Color.parseColor("#FFA500"); // Orange
            case ACTIVE:
                return Color.parseColor("#4CAF50"); // Green
            case PAUSED:
                return Color.parseColor("#FF9800"); // Orange
            default:
                return Color.parseColor("#666666");
        }
    }

    /**
     * 根据状态更新按钮状态
     */
    private void updateButtonStates(SentryState state) {
        boolean isActive = (state == SentryState.ACTIVE ||
                state == SentryState.PRE_ARMED ||
                state == SentryState.PAUSED);

        // 哨兵模式已激活时,禁用"立即开启"按钮
        if (isActive) {
            btnStartNow.setEnabled(false);
            btnStartNow.setAlpha(0.5f);
            btnStartNow.setText("已开启");
        } else {
            btnStartNow.setEnabled(true);
            btnStartNow.setAlpha(1.0f);
            btnStartNow.setText("立即开启");
        }

        // 预约按钮始终可用
        btnSchedule.setEnabled(true);
    }

    @Override
    protected void onResume() {
        super.onResume();
        Logger.i(TAG, "SentryModeActivity resumed");
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        Logger.i(TAG, "SentryModeActivity destroyed");
    }
}
