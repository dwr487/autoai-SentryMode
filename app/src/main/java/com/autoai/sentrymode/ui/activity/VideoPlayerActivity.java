package com.autoai.sentrymode.ui.activity;

import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;
import android.widget.ImageButton;
import android.widget.MediaController;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.VideoView;

import androidx.appcompat.app.AppCompatActivity;

import com.autoai.sentrymode.R;
import com.autoai.sentrymode.ui.widget.EventMarker;
import com.autoai.sentrymode.ui.widget.EventMarkerSeekBar;
import com.autoai.sentrymode.utils.Logger;

import java.util.ArrayList;
import java.util.List;

/**
 * 视频播放界面
 * <p>
 * 功能:
 * - 全屏播放视频
 * - 显示播放控制器 (播放/暂停/进度条)
 * - 显示视频标题和元数据
 * - 支持返回按钮
 *
 * @author ICC Team
 * @version 1.0
 */
public class VideoPlayerActivity extends AppCompatActivity {
    private static final String TAG = "VideoPlayerActivity";

    public static final String EXTRA_VIDEO_PATH = "video_path";
    public static final String EXTRA_VIDEO_TITLE = "video_title";

    private VideoView videoView;
    private MediaController mediaController;
    private TextView titleView;
    private ImageButton btnClose;

    private String videoPath;
    private String videoTitle;
    private int currentPosition = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // 全屏显示
        getWindow().setFlags(
                WindowManager.LayoutParams.FLAG_FULLSCREEN,
                WindowManager.LayoutParams.FLAG_FULLSCREEN
        );

        // 保持屏幕常亮
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        setContentView(R.layout.activity_video_player);

        // 获取参数
        videoPath = getIntent().getStringExtra(EXTRA_VIDEO_PATH);
        videoTitle = getIntent().getStringExtra(EXTRA_VIDEO_TITLE);

