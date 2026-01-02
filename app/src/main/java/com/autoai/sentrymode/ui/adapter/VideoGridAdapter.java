package com.autoai.sentrymode.ui.adapter;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.media.ThumbnailUtils;
import android.provider.MediaStore;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.autoai.sentrymode.R;
import com.autoai.sentrymode.core.storage.VideoItem;
import com.autoai.sentrymode.utils.Logger;

import java.util.List;

/**
 * 视频网格适配器
 * <p>
 * 特性:
 * - 网格布局展示视频卡片
 * - 显示视频缩略图 (自动提取第一帧)
 * - 显示视频元数据 (时间/大小/事件类型)
 * - 支持选择模式 (CheckBox)
 * - 长按进入选择模式
 *
 * @author ICC Team
 * @version 1.0
 */
public class VideoGridAdapter extends RecyclerView.Adapter<VideoGridAdapter.VideoViewHolder> {
    private static final String TAG = "VideoGridAdapter";

    private final Context context;
    private final List<VideoItem> videoList;
    private final OnVideoItemClickListener listener;
    private boolean selectionMode = false;

    public interface OnVideoItemClickListener {
        void onVideoClick(VideoItem item);
        void onVideoLongClick(VideoItem item);
    }

    public VideoGridAdapter(Context context, List<VideoItem> videoList, OnVideoItemClickListener listener) {
        this.context = context;
        this.videoList = videoList;
        this.listener = listener;
    }

    @NonNull
    @Override
    public VideoViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(context).inflate(
                R.layout.item_video_grid,
                parent,
                false
        );
        return new VideoViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull VideoViewHolder holder, int position) {
        VideoItem item = videoList.get(position);
        holder.bind(item);
    }

    @Override
    public int getItemCount() {
        return videoList.size();
    }

    /**
     * 设置选择模式
     */
    public void setSelectionMode(boolean selectionMode) {
        this.selectionMode = selectionMode;
        notifyDataSetChanged();
    }

    /**
     * 获取选中数量
     */
    public int getSelectedCount() {
        int count = 0;
        for (VideoItem item : videoList) {
            if (item.isSelected()) {
                count++;
            }
        }
        return count;
    }

    /**
     * ViewHolder
     */
    class VideoViewHolder extends RecyclerView.ViewHolder {
        private final ImageView thumbnailView;
        private final TextView timeView;
        private final TextView sizeView;
        private final TextView eventTypeView;
        private final CheckBox checkBox;
        private final View cardView;
        private final View selectedOverlay;

        public VideoViewHolder(@NonNull View itemView) {
            super(itemView);
            thumbnailView = itemView.findViewById(R.id.thumbnail);
            timeView = itemView.findViewById(R.id.time_text);
            sizeView = itemView.findViewById(R.id.size_text);
            eventTypeView = itemView.findViewById(R.id.event_type_text);
            checkBox = itemView.findViewById(R.id.checkbox);
            cardView = itemView.findViewById(R.id.card_view);
            selectedOverlay = itemView.findViewById(R.id.selected_overlay);
        }

        public void bind(VideoItem item) {
            // 显示时间
            timeView.setText(item.getFormattedTime());

            // 显示文件大小
            sizeView.setText(item.getFormattedSize());

            // 显示事件类型
            eventTypeView.setText(item.getEventTypeDescription());
            eventTypeView.setBackgroundColor(getEventTypeColor(item.getEventType()));

            // 加载缩略图
            loadThumbnail(item);

            // 选择模式
            if (selectionMode) {
                checkBox.setVisibility(View.VISIBLE);
                checkBox.setChecked(item.isSelected());
                selectedOverlay.setVisibility(item.isSelected() ? View.VISIBLE : View.GONE);
            } else {
                checkBox.setVisibility(View.GONE);
                selectedOverlay.setVisibility(View.GONE);
            }

            // 点击事件
            cardView.setOnClickListener(v -> {
                if (listener != null) {
                    listener.onVideoClick(item);
                }
            });

            // 长按事件
            cardView.setOnLongClickListener(v -> {
                if (listener != null) {
                    listener.onVideoLongClick(item);
                }
                return true;
            });
        }

        /**
         * 加载视频缩略图
         */
        private void loadThumbnail(VideoItem item) {
            // 在后台线程加载缩略图
            new Thread(() -> {
                try {
                    Bitmap thumbnail = ThumbnailUtils.createVideoThumbnail(
                            item.getFilePath(),
                            MediaStore.Video.Thumbnails.MINI_KIND
                    );

                    // 在主线程更新UI
                    if (thumbnail != null) {
                        ((android.app.Activity) context).runOnUiThread(() -> {
                            thumbnailView.setImageBitmap(thumbnail);
                            thumbnailView.setScaleType(ImageView.ScaleType.CENTER_CROP);
                        });
                    } else {
                        // 缩略图加载失败,显示默认图标
                        ((android.app.Activity) context).runOnUiThread(() -> {
                            thumbnailView.setImageResource(R.drawable.ic_video_placeholder);
                            thumbnailView.setScaleType(ImageView.ScaleType.CENTER);
                        });
                    }
                } catch (Exception e) {
                    Logger.e(TAG, "Failed to load thumbnail for: " + item.getFilePath(), e);
                    ((android.app.Activity) context).runOnUiThread(() -> {
                        thumbnailView.setImageResource(R.drawable.ic_video_placeholder);
                        thumbnailView.setScaleType(ImageView.ScaleType.CENTER);
                    });
                }
            }).start();
        }

        /**
         * 根据事件类型获取颜色
         */
        private int getEventTypeColor(String eventType) {
            switch (eventType) {
                case VideoItem.EventType.MANUAL:
                    return Color.parseColor("#00D9B5");  // 绿色 (手动)
                case VideoItem.EventType.SCHEDULED:
                    return Color.parseColor("#3B82F6");  // 蓝色 (预约)
                case VideoItem.EventType.INTRUSION:
                    return Color.parseColor("#EF4444");  // 红色 (入侵)
                case VideoItem.EventType.COLLISION:
                    return Color.parseColor("#F59E0B");  // 橙色 (碰撞)
                case VideoItem.EventType.ABNORMAL_SOUND:
                    return Color.parseColor("#EC4899");  // 粉色 (异响)
                case VideoItem.EventType.THEFT:
                    return Color.parseColor("#DC2626");  // 深红 (盗窃)
                default:
                    return Color.parseColor("#6B7280");  // 灰色 (未知)
            }
        }
    }
}
