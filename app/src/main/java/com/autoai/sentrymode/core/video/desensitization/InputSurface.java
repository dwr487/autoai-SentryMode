package com.autoai.sentrymode.core.video.desensitization;

import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLExt;
import android.opengl.EGLSurface;
import android.view.Surface;

import com.autoai.sentrymode.utils.Logger;

/**
 * InputSurface - 编码器输入Surface包装
 * <p>
 * 用于OpenGL ES加速视频编码:
 * 1. 创建EGL上下文绑定到MediaCodec的输入Surface
 * 2. 提供makeCurrent()切换到此Surface进行渲染
 * 3. 提供swapBuffers()提交渲染结果到编码器
 * <p>
 * 使用场景: 高性能视频处理,避免CPU Bitmap转换
 * <p>
 * 基于Android官方Grafika示例
 *
 * @author ICC Team
 * @version 1.0
 */
public class InputSurface {
    private static final String TAG = "InputSurface";

    private static final int EGL_RECORDABLE_ANDROID = 0x3142;
    private static final int EGL_OPENGL_ES2_BIT = 4;

    private EGLDisplay eglDisplay = EGL14.EGL_NO_DISPLAY;
    private EGLContext eglContext = EGL14.EGL_NO_CONTEXT;
    private EGLSurface eglSurface = EGL14.EGL_NO_SURFACE;

    private final Surface surface;

    /**
     * 构造函数
     *
     * @param surface MediaCodec创建的输入Surface
     */
    public InputSurface(Surface surface) {
        if (surface == null) {
            throw new IllegalArgumentException("Surface cannot be null");
        }
        this.surface = surface;
        eglSetup();
    }

    /**
     * 初始化EGL环境
     */
    private void eglSetup() {
        // 1. 获取默认显示设备
        eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
        if (eglDisplay == EGL14.EGL_NO_DISPLAY) {
            throw new RuntimeException("Unable to get EGL14 display");
        }

        int[] version = new int[2];
        if (!EGL14.eglInitialize(eglDisplay, version, 0, version, 1)) {
            eglDisplay = null;
            throw new RuntimeException("Unable to initialize EGL14");
        }

        // 2. 配置EGL
        int[] attribList = {
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_RENDERABLE_TYPE, EGL_OPENGL_ES2_BIT,
                EGL_RECORDABLE_ANDROID, 1, // 支持录制
                EGL14.EGL_NONE
        };

        EGLConfig[] configs = new EGLConfig[1];
        int[] numConfigs = new int[1];
        if (!EGL14.eglChooseConfig(eglDisplay, attribList, 0, configs, 0, configs.length,
                numConfigs, 0)) {
            throw new RuntimeException("Unable to find RGB888+recordable ES2 EGL config");
        }

        // 3. 创建EGL上下文
        int[] attrib_list = {
                EGL14.EGL_CONTEXT_CLIENT_VERSION, 2,
                EGL14.EGL_NONE
        };
        eglContext = EGL14.eglCreateContext(eglDisplay, configs[0], EGL14.EGL_NO_CONTEXT,
                attrib_list, 0);
        checkEglError("eglCreateContext");
        if (eglContext == null) {
            throw new RuntimeException("null context");
        }

        // 4. 创建窗口Surface
        int[] surfaceAttribs = {
                EGL14.EGL_NONE
        };
        eglSurface = EGL14.eglCreateWindowSurface(eglDisplay, configs[0], surface,
                surfaceAttribs, 0);
        checkEglError("eglCreateWindowSurface");
        if (eglSurface == null) {
            throw new RuntimeException("surface was null");
        }

        Logger.i(TAG, "InputSurface created successfully");
    }

    /**
     * 切换到当前Surface进行渲染
     */
    public void makeCurrent() {
        if (!EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) {
            throw new RuntimeException("eglMakeCurrent failed");
        }
    }

    /**
     * 提交渲染结果到编码器
     *
     * @return true=成功, false=失败
     */
    public boolean swapBuffers() {
        return EGL14.eglSwapBuffers(eglDisplay, eglSurface);
    }

    /**
     * 设置时间戳 (纳秒)
     * <p>
     * 必须在swapBuffers()之前调用
     *
     * @param nsecs 时间戳 (纳秒)
     */
    public void setPresentationTime(long nsecs) {
        EGLExt.eglPresentationTimeANDROID(eglDisplay, eglSurface, nsecs);
        checkEglError("eglPresentationTimeANDROID");
    }

    /**
     * 释放资源
     */
    public void release() {
        if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
            EGL14.eglDestroySurface(eglDisplay, eglSurface);
            EGL14.eglDestroyContext(eglDisplay, eglContext);
            EGL14.eglReleaseThread();
            EGL14.eglTerminate(eglDisplay);
        }

        surface.release();

        eglDisplay = EGL14.EGL_NO_DISPLAY;
        eglContext = EGL14.EGL_NO_CONTEXT;
        eglSurface = EGL14.EGL_NO_SURFACE;

        Logger.i(TAG, "InputSurface released");
    }

    /**
     * 检查EGL错误
     */
    private void checkEglError(String msg) {
        int error = EGL14.eglGetError();
        if (error != EGL14.EGL_SUCCESS) {
            throw new RuntimeException(msg + ": EGL error: 0x" + Integer.toHexString(error));
        }
    }
}
