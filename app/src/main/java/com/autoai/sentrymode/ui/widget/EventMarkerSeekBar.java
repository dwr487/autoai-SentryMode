package com.autoai.sentrymode.ui.widget;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;

import androidx.appcompat.widget.AppCompatSeekBar;

import com.autoai.sentrymode.utils.Logger;

import java.util.ArrayList;
import java.util.List;

/**
 * 支持事件标记的自定义SeekBar
 * <p>
 * 功能:
 * 1. 在进度条上绘制事件标记 (垂直线)
 * 2. 支持两种风险等级的标记:
 *    - 低风险 (Lv1): 橙色 🟧
 *    - 高风险 (Lv2): 红色 🟥
 * 3. 标记位置根据视频时长自动计算
 * <p>
 * 使用方法:
 * <pre>
 * EventMarkerSeekBar seekBar = findViewById(R.id.video_seekbar);
 * List<EventMarker> markers = new ArrayList<>();
 * markers.add(new EventMarker(5000, false));  // 5秒处,低风险
 * markers.add(new EventMarker(15000, true));  // 15秒处,高风险
 * seekBar.setEventMarkers(markers);
 * </pre>
 *
 * @author ICC Team
 * @version 1.0
 */
public class EventMarkerSeekBar extends AppCompatSeekBar {
    private static final String TAG = "EventMarkerSeekBar";

    /**
     * 事件标记列表
     */
    private List<EventMarker> markers = new ArrayList<>();

    /**
     * 标记绘制画笔
     */
    private final Paint markerPaint;

    /**
     * 标记线宽度 (dp)
     */
    private static final float MARKER_WIDTH_DP = 3f;

    /**
     * 标记线高度占比 (相对于SeekBar高度)
     */
    private static final float MARKER_HEIGHT_RATIO = 0.8f;

    /**
     * 视频总时长 (ms)
     */
    private long videoDuration = 0;

    public EventMarkerSeekBar(Context context) {
        this(context, null);
    }

    public EventMarkerSeekBar(Context context, AttributeSet attrs) {
        this(context, attrs, android.R.attr.seekBarStyle);
    }

    public EventMarkerSeekBar(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);

        // 初始化画笔
        markerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        markerPaint.setStrokeWidth(dpToPx(MARKER_WIDTH_DP));
        markerPaint.setStrokeCap(Paint.Cap.ROUND);
    }

    /**
     * 设置事件标记列表
     *
     * @param markers 事件标记列表
     */
    public void setEventMarkers(List<EventMarker> markers) {
        this.markers = markers != null ? new ArrayList<>(markers) : new ArrayList<>();
        Logger.i(TAG, "Set " + this.markers.size() + " event markers");
        invalidate(); // 触发重绘
    }

    /**
     * 添加单个事件标记
     *
     * @param marker 事件标记
     */
    public void addEventMarker(EventMarker marker) {
        if (marker != null) {
            markers.add(marker);
            Logger.d(TAG, "Add event marker: " + marker);
            invalidate();
        }
    }

    /**
     * 清除所有事件标记
     */
    public void clearEventMarkers() {
        markers.clear();
        Logger.i(TAG, "Clear all event markers");
        invalidate();
    }

    /**
     * 设置视频总时长
     *
     * @param duration 视频时长 (ms)
     */
    public void setVideoDuration(long duration) {
        this.videoDuration = duration;
        Logger.d(TAG, "Video duration set to: " + duration + "ms");
    }

    @Override
    protected synchronized void onDraw(Canvas canvas) {
        // 先绘制原始SeekBar
        super.onDraw(canvas);

        // 绘制事件标记
        drawEventMarkers(canvas);
    }

    /**
     * 绘制事件标记
     *
     * @param canvas 画布
     */
    private void drawEventMarkers(Canvas canvas) {
        if (markers.isEmpty()) {
            return;
        }

        int width = getWidth() - getPaddingLeft() - getPaddingRight();
        int height = getHeight();
        int paddingLeft = getPaddingLeft();

        // 计算标记线的垂直范围
        float markerHeight = height * MARKER_HEIGHT_RATIO;
        float markerTop = (height - markerHeight) / 2f;
        float markerBottom = markerTop + markerHeight;

        // 获取SeekBar的最大值 (通常对应视频时长)
        int maxValue = getMax();
        if (maxValue <= 0) {
            Logger.w(TAG, "SeekBar max value is 0, skip drawing markers");
            return;
        }

        // 绘制每个标记
        for (EventMarker marker : markers) {
            // 计算标记的X坐标
            float x = paddingLeft + (marker.getTimestamp() / (float) maxValue) * width;

            // 设置标记颜色
            markerPaint.setColor(marker.getMarkerColor());

            // 绘制垂直线
            canvas.drawLine(x, markerTop, x, markerBottom, markerPaint);

            Logger.v(TAG, "Draw marker at x=" + x + ", timestamp=" +
                    marker.getTimestamp() + ", color=" +
                    Integer.toHexString(marker.getMarkerColor()));
        }
    }

    /**
     * dp转px
     *
     * @param dp dp值
     * @return px值
     */
    private float dpToPx(float dp) {
        return dp * getContext().getResources().getDisplayMetrics().density;
    }

    /**
     * 获取当前标记数量
     *
     * @return 标记数量
     */
    public int getMarkerCount() {
        return markers.size();
    }

    /**
     * 获取标记列表 (只读)
     *
     * @return 标记列表副本
     */
    public List<EventMarker> getEventMarkers() {
        return new ArrayList<>(markers);
    }
}
