package com.autoai.sentrymode.core.video.watermark;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.opengl.GLES20;
import android.opengl.GLUtils;

import com.autoai.sentrymode.utils.Logger;

import java.nio.FloatBuffer;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * 水印渲染器
 * <p>
 * 使用OpenGL ES在视频帧上渲染水印:
 * - 时间戳
 * - VIN码
 * - 自定义文本
 * <p>
 * 实现原理:
 * 1. 将水印文本渲染到Bitmap
 * 2. 将Bitmap上传为OpenGL纹理
 * 3. 在视频帧上叠加纹理 (Alpha混合)
 *
 * @author ICC Team
 * @version 1.0
 */
public class WatermarkRenderer {
    private static final String TAG = "WatermarkRenderer";

    // 顶点Shader (简单纹理映射)
    private static final String VERTEX_SHADER =
            "attribute vec4 aPosition;\n" +
            "attribute vec2 aTexCoord;\n" +
            "varying vec2 vTexCoord;\n" +
            "void main() {\n" +
            "    gl_Position = aPosition;\n" +
            "    vTexCoord = aTexCoord;\n" +
            "}\n";

    // 片段Shader (纹理采样)
    private static final String FRAGMENT_SHADER =
            "precision mediump float;\n" +
            "uniform sampler2D uTexture;\n" +
            "varying vec2 vTexCoord;\n" +
            "void main() {\n" +
            "    gl_FragColor = texture2D(uTexture, vTexCoord);\n" +
            "}\n";

    private final WatermarkConfig config;
    private final int videoWidth;
    private final int videoHeight;

    // OpenGL资源
    private int program;
    private int textureId;
    private FloatBuffer vertexBuffer;
    private FloatBuffer texCoordBuffer;
    private int positionHandle;
    private int texCoordHandle;
    private int textureHandle;

    // 水印Bitmap
    private Bitmap watermarkBitmap;
    private SimpleDateFormat dateFormat;

    // 是否已初始化
    private boolean initialized = false;

    /**
     * 构造函数
     *
     * @param config      水印配置
     * @param videoWidth  视频宽度
     * @param videoHeight 视频高度
     */
    public WatermarkRenderer(WatermarkConfig config, int videoWidth, int videoHeight) {
        this.config = config;
        this.videoWidth = videoWidth;
        this.videoHeight = videoHeight;

        if (config.isShowTimestamp()) {
            this.dateFormat = new SimpleDateFormat(config.getTimestampFormat(), Locale.getDefault());
        }
    }

    /**
     * 初始化OpenGL资源
     */
    public void initialize() {
        if (initialized) {
            Logger.w(TAG, "Already initialized");
            return;
        }

        Logger.i(TAG, "Initialize watermark renderer: " + videoWidth + "x" + videoHeight);

        // 1. 创建OpenGL程序
        program = GlUtil.createProgram(VERTEX_SHADER, FRAGMENT_SHADER);

        // 2. 获取Shader变量句柄
        positionHandle = GLES20.glGetAttribLocation(program, "aPosition");
        texCoordHandle = GLES20.glGetAttribLocation(program, "aTexCoord");
        textureHandle = GLES20.glGetUniformLocation(program, "uTexture");
        GlUtil.checkGlError("glGetLocation");

        // 3. 创建纹理
        textureId = GlUtil.createTexture();

        // 4. 创建水印Bitmap
        createWatermarkBitmap();

        // 5. 创建顶点和纹理坐标
        createBuffers();

        initialized = true;
        Logger.i(TAG, "Watermark renderer initialized");
    }

