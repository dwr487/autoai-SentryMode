package com.autoai.sentrymode.core.video.desensitization;

import android.graphics.Bitmap;
import android.graphics.SurfaceTexture;
import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLSurface;
import android.opengl.GLES20;
import android.view.Surface;

import com.autoai.sentrymode.utils.Logger;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * OutputSurface - 解码器输出Surface包装
 * <p>
 * 用于OpenGL ES加速视频解码:
 * 1. 创建离屏EGL上下文和SurfaceTexture
 * 2. 接收MediaCodec解码输出到纹理
 * 3. 提供读取纹理内容为Bitmap的能力
 * <p>
 * 使用场景: 高性能视频处理,利用GPU加速
 * <p>
 * 基于Android官方Grafika示例
 *
 * @author ICC Team
 * @version 1.0
 */
public class OutputSurface implements SurfaceTexture.OnFrameAvailableListener {
    private static final String TAG = "OutputSurface";

    private static final int EGL_OPENGL_ES2_BIT = 4;

    private EGLDisplay eglDisplay = EGL14.EGL_NO_DISPLAY;
    private EGLContext eglContext = EGL14.EGL_NO_CONTEXT;
    private EGLSurface eglSurface = EGL14.EGL_NO_SURFACE;

    private SurfaceTexture surfaceTexture;
    private Surface surface;

    private final Object frameSyncObject = new Object();
    private boolean frameAvailable = false;

    private int textureId;
    private int width;
    private int height;

    /**
     * 构造函数
     *
     * @param width  视频宽度
     * @param height 视频高度
     */
    public OutputSurface(int width, int height) {
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("Invalid size: " + width + "x" + height);
        }
        this.width = width;
        this.height = height;

        eglSetup();
        makeCurrent();
        setup();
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
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
                EGL14.EGL_NONE
        };

        EGLConfig[] configs = new EGLConfig[1];
        int[] numConfigs = new int[1];
        if (!EGL14.eglChooseConfig(eglDisplay, attribList, 0, configs, 0, configs.length,
                numConfigs, 0)) {
            throw new RuntimeException("Unable to find RGB888 EGL config");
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

        // 4. 创建离屏Surface (PBuffer)
        int[] surfaceAttribs = {
                EGL14.EGL_WIDTH, width,
                EGL14.EGL_HEIGHT, height,
                EGL14.EGL_NONE
        };
        eglSurface = EGL14.eglCreatePbufferSurface(eglDisplay, configs[0], surfaceAttribs, 0);
        checkEglError("eglCreatePbufferSurface");
        if (eglSurface == null) {
            throw new RuntimeException("surface was null");
        }

        Logger.i(TAG, "OutputSurface created: " + width + "x" + height);
    }

    /**
     * 初始化OpenGL纹理和SurfaceTexture
     */
    private void setup() {
        // 创建外部纹理
        int[] textures = new int[1];
        GLES20.glGenTextures(1, textures, 0);
        checkGlError("glGenTextures");

        textureId = textures[0];
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId);
        checkGlError("glBindTexture");

        // 设置纹理参数
        GLES20.glTexParameterf(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER,
                GLES20.GL_NEAREST);
        GLES20.glTexParameterf(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER,
                GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S,
                GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T,
                GLES20.GL_CLAMP_TO_EDGE);
        checkGlError("glTexParameter");

        // 创建SurfaceTexture
        surfaceTexture = new SurfaceTexture(textureId);
        surfaceTexture.setOnFrameAvailableListener(this);

        surface = new Surface(surfaceTexture);

        Logger.i(TAG, "OpenGL setup complete, textureId=" + textureId);
    }

    /**
     * 切换到当前Surface进行渲染
     */
    private void makeCurrent() {
        if (!EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) {
            throw new RuntimeException("eglMakeCurrent failed");
        }
    }

    /**
     * 获取Surface (传给MediaCodec)
     */
    public Surface getSurface() {
        return surface;
    }

    /**
     * 等待新帧可用
     *
     * @param timeoutMs 超时时间 (毫秒)
     * @return true=有新帧, false=超时
     */
    public boolean awaitNewImage(long timeoutMs) {
        synchronized (frameSyncObject) {
            while (!frameAvailable) {
                try {
                    frameSyncObject.wait(timeoutMs);
                    if (!frameAvailable) {
                        return false; // 超时
                    }
                } catch (InterruptedException e) {
                    return false;
                }
            }
            frameAvailable = false;
        }
        return true;
    }

    /**
     * 更新纹理内容
     */
    public void updateTexImage() {
        makeCurrent();
        surfaceTexture.updateTexImage();
    }

    /**
     * 读取纹理内容为Bitmap
     * <p>
     * 注意: 此方法较慢,建议优化为GPU处理
     */
    public Bitmap readBitmap() {
        makeCurrent();

        // 创建缓冲区读取像素
        ByteBuffer buffer = ByteBuffer.allocateDirect(width * height * 4);
        buffer.order(ByteOrder.LITTLE_ENDIAN);

        GLES20.glReadPixels(0, 0, width, height, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, buffer);
        checkGlError("glReadPixels");

        buffer.rewind();

        // 创建Bitmap
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        bitmap.copyPixelsFromBuffer(buffer);

        return bitmap;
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

        if (surface != null) {
            surface.release();
        }

        if (surfaceTexture != null) {
            surfaceTexture.release();
        }

        eglDisplay = EGL14.EGL_NO_DISPLAY;
        eglContext = EGL14.EGL_NO_CONTEXT;
        eglSurface = EGL14.EGL_NO_SURFACE;

        Logger.i(TAG, "OutputSurface released");
    }

    @Override
    public void onFrameAvailable(SurfaceTexture surfaceTexture) {
        synchronized (frameSyncObject) {
            if (frameAvailable) {
                Logger.w(TAG, "Frame already available, dropping frame");
            }
            frameAvailable = true;
            frameSyncObject.notifyAll();
        }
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

    /**
     * 检查OpenGL错误
     */
    private void checkGlError(String msg) {
        int error = GLES20.glGetError();
        if (error != GLES20.GL_NO_ERROR) {
            throw new RuntimeException(msg + ": OpenGL error: 0x" + Integer.toHexString(error));
        }
    }
}
