package com.autoai.sentrymode.ui.widget;

import android.content.Context;
import android.graphics.Color;
import android.opengl.GLSurfaceView;
import android.util.AttributeSet;

import com.autoai.sentrymode.core.video.watermark.GlUtil;
import com.autoai.sentrymode.core.video.watermark.WatermarkConfig;
import com.autoai.sentrymode.core.video.watermark.WatermarkRenderer;
import com.autoai.sentrymode.utils.Logger;

import java.nio.FloatBuffer;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/**
 * 水印测试视图
 * <p>
 * 使用GLSurfaceView渲染测试水印效果
 *
 * @author ICC Team
 * @version 1.0
 */
public class WatermarkTestView extends GLSurfaceView {
    private static final String TAG = "WatermarkTestView";

    private final WatermarkTestRenderer renderer;

    /**
     * 构造函数 (用于代码创建)
     */
    public WatermarkTestView(Context context) {
        this(context, null);
    }

    /**
     * 构造函数 (用于XML布局inflate)
     */
    public WatermarkTestView(Context context, AttributeSet attrs) {
        super(context, attrs);

        // 设置OpenGL ES 2.0
        setEGLContextClientVersion(2);

        // 创建渲染器
        renderer = new WatermarkTestRenderer(context);
        setRenderer(renderer);

        // 设置渲染模式 (按需渲染,节省电量)
        setRenderMode(GLSurfaceView.RENDERMODE_CONTINUOUSLY);

        Logger.i(TAG, "WatermarkTestView created");
    }

    /**
     * 更新水印配置
     */
    public void updateWatermarkConfig(WatermarkConfig config) {
        queueEvent(() -> renderer.updateConfig(config));
    }

    /**
     * 清理资源
     */
    public void cleanup() {
        queueEvent(() -> renderer.cleanup());
    }

    /**
     * 水印测试渲染器
     */
    private static class WatermarkTestRenderer implements GLSurfaceView.Renderer {
        private static final String TAG = "WatermarkTestRenderer";

        // 背景渲染Shader
        private static final String BG_VERTEX_SHADER =
                "attribute vec4 aPosition;\n" +
                "void main() {\n" +
                "    gl_Position = aPosition;\n" +
                "}\n";

        private static final String BG_FRAGMENT_SHADER =
                "precision mediump float;\n" +
                "uniform vec3 uColor;\n" +
                "void main() {\n" +
                "    gl_FragColor = vec4(uColor, 1.0);\n" +
                "}\n";

        private final Context context;
        private WatermarkRenderer watermarkRenderer;
        private WatermarkConfig watermarkConfig;

        // 背景渲染
        private int bgProgram;
        private FloatBuffer bgVertexBuffer;
        private int bgPositionHandle;
        private int bgColorHandle;

        private int surfaceWidth;
        private int surfaceHeight;

        // 背景色动画
        private java.util.Random random;
        private float baseColorR = 0.2f;
        private float baseColorG = 0.2f;
        private float baseColorB = 0.25f;
        private long lastColorChangeTime = 0;
        private static final long COLOR_CHANGE_INTERVAL = 3000; // 3秒变化一次

        public WatermarkTestRenderer(Context context) {
            this.context = context;
            this.random = new java.util.Random();

            // 创建默认水印配置
            this.watermarkConfig = new WatermarkConfig.Builder()
                    .showTimestamp(true)
                    .timestampFormat("yyyy-MM-dd HH:mm:ss")
                    .showVin(true)
                    .vin("LSVNU61E8KN123456")
                    .customText("Sentry Mode Test")
                    .position(WatermarkConfig.Position.TOP_LEFT)
                    .textSize(24)
                    .textColor(Color.WHITE)
                    .backgroundColor(0x80000000)  // 50%透明黑色
                    .margin(16)
                    .build();
        }

        @Override
        public void onSurfaceCreated(GL10 gl, EGLConfig config) {
            Logger.i(TAG, "onSurfaceCreated");

            // 初始化背景渲染
            initBackgroundRenderer();
        }

        @Override
        public void onSurfaceChanged(GL10 gl, int width, int height) {
            Logger.i(TAG, "onSurfaceChanged: " + width + "x" + height);

            this.surfaceWidth = width;
            this.surfaceHeight = height;

            // 设置视口
            GlUtil.setViewport(width, height);

            // 初始化水印渲染器
            if (watermarkRenderer != null) {
                watermarkRenderer.release();
            }
            watermarkRenderer = new WatermarkRenderer(watermarkConfig, width, height);
            watermarkRenderer.initialize();
        }

