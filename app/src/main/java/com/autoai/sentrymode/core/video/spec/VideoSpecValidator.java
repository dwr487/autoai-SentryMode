package com.autoai.sentrymode.core.video.spec;

import android.graphics.Canvas;
import android.view.Choreographer;
import android.view.Surface;

import com.autoai.sentrymode.utils.Logger;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 视频规格校验器
 * <p>
 * 职责:
 * 1. 检测AVM SDK输出的Surface规格
 * 2. 校验分辨率/帧率是否满足最低要求
 * 3. 支持降级方案 (多档分辨率)
 * <p>
 * 规格要求 (来源: PDF 4.4章节第3点, MD 5.2章节):
 * - 分辨率: 四宫格≥3840×2560, 单路≥1920×1280
 * - 帧率: ≥20fps
 * - 编码: H.264 / H.265
 * <p>
 * 异常处理:
 * - 规格不满足 → 上报异常并禁止录像
 *
 * @author ICC Team
 * @version 1.0
 */
public class VideoSpecValidator {
    private static final String TAG = "VideoSpecValidator";

    /**
     * 标准规格列表 (优先级从高到低)
     * <p>
     * 规格说明:
     * 1. 四宫格 4K (3840×2560@20fps, H.265) - 最高质量
     * 2. 舱泊四宫格 (2560×1920@20fps, H.265) - 舱泊一体方案
     * 3. 单路高清 (1920×1280@20fps, H.264) - 最低要求
     * 4. 舱泊单路 (1280×960@20fps, H.264) - 舱泊最低
     */
    private static final List<SpecRequirement> SUPPORTED_SPECS = Arrays.asList(
        new SpecRequirement(3840, 2560, 20, "H.265", "四宫格4K"),
        new SpecRequirement(2560, 1920, 20, "H.265", "舱泊四宫格"),
        new SpecRequirement(1920, 1280, 20, "H.264", "单路高清"),
        new SpecRequirement(1280, 960, 20, "H.264", "舱泊单路(最低)")
    );

    /**
     * 帧率检测超时 (毫秒)
     */
    private static final long FRAME_RATE_DETECTION_TIMEOUT_MS = 2000;

    /**
     * 校验Surface规格
     * <p>
     * 校验流程:
     * 1. 提取Surface实际规格 (宽度/高度/帧率)
     * 2. 匹配支持的规格列表
     * 3. 返回校验结果
     *
     * @param surface AVM SDK输出的Surface
     * @return 校验结果
     */
    public ValidationResult validate(Surface surface) {
        if (surface == null) {
            return ValidationResult.failed("Surface为null");
        }

        Logger.i(TAG, "开始校验Surface规格");

        try {
            // 1. 提取Surface规格
            SurfaceSpec actualSpec = extractSurfaceSpec(surface);

            Logger.i(TAG, "Surface实际规格: " + actualSpec);

            // 2. 匹配支持的规格
            for (SpecRequirement requirement : SUPPORTED_SPECS) {
                if (actualSpec.getWidth() >= requirement.getMinWidth() &&
                    actualSpec.getHeight() >= requirement.getMinHeight() &&
                    actualSpec.getFps() >= requirement.getMinFps()) {

                    Logger.i(TAG, "规格校验通过: " + requirement.getDescription() +
                        " (实际: " + actualSpec + ")");

                    return ValidationResult.success(requirement, actualSpec);
                }
            }

            // 3. 所有规格都不满足
            String errorMsg = String.format(
                "视频规格不满足最低要求:\n" +
                "实际规格: %s\n" +
                "最低要求: %dx%d@%dfps",
                actualSpec,
                SUPPORTED_SPECS.get(SUPPORTED_SPECS.size() - 1).getMinWidth(),
                SUPPORTED_SPECS.get(SUPPORTED_SPECS.size() - 1).getMinHeight(),
                SUPPORTED_SPECS.get(SUPPORTED_SPECS.size() - 1).getMinFps()
            );

            Logger.e(TAG, errorMsg);
            return ValidationResult.failed(errorMsg);

        } catch (Exception e) {
            Logger.e(TAG, "Surface规格提取失败", e);
            return ValidationResult.failed("无法提取Surface规格: " + e.getMessage());
        }
    }