        if (videoPath == null) {
            Logger.e(TAG, "Video path is null");
            Toast.makeText(this, "视频路径无效", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        Logger.i(TAG, "Playing video: " + videoPath);

        initViews();
        setupVideoView();
    }

    private void initViews() {
        videoView = findViewById(R.id.video_view);
        titleView = findViewById(R.id.title_text);
        btnClose = findViewById(R.id.btn_close);

        // 设置标题
        if (videoTitle != null) {
            titleView.setText(videoTitle);
        }

        // 关闭按钮
        btnClose.setOnClickListener(v -> finish());
    }

    private void setupVideoView() {
        // 创建媒体控制器
        mediaController = new MediaController(this);
        mediaController.setAnchorView(videoView);
        videoView.setMediaController(mediaController);

        // 设置视频URI
        Uri videoUri = Uri.parse(videoPath);
        videoView.setVideoURI(videoUri);

        // 播放准备完成监听
        videoView.setOnPreparedListener(mp -> {
            Logger.i(TAG, "Video prepared");

            // 恢复上次播放位置
            if (currentPosition > 0) {
                videoView.seekTo(currentPosition);
            }

            // 自动播放
            videoView.start();

            // 隐藏标题栏 (3秒后)
            titleView.postDelayed(() -> {
                titleView.setVisibility(View.GONE);
                btnClose.setVisibility(View.GONE);
            }, 3000);

            // 设置视频信息
            int duration = mp.getDuration();
            int width = mp.getVideoWidth();
            int height = mp.getVideoHeight();
            Logger.i(TAG, String.format("Video info: %dx%d, duration=%dms",
                    width, height, duration));
        });

        // 播放完成监听
        videoView.setOnCompletionListener(mp -> {
            Logger.i(TAG, "Video playback completed");
            Toast.makeText(this, "播放完成", Toast.LENGTH_SHORT).show();
        });

        // 播放错误监听
        videoView.setOnErrorListener((mp, what, extra) -> {
            Logger.e(TAG, String.format("Video playback error: what=%d, extra=%d", what, extra));
            Toast.makeText(this, "播放失败: " + getErrorMessage(what, extra),
                    Toast.LENGTH_LONG).show();
            return true;
        });

        // 点击视频显示/隐藏标题栏
        videoView.setOnClickListener(v -> toggleControlsVisibility());
    }

    /**
     * 切换控制栏显示状态
     */
    private void toggleControlsVisibility() {
        if (titleView.getVisibility() == View.VISIBLE) {
            titleView.setVisibility(View.GONE);
            btnClose.setVisibility(View.GONE);
        } else {
            titleView.setVisibility(View.VISIBLE);
            btnClose.setVisibility(View.VISIBLE);

            // 3秒后自动隐藏
            titleView.postDelayed(() -> {
                if (videoView.isPlaying()) {
                    titleView.setVisibility(View.GONE);
                    btnClose.setVisibility(View.GONE);
                }
            }, 3000);
        }
    }

    /**
     * 获取错误消息
     */
    private String getErrorMessage(int what, int extra) {
        switch (what) {
            case MediaPlayer.MEDIA_ERROR_UNKNOWN:
                return "未知错误";
            case MediaPlayer.MEDIA_ERROR_SERVER_DIED:
                return "媒体服务器异常";
            default:
                return "错误代码: " + what + ", " + extra;
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        // 保存播放位置
        if (videoView != null && videoView.isPlaying()) {
            currentPosition = videoView.getCurrentPosition();
            videoView.pause();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        // 恢复播放
        if (videoView != null && currentPosition > 0) {
            videoView.seekTo(currentPosition);
            videoView.start();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        // 释放资源
        if (videoView != null) {
            videoView.stopPlayback();
        }
        Logger.i(TAG, "VideoPlayerActivity destroyed");
    }

    @Override
    public void onBackPressed() {
        super.onBackPressed();
        finish();
    }

    // ========== EventMarkerSeekBar 使用示例 ==========

    /**
     * 添加事件标记到进度条 (示例方法)
     * <p>
     * 使用场景:
     * 当获取到视频的风险事件列表后,调用此方法在进度条上标注事件位置
     * <p>
     * 集成步骤:
     * 1. 在 XML 布局中使用 EventMarkerSeekBar 替换默认 SeekBar
     * 2. 从视频元数据中获取事件列表
     * 3. 调用此方法添加标记
     *
     * @param eventMarkers 事件标记列表
     */
    private void addEventMarkersToSeekBar(List<EventMarker> eventMarkers) {
        // 方式1: 如果使用自定义 EventMarkerSeekBar
        // EventMarkerSeekBar seekBar = findViewById(R.id.custom_seekbar);
        // seekBar.setVideoDuration(videoView.getDuration());
        // seekBar.setEventMarkers(eventMarkers);

        // 方式2: 从视频元数据中加载事件标记 (示例)
        // loadEventMarkersFromMetadata();

        Logger.i(TAG, "Added " + eventMarkers.size() + " event markers to seekbar");
    }

    /**
     * 从视频元数据加载事件标记 (示例)
     * <p>
     * 实际应用中,事件标记信息可能存储在:
     * - 数据库中 (关联视频文件路径)
     * - 视频文件的同名 .json 文件中
     * - 云端服务器
     */
    private void loadEventMarkersFromMetadata() {
        List<EventMarker> markers = new ArrayList<>();

        // 示例: 创建一些测试标记
        markers.add(new EventMarker(5000, false, "车辆靠近", "evt_001"));   // 5秒,低风险
        markers.add(new EventMarker(15000, true, "车身碰撞", "evt_002"));    // 15秒,高风险
        markers.add(new EventMarker(30000, false, "异常晃动", "evt_003"));   // 30秒,低风险
        markers.add(new EventMarker(45000, true, "车窗破坏", "evt_004"));    // 45秒,高风险

        // TODO: 实际实现中应该从持久化存储加载
        // markers = videoMetadataRepository.getEventMarkers(videoPath);

        addEventMarkersToSeekBar(markers);
    }

    /**
     * 创建事件标记的工厂方法
     *
     * @param timestamp 时间戳 (ms)
     * @param riskLevel 风险等级 (1=低风险, 2=高风险)
     * @param eventType 事件类型
     * @param eventId   事件ID
     * @return 事件标记对象
     */
    private EventMarker createEventMarker(long timestamp, int riskLevel,
                                          String eventType, String eventId) {
        boolean isHighRisk = (riskLevel == 2);
        return new EventMarker(timestamp, isHighRisk, eventType, eventId);
    }
}