        @Override
        public void onDrawFrame(GL10 gl) {
            // 1. 清空背景 (深灰色,模拟视频画面)
            GlUtil.clearColor(0.2f, 0.2f, 0.2f, 1.0f);

            // 2. 绘制模拟视频画面 (渐变背景)
            drawBackground();

            // 3. 渲染水印
            if (watermarkRenderer != null) {
                watermarkRenderer.render(System.currentTimeMillis());
            }
        }

        /**
         * 初始化背景渲染器
         */
        private void initBackgroundRenderer() {
            // 创建OpenGL程序
            bgProgram = GlUtil.createProgram(BG_VERTEX_SHADER, BG_FRAGMENT_SHADER);

            // 获取句柄
            bgPositionHandle = android.opengl.GLES20.glGetAttribLocation(bgProgram, "aPosition");
            bgColorHandle = android.opengl.GLES20.glGetUniformLocation(bgProgram, "uColor");

            // 创建全屏矩形顶点
            bgVertexBuffer = GlUtil.createFullScreenVertexBuffer();

            Logger.d(TAG, "Background renderer initialized");
        }

        /**
         * 绘制背景 (模拟视频画面 - 随机颜色变化)
         */
        private void drawBackground() {
            // 定期更新背景色 (模拟视频场景变化)
            long currentTime = System.currentTimeMillis();
            if (currentTime - lastColorChangeTime > COLOR_CHANGE_INTERVAL) {
                updateBackgroundColor();
                lastColorChangeTime = currentTime;
            }

            // 使用程序
            android.opengl.GLES20.glUseProgram(bgProgram);

            // 设置颜色 (带随机变化的深色系)
            android.opengl.GLES20.glUniform3f(bgColorHandle, baseColorR, baseColorG, baseColorB);

            // 设置顶点坐标
            android.opengl.GLES20.glEnableVertexAttribArray(bgPositionHandle);
            android.opengl.GLES20.glVertexAttribPointer(bgPositionHandle, 2,
                    android.opengl.GLES20.GL_FLOAT, false, 0, bgVertexBuffer);

            // 绘制
            android.opengl.GLES20.glDrawArrays(android.opengl.GLES20.GL_TRIANGLE_STRIP, 0, 4);

            // 清理
            android.opengl.GLES20.glDisableVertexAttribArray(bgPositionHandle);
        }

        /**
         * 更新背景色 (模拟真实视频场景的颜色变化)
         */
        private void updateBackgroundColor() {
            // 生成随机的深色系颜色 (0.1 - 0.4 范围,模拟夜间/车库等场景)
            baseColorR = 0.1f + random.nextFloat() * 0.3f;  // R: 0.1-0.4
            baseColorG = 0.1f + random.nextFloat() * 0.3f;  // G: 0.1-0.4
            baseColorB = 0.15f + random.nextFloat() * 0.3f; // B: 0.15-0.45 (略微偏蓝,模拟夜间)

            /*Logger.d(TAG, String.format(java.util.Locale.US,
                    "Background color changed: R=%.2f G=%.2f B=%.2f",
                    baseColorR, baseColorG, baseColorB));*/
        }

        /**
         * 更新水印配置
         */
        public void updateConfig(WatermarkConfig config) {
            Logger.i(TAG, "Update watermark config: " + config);

            this.watermarkConfig = config;

            // 重新创建水印渲染器
            if (watermarkRenderer != null) {
                watermarkRenderer.release();
            }

            if (surfaceWidth > 0 && surfaceHeight > 0) {
                watermarkRenderer = new WatermarkRenderer(config, surfaceWidth, surfaceHeight);
                watermarkRenderer.initialize();
            }
        }

        /**
         * 清理资源
         */
        public void cleanup() {
            Logger.i(TAG, "Cleanup");

            if (watermarkRenderer != null) {
                watermarkRenderer.release();
                watermarkRenderer = null;
            }

            if (bgProgram != 0) {
                GlUtil.deleteProgram(bgProgram);
                bgProgram = 0;
            }
        }
    }
}