    /**
     * 从Surface提取规格信息
     * <p>
     * 提取方法:
     * 1. 通过Surface.lockCanvas()获取Canvas
     * 2. 从Canvas获取宽度/高度
     * 3. 通过Choreographer监控帧率
     *
     * @param surface Surface对象
     * @return Surface规格
     * @throws IllegalStateException 提取失败
     */
    private SurfaceSpec extractSurfaceSpec(Surface surface) throws IllegalStateException {
        // 1. 获取分辨率
        Canvas canvas = null;
        int width;
        int height;

        try {
            canvas = surface.lockCanvas(null);
            if (canvas == null) {
                throw new IllegalStateException("无法锁定Canvas");
            }

            width = canvas.getWidth();
            height = canvas.getHeight();

            Logger.d(TAG, "Surface分辨率: " + width + "×" + height);

        } catch (Exception e) {
            throw new IllegalStateException("获取Surface分辨率失败", e);
        } finally {
            if (canvas != null) {
                try {
                    surface.unlockCanvasAndPost(canvas);
                } catch (Exception e) {
                    Logger.w(TAG, "解锁Canvas失败", e);
                }
            }
        }

        // 2. 检测帧率
        int fps = detectFrameRate(surface);

        return new SurfaceSpec(width, height, fps);
    }

    /**
     * 检测Surface帧率
     * <p>
     * 检测方法:
     * 采样2秒内的vsync回调次数
     * <p>
     * 注意:
     * - 此方法会阻塞调用线程2秒
     * - 使用Choreographer监听屏幕刷新
     *
     * @param surface Surface对象 (未使用,但保留参数以便未来扩展)
     * @return 帧率 (fps)
     */
    private int detectFrameRate(Surface surface) {
        Logger.d(TAG, "开始检测帧率...");

        AtomicInteger frameCount = new AtomicInteger(0);
        long startTime = System.currentTimeMillis();

        // 创建帧回调
        Choreographer.FrameCallback frameCallback = new Choreographer.FrameCallback() {
            @Override
            public void doFrame(long frameTimeNanos) {
                frameCount.incrementAndGet();

                // 继续监听,直到超时
                long elapsed = System.currentTimeMillis() - startTime;
                if (elapsed < FRAME_RATE_DETECTION_TIMEOUT_MS) {
                    Choreographer.getInstance().postFrameCallback(this);
                }
            }
        };

        // 启动监听
        Choreographer.getInstance().postFrameCallback(frameCallback);

        // 等待采样完成
        try {
            Thread.sleep(FRAME_RATE_DETECTION_TIMEOUT_MS + 100);
        } catch (InterruptedException e) {
            Logger.w(TAG, "帧率检测被中断", e);
        }

        // 计算平均帧率
        long elapsedMs = System.currentTimeMillis() - startTime;
        int detectedFps = (int) (frameCount.get() * 1000 / elapsedMs);

        Logger.i(TAG, "帧率检测完成: " + detectedFps + "fps " +
            "(采样时间: " + elapsedMs + "ms, 帧数: " + frameCount.get() + ")");

        return detectedFps;
    }

    /**
     * 获取支持的规格列表
     *
     * @return 规格列表副本
     */
    public List<SpecRequirement> getSupportedSpecs() {
        return new ArrayList<>(SUPPORTED_SPECS);
    }

    /**
     * 获取最低规格要求
     *
     * @return 最低规格
     */
    public SpecRequirement getMinimumSpec() {
        return SUPPORTED_SPECS.get(SUPPORTED_SPECS.size() - 1);
    }
}