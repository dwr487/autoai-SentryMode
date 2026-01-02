package com.autoai.sentrymode.ui.activity;

import android.content.Intent;
import android.os.Bundle;
import android.os.Environment;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.autoai.sentrymode.R;
import com.autoai.sentrymode.core.storage.VideoItem;
import com.autoai.sentrymode.ui.adapter.VideoGridAdapter;
import com.autoai.sentrymode.utils.Logger;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 视频网格界面 (GridView布局)
 * <p>
 * 功能:
 * - 网格显示所有录制的视频 (4列布局,适配车载大屏)
 * - 显示视频缩略图和元数据
 * - 支持下拉刷新
 * - 点击播放视频
 * - 长按进入选择模式
 * - 批量管理 (全选/删除)
 *
 * @author ICC Team
 * @version 1.0
 */
public class VideoGridActivity extends AppCompatActivity
        implements VideoGridAdapter.OnVideoItemClickListener {

    private static final String TAG = "VideoGridActivity";
    private static final String VIDEO_DIR = "sentry_videos";
    private static final int GRID_SPAN_COUNT = 4;  // 网格列数 (车载大屏适配)

    private RecyclerView recyclerView;
    private SwipeRefreshLayout swipeRefreshLayout;
    private TextView emptyView;
    private TextView statsView;

    private VideoGridAdapter adapter;
    private List<VideoItem> videoList = new ArrayList<>();

    private boolean isSelectionMode = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_video_grid);

        Logger.i(TAG, "VideoGridActivity created");

        // 设置ActionBar
        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle("视频列表");
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }

        initViews();
        setupRecyclerView();
        loadVideoList();
    }

    private void initViews() {
        recyclerView = findViewById(R.id.recycler_view);
        swipeRefreshLayout = findViewById(R.id.swipe_refresh_layout);
        emptyView = findViewById(R.id.empty_view);
        statsView = findViewById(R.id.stats_view);

        // 下拉刷新监听
        swipeRefreshLayout.setOnRefreshListener(this::loadVideoList);
        swipeRefreshLayout.setColorSchemeResources(
                android.R.color.holo_blue_bright,
                android.R.color.holo_green_light,
                android.R.color.holo_orange_light,
                android.R.color.holo_red_light
        );
    }

    private void setupRecyclerView() {
        adapter = new VideoGridAdapter(this, videoList, this);

        // 使用GridLayoutManager (4列网格布局)
        GridLayoutManager gridLayoutManager = new GridLayoutManager(this, GRID_SPAN_COUNT);
        recyclerView.setLayoutManager(gridLayoutManager);
        recyclerView.setAdapter(adapter);

        Logger.i(TAG, "RecyclerView setup with " + GRID_SPAN_COUNT + " columns");
    }

    /**
     * 加载视频列表
     */
    private void loadVideoList() {
        Logger.i(TAG, "Loading video list...");

        // 清空现有列表
        videoList.clear();

        // 获取视频目录
        File videoDir = new File(
                Environment.getExternalStorageDirectory(),
                VIDEO_DIR
        );

        if (!videoDir.exists()) {
            Logger.w(TAG, "Video directory not exists: " + videoDir.getAbsolutePath());
            updateUI();
            return;
        }

        // 扫描视频文件
        File[] files = videoDir.listFiles((dir, name) -> name.endsWith(".mp4"));
        if (files != null && files.length > 0) {
            for (File file : files) {
                VideoItem item = VideoItem.fromFile(file);
                videoList.add(item);
            }

            // 按时间倒序排列
            Collections.sort(videoList);

            Logger.i(TAG, "Loaded " + videoList.size() + " videos");
        }

        updateUI();
    }

    /**
     * 更新UI
     */
    private void updateUI() {
        // 停止刷新动画
        if (swipeRefreshLayout.isRefreshing()) {
            swipeRefreshLayout.setRefreshing(false);
        }

        // 更新列表
        adapter.notifyDataSetChanged();

        // 显示空状态或统计信息
        if (videoList.isEmpty()) {
            emptyView.setVisibility(View.VISIBLE);
            recyclerView.setVisibility(View.GONE);
            statsView.setVisibility(View.GONE);
        } else {
            emptyView.setVisibility(View.GONE);
            recyclerView.setVisibility(View.VISIBLE);
            statsView.setVisibility(View.VISIBLE);

            // 计算统计信息
            long totalSize = 0;
            for (VideoItem item : videoList) {
                totalSize += item.getFileSize();
            }

            String stats = String.format("共 %d 个视频, 占用 %s",
                    videoList.size(),
                    formatSize(totalSize));
            statsView.setText(stats);
        }

        // 更新ActionBar标题
        if (isSelectionMode) {
            int selectedCount = adapter.getSelectedCount();
            if (getSupportActionBar() != null) {
                getSupportActionBar().setTitle("已选择 " + selectedCount + " 项");
            }
        }
    }

    /**
     * 格式化文件大小
     */
    private String formatSize(long bytes) {
        if (bytes < 1024) {
            return bytes + " B";
        } else if (bytes < 1024 * 1024) {
            return String.format("%.1f KB", bytes / 1024.0);
        } else if (bytes < 1024 * 1024 * 1024) {
            return String.format("%.1f MB", bytes / (1024.0 * 1024));
        } else {
            return String.format("%.2f GB", bytes / (1024.0 * 1024 * 1024));
        }
    }

    // ========== VideoListAdapter.OnVideoItemClickListener ==========

    @Override
    public void onVideoClick(VideoItem item) {
        if (isSelectionMode) {
            // 选择模式下,点击切换选择状态
            item.setSelected(!item.isSelected());
            adapter.notifyDataSetChanged();
            updateUI();
        } else {
            // 正常模式下,播放视频
            Logger.i(TAG, "Play video: " + item.getId());
            Intent intent = new Intent(this, VideoPlayerActivity.class);
            intent.putExtra(VideoPlayerActivity.EXTRA_VIDEO_PATH, item.getFilePath());
            intent.putExtra(VideoPlayerActivity.EXTRA_VIDEO_TITLE, item.getFormattedTime());
            startActivity(intent);
        }
    }

    @Override
    public void onVideoLongClick(VideoItem item) {
        // 长按进入选择模式
        if (!isSelectionMode) {
            enterSelectionMode();
            item.setSelected(true);
            adapter.notifyDataSetChanged();
            updateUI();
        }
    }

    // ========== 菜单操作 ==========

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_video_grid, menu);
        updateMenuVisibility(menu);
        return true;
    }

    @Override
    public boolean onPrepareOptionsMenu(Menu menu) {
        updateMenuVisibility(menu);
        return super.onPrepareOptionsMenu(menu);
    }

    private void updateMenuVisibility(Menu menu) {
        if (menu == null) return;

        MenuItem selectAllItem = menu.findItem(R.id.action_select_all);
        MenuItem deleteItem = menu.findItem(R.id.action_delete);
        MenuItem cancelItem = menu.findItem(R.id.action_cancel);

        if (isSelectionMode) {
            if (selectAllItem != null) selectAllItem.setVisible(true);
            if (deleteItem != null) deleteItem.setVisible(true);
            if (cancelItem != null) cancelItem.setVisible(true);
        } else {
            if (selectAllItem != null) selectAllItem.setVisible(false);
            if (deleteItem != null) deleteItem.setVisible(false);
            if (cancelItem != null) cancelItem.setVisible(false);
        }
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        int id = item.getItemId();

        if (id == android.R.id.home) {
            onBackPressed();
            return true;
        } else if (id == R.id.action_select_all) {
            selectAll();
            return true;
        } else if (id == R.id.action_delete) {
            deleteSelected();
            return true;
        } else if (id == R.id.action_cancel) {
            exitSelectionMode();
            return true;
        }

        return super.onOptionsItemSelected(item);
    }

    /**
     * 进入选择模式
     */
    private void enterSelectionMode() {
        isSelectionMode = true;
        adapter.setSelectionMode(true);
        invalidateOptionsMenu();
        Logger.i(TAG, "Enter selection mode");
    }

    /**
     * 退出选择模式
     */
    private void exitSelectionMode() {
        isSelectionMode = false;
        adapter.setSelectionMode(false);

        // 清除所有选择
        for (VideoItem item : videoList) {
            item.setSelected(false);
        }
        adapter.notifyDataSetChanged();

        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle("视频列表");
        }

        invalidateOptionsMenu();
        updateUI();
        Logger.i(TAG, "Exit selection mode");
    }

    /**
     * 全选
     */
    private void selectAll() {
        boolean allSelected = adapter.getSelectedCount() == videoList.size();

        for (VideoItem item : videoList) {
            item.setSelected(!allSelected);
        }

        adapter.notifyDataSetChanged();
        updateUI();

        String message = allSelected ? "取消全选" : "已全选";
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    /**
     * 删除选中的视频
     */
    private void deleteSelected() {
        int selectedCount = adapter.getSelectedCount();
        if (selectedCount == 0) {
            Toast.makeText(this, "请先选择要删除的视频", Toast.LENGTH_SHORT).show();
            return;
        }

        // 确认对话框
        new AlertDialog.Builder(this)
                .setTitle("删除视频")
                .setMessage("确定要删除选中的 " + selectedCount + " 个视频吗?")
                .setPositiveButton("删除", (dialog, which) -> performDelete())
                .setNegativeButton("取消", null)
                .show();
    }

    /**
     * 执行删除操作
     */
    private void performDelete() {
        List<VideoItem> toDelete = new ArrayList<>();

        for (VideoItem item : videoList) {
            if (item.isSelected()) {
                toDelete.add(item);
            }
        }

        int successCount = 0;
        for (VideoItem item : toDelete) {
            if (item.delete()) {
                successCount++;
                videoList.remove(item);
            } else {
                Logger.e(TAG, "Failed to delete: " + item.getFilePath());
            }
        }

        Toast.makeText(this, "已删除 " + successCount + " 个视频", Toast.LENGTH_SHORT).show();

        exitSelectionMode();
        updateUI();

        Logger.i(TAG, "Deleted " + successCount + " videos");
    }

    @Override
    public void onBackPressed() {
        if (isSelectionMode) {
            exitSelectionMode();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        // 从播放器返回时刷新列表
        loadVideoList();
    }
}