    /**
     * 渲染水印到当前帧
     *
     * @param timestamp 帧时间戳 (用于更新时间显示)
     */
    public void render(long timestamp) {
        if (!initialized) {
            Logger.w(TAG, "Not initialized, skip rendering");
            return;
        }

        // 更新水印内容 (如果显示时间戳)
        if (config.isShowTimestamp()) {
            updateWatermarkBitmap(timestamp);
        }

        // 启用Alpha混合 (支持半透明)
        GlUtil.enableBlend();

        // 使用程序
        GLES20.glUseProgram(program);
        GlUtil.checkGlError("glUseProgram");

        // 绑定纹理
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId);
        GLES20.glUniform1i(textureHandle, 0);
        GlUtil.checkGlError("glBindTexture");

        // 绘制水印
        GlUtil.drawArrays(program, vertexBuffer, texCoordBuffer,
                positionHandle, texCoordHandle);

        // 禁用混合
        GlUtil.disableBlend();
    }

    /**
     * 释放资源
     */
    public void release() {
        if (!initialized) {
            return;
        }

        Logger.i(TAG, "Release watermark renderer");

        if (textureId != 0) {
            GlUtil.deleteTexture(textureId);
            textureId = 0;
        }

        if (program != 0) {
            GlUtil.deleteProgram(program);
            program = 0;
        }

        if (watermarkBitmap != null && !watermarkBitmap.isRecycled()) {
            watermarkBitmap.recycle();
            watermarkBitmap = null;
        }

        initialized = false;
    }

    // ========== 内部方法 ==========

    /**
     * 创建水印Bitmap
     */
    private void createWatermarkBitmap() {
        // 生成水印文本行
        List<String> lines = generateWatermarkLines(System.currentTimeMillis());

        // 计算Bitmap尺寸
        Paint paint = createPaint();
        int maxWidth = calculateMaxWidth(lines, paint);
        int totalHeight = calculateTotalHeight(lines, paint);

        // 创建Bitmap
        watermarkBitmap = Bitmap.createBitmap(
                maxWidth + config.getPadding() * 2,
                totalHeight + config.getPadding() * 2,
                Bitmap.Config.ARGB_8888
        );

        // 绘制水印
        drawWatermarkToBitmap(watermarkBitmap, lines, paint);

        // 上传到OpenGL纹理
        uploadBitmapToTexture(watermarkBitmap);

        Logger.d(TAG, "Watermark bitmap created: " + watermarkBitmap.getWidth() +
                "x" + watermarkBitmap.getHeight());
    }

    /**
     * 更新水印Bitmap (时间戳)
     */
    private void updateWatermarkBitmap(long timestamp) {
        if (watermarkBitmap == null) {
            return;
        }

        // 生成新的文本行
        List<String> lines = generateWatermarkLines(timestamp);
        Paint paint = createPaint();

        // 清空并重绘
        watermarkBitmap.eraseColor(0x00000000); // 透明
        drawWatermarkToBitmap(watermarkBitmap, lines, paint);

        // 重新上传纹理
        uploadBitmapToTexture(watermarkBitmap);
    }

    /**
     * 生成水印文本行
     */
    private List<String> generateWatermarkLines(long timestamp) {
        List<String> lines = new ArrayList<>();

        // 时间戳
        if (config.isShowTimestamp()) {
            String timeStr = dateFormat.format(new Date(timestamp));
            lines.add(timeStr);
        }

        // VIN码
        if (config.isShowVin() && !config.getVin().isEmpty()) {
            lines.add("VIN: " + config.getVin());
        }

        // 自定义文本
        if (!config.getCustomText().isEmpty()) {
            lines.add(config.getCustomText());
        }

        return lines;
    }

    /**
     * 创建Paint
     */
    private Paint createPaint() {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setTextSize(config.getTextSize());
        paint.setColor(config.getTextColor());
        paint.setStyle(Paint.Style.FILL);
        return paint;
    }

    /**
     * 计算最大宽度
     */
    private int calculateMaxWidth(List<String> lines, Paint paint) {
        int maxWidth = 0;
        for (String line : lines) {
            int width = (int) paint.measureText(line);
            if (width > maxWidth) {
                maxWidth = width;
            }
        }
        return maxWidth;
    }

    /**
     * 计算总高度
     */
    private int calculateTotalHeight(List<String> lines, Paint paint) {
        Paint.FontMetrics fm = paint.getFontMetrics();
        int lineHeight = (int) (fm.descent - fm.ascent);
        return lineHeight * lines.size() + config.getLineSpacing() * (lines.size() - 1);
    }

    /**
     * 绘制水印到Bitmap
     */
    private void drawWatermarkToBitmap(Bitmap bitmap, List<String> lines, Paint paint) {
        Canvas canvas = new Canvas(bitmap);

        // 绘制背景
        Paint bgPaint = new Paint();
        bgPaint.setColor(config.getBackgroundColor());
        bgPaint.setStyle(Paint.Style.FILL);
        canvas.drawRect(0, 0, bitmap.getWidth(), bitmap.getHeight(), bgPaint);

        // 绘制文本
        Paint.FontMetrics fm = paint.getFontMetrics();
        int lineHeight = (int) (fm.descent - fm.ascent);
        int y = config.getPadding() - (int) fm.ascent;

        for (String line : lines) {
            canvas.drawText(line, config.getPadding(), y, paint);
            y += lineHeight + config.getLineSpacing();
        }
    }

    /**
     * 上传Bitmap到OpenGL纹理
     */
    private void uploadBitmapToTexture(Bitmap bitmap) {
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId);
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0);
        GlUtil.checkGlError("texImage2D");
    }

    /**
     * 创建顶点和纹理坐标Buffer
     */
    private void createBuffers() {
        // 计算水印在视频中的位置和大小
        int watermarkWidth = watermarkBitmap.getWidth();
        int watermarkHeight = watermarkBitmap.getHeight();

        // 归一化坐标 (0-1)
        float normalizedWidth = (float) watermarkWidth / videoWidth;
        float normalizedHeight = (float) watermarkHeight / videoHeight;

        // 计算水印位置 (根据配置)
        float left, top, right, bottom;
        int margin = config.getMargin();
        float normalizedMarginX = (float) margin / videoWidth;
        float normalizedMarginY = (float) margin / videoHeight;

        switch (config.getPosition()) {
            case TOP_LEFT:
                left = -1.0f + normalizedMarginX * 2;
                top = 1.0f - normalizedMarginY * 2;
                break;
            case TOP_RIGHT:
                right = 1.0f - normalizedMarginX * 2;
                left = right - normalizedWidth * 2;
                top = 1.0f - normalizedMarginY * 2;
                break;
            case BOTTOM_LEFT:
                left = -1.0f + normalizedMarginX * 2;
                bottom = -1.0f + normalizedMarginY * 2;
                top = bottom + normalizedHeight * 2;
                break;
            case BOTTOM_RIGHT:
            default:
                right = 1.0f - normalizedMarginX * 2;
                left = right - normalizedWidth * 2;
                bottom = -1.0f + normalizedMarginY * 2;
                top = bottom + normalizedHeight * 2;
                break;
        }

        right = left + normalizedWidth * 2;
        bottom = top - normalizedHeight * 2;

        // 顶点坐标 (OpenGL坐标系: -1 到 1)
        float[] vertices = {
                left, bottom,   // 左下
                right, bottom,  // 右下
                left, top,      // 左上
                right, top      // 右上
        };

        // 纹理坐标 (标准纹理坐标: 0 到 1)
        float[] texCoords = {
                0.0f, 1.0f,  // 左下
                1.0f, 1.0f,  // 右下
                0.0f, 0.0f,  // 左上
                1.0f, 0.0f   // 右上
        };

        vertexBuffer = GlUtil.createFloatBuffer(vertices);
        texCoordBuffer = GlUtil.createFloatBuffer(texCoords);

        Logger.d(TAG, "Watermark position: " + config.getPosition() +
                ", left=" + left + ", top=" + top +
                ", right=" + right + ", bottom=" + bottom);
    }
}
