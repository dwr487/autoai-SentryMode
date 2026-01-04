package com.autoai.sentrymode.ui.activity;

import android.animation.Animator;
import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.autoai.sentrymode.R;
import com.autoai.sentrymode.utils.Logger;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * 哨兵模式警告界面
 * <p>
 * 功能:
 * - 显示低风险警示（粉色）或高风险警报（红色）
 * - 脉动圆圈动画效果
 * - 黑屏显示，车机保持激活状态
 * - 实时时间显示
 *
 * @author ICC Team
 * @version 1.0
 */
public class WarningActivity extends AppCompatActivity {
    private static final String TAG = "WarningActivity";

    // Intent Extra Keys
    public static final String EXTRA_RISK_LEVEL = "risk_level";
    public static final String EXTRA_MESSAGE = "message";

    // 风险等级
    public static final int RISK_LEVEL_LOW = 0;      // 低风险（警示）
    public static final int RISK_LEVEL_HIGH = 1;     // 高风险（警报）

    // UI组件
    private View pulseOuter;
    private View pulseMiddle;
    private View pulseInner;
    private ImageView warningIcon;
    private TextView warningTitle;
    private TextView warningMessage;
    private TextView timeText;

    // 动画
    private AnimatorSet pulseAnimation;

    // 时间更新Handler
    private final Handler timeHandler = new Handler(Looper.getMainLooper());
    private final Runnable timeUpdateRunnable = new Runnable() {
        @Override
        public void run() {
            updateTime();
            timeHandler.postDelayed(this, 1000);  // 每秒更新
        }
    };

    // 风险等级
    private int riskLevel = RISK_LEVEL_LOW;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // 设置全屏显示（黑屏状态）
        setupFullScreen();

        setContentView(R.layout.activity_warning);

        Logger.i(TAG, "WarningActivity created");

        // 解析Intent参数
        parseIntent();

        // 初始化UI
        initViews();

        // 设置UI状态
        setupUiForRiskLevel();

        // 启动脉动动画
        startPulseAnimation();

        // 开始时间更新
        startTimeUpdate();
    }

    /**
     * 设置全屏显示
     */
    private void setupFullScreen() {
        // 隐藏状态栏和导航栏
        getWindow().setFlags(
                WindowManager.LayoutParams.FLAG_FULLSCREEN,
                WindowManager.LayoutParams.FLAG_FULLSCREEN
        );

        // 保持屏幕常亮
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        // 设置系统UI可见性
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_FULLSCREEN |
                        View.SYSTEM_UI_FLAG_HIDE_NAVIGATION |
                        View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        );
    }

    /**
     * 解析Intent参数
     */
    private void parseIntent() {
        Intent intent = getIntent();
        if (intent != null) {
            riskLevel = intent.getIntExtra(EXTRA_RISK_LEVEL, RISK_LEVEL_LOW);
            String message = intent.getStringExtra(EXTRA_MESSAGE);

            Logger.i(TAG, "Risk level: " + riskLevel + ", Message: " + message);

            if (message != null) {
                // 如果有自定义消息，后续会更新UI
            }
        }
    }

    /**
     * 初始化UI组件
     */
    private void initViews() {
        pulseOuter = findViewById(R.id.pulse_outer);
        pulseMiddle = findViewById(R.id.pulse_middle);
        pulseInner = findViewById(R.id.pulse_inner);
        warningIcon = findViewById(R.id.warning_icon);
        warningTitle = findViewById(R.id.warning_title);
        warningMessage = findViewById(R.id.warning_message);
        timeText = findViewById(R.id.time_text);
    }

    /**
     * 根据风险等级设置UI
     */
    private void setupUiForRiskLevel() {
        if (riskLevel == RISK_LEVEL_HIGH) {
            // 高风险：红色主题
            pulseOuter.setBackground(ContextCompat.getDrawable(this, R.drawable.circle_pulse_outer_alert));
            pulseMiddle.setBackground(ContextCompat.getDrawable(this, R.drawable.circle_pulse_middle_alert));
            pulseInner.setBackground(ContextCompat.getDrawable(this, R.drawable.circle_pulse_inner_alert));

            warningTitle.setText("检测到高风险情况");
            warningMessage.setText("请注意");

            Logger.i(TAG, "UI set to HIGH risk (red)");
        } else {
            // 低风险：粉色主题（默认）
            pulseOuter.setBackground(ContextCompat.getDrawable(this, R.drawable.circle_pulse_outer));
            pulseMiddle.setBackground(ContextCompat.getDrawable(this, R.drawable.circle_pulse_middle));
            pulseInner.setBackground(ContextCompat.getDrawable(this, R.drawable.circle_pulse_inner));

            warningTitle.setText("哨兵模式已激活");
            warningMessage.setText("正在监控中");

            Logger.i(TAG, "UI set to LOW risk (pink)");
        }

        // 自定义消息（如果有）
        String customMessage = getIntent().getStringExtra(EXTRA_MESSAGE);
        if (customMessage != null) {
            warningMessage.setText(customMessage);
        }
    }

    /**
     * 启动脉动动画
     */
    private void startPulseAnimation() {
        // 外圈脉动动画（缩放 + 透明度）
        ObjectAnimator scaleXOuter = ObjectAnimator.ofFloat(pulseOuter, "scaleX", 1.0f, 1.2f);
        ObjectAnimator scaleYOuter = ObjectAnimator.ofFloat(pulseOuter, "scaleY", 1.0f, 1.2f);
        ObjectAnimator alphaOuter = ObjectAnimator.ofFloat(pulseOuter, "alpha", 0.8f, 0.3f);

        // 中圈脉动动画
        ObjectAnimator scaleXMiddle = ObjectAnimator.ofFloat(pulseMiddle, "scaleX", 1.0f, 1.15f);
        ObjectAnimator scaleYMiddle = ObjectAnimator.ofFloat(pulseMiddle, "scaleY", 1.0f, 1.15f);
        ObjectAnimator alphaMiddle = ObjectAnimator.ofFloat(pulseMiddle, "alpha", 0.9f, 0.5f);

        // 内圈脉动动画
        ObjectAnimator scaleXInner = ObjectAnimator.ofFloat(pulseInner, "scaleX", 1.0f, 1.1f);
        ObjectAnimator scaleYInner = ObjectAnimator.ofFloat(pulseInner, "scaleY", 1.0f, 1.1f);
        ObjectAnimator alphaInner = ObjectAnimator.ofFloat(pulseInner, "alpha", 1.0f, 0.7f);

        // 设置动画时长
        long duration = riskLevel == RISK_LEVEL_HIGH ? 800 : 1500;  // 高风险动画更快

        scaleXOuter.setDuration(duration);
        scaleYOuter.setDuration(duration);
        alphaOuter.setDuration(duration);

        scaleXMiddle.setDuration(duration);
        scaleYMiddle.setDuration(duration);
        alphaMiddle.setDuration(duration);

        scaleXInner.setDuration(duration);
        scaleYInner.setDuration(duration);
        alphaInner.setDuration(duration);

        // 创建AnimatorSet
        pulseAnimation = new AnimatorSet();
        pulseAnimation.playTogether(
                scaleXOuter, scaleYOuter, alphaOuter,
                scaleXMiddle, scaleYMiddle, alphaMiddle,
                scaleXInner, scaleYInner, alphaInner
        );

        // 设置重复模式
        pulseAnimation.setStartDelay(0);
        pulseAnimation.addListener(new Animator.AnimatorListener() {
            @Override
            public void onAnimationStart(Animator animation) {
            }

            @Override
            public void onAnimationEnd(Animator animation) {
                // 动画结束后重新开始
                if (pulseAnimation != null) {
                    pulseAnimation.start();
                }
            }

            @Override
            public void onAnimationCancel(Animator animation) {
            }

            @Override
            public void onAnimationRepeat(Animator animation) {
            }
        });

        // 启动动画
        pulseAnimation.start();

        Logger.i(TAG, "Pulse animation started (duration: " + duration + "ms)");
    }

    /**
     * 开始时间更新
     */
    private void startTimeUpdate() {
        updateTime();
        timeHandler.post(timeUpdateRunnable);
    }

    /**
     * 更新时间显示
     */
    private void updateTime() {
        SimpleDateFormat sdf = new SimpleDateFormat("HH:mm", Locale.getDefault());
        String currentTime = sdf.format(new Date());
        timeText.setText(currentTime);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();

        // 停止动画
        if (pulseAnimation != null) {
            pulseAnimation.cancel();
            pulseAnimation = null;
        }

        // 停止时间更新
        timeHandler.removeCallbacks(timeUpdateRunnable);

        Logger.i(TAG, "WarningActivity destroyed");
    }

    @Override
    public void onBackPressed() {
        super.onBackPressed();
        // 禁用返回键，防止误操作退出
//        Logger.w(TAG, "Back button disabled in WarningActivity");
    }
}
