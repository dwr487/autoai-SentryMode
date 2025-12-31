package com.autoai.sentrymode.core.video.watermark;

import android.opengl.GLES11Ext;
import android.opengl.GLES20;
import android.opengl.GLUtils;

import com.autoai.sentrymode.utils.Logger;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

/**
 * OpenGL ES 工具类
 * <p>
 * 提供OpenGL常用功能:
 * - Shader编译与链接
 * - 纹理创建与绑定
 * - Buffer创建
 * - 错误检查
 *
 * @author ICC Team
 * @version 1.0
 */
public class GlUtil {
    private static final String TAG = "GlUtil";

    /**
     * 检查OpenGL错误
     *
     * @param operation 操作名称
     */
    public static void checkGlError(String operation) {
        int error = GLES20.glGetError();
        if (error != GLES20.GL_NO_ERROR) {
            String msg = operation + ": glError 0x" + Integer.toHexString(error);
            Logger.e(TAG, msg);
            throw new RuntimeException(msg);
        }
    }

    /**
     * 创建OpenGL纹理
     *
     * @return 纹理ID
     */
    public static int createTexture() {
        int[] textures = new int[1];
        GLES20.glGenTextures(1, textures, 0);
        checkGlError("glGenTextures");

        int textureId = textures[0];
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId);
        checkGlError("glBindTexture");

        // 设置纹理参数
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER,
                GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER,
                GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S,
                GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T,
                GLES20.GL_CLAMP_TO_EDGE);
        checkGlError("glTexParameter");

        return textureId;
    }

    /**
     * 创建外部纹理 (用于SurfaceTexture)
     *
     * @return 纹理ID
     */
    public static int createOESTexture() {
        int[] textures = new int[1];
        GLES20.glGenTextures(1, textures, 0);
        checkGlError("glGenTextures");

        int textureId = textures[0];
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId);
        checkGlError("glBindTexture");

        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
                GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
                GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
                GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
                GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
        checkGlError("glTexParameter");

        return textureId;
    }

    /**
     * 删除纹理
     *
     * @param textureId 纹理ID
     */
    public static void deleteTexture(int textureId) {
        GLES20.glDeleteTextures(1, new int[]{textureId}, 0);
        checkGlError("glDeleteTextures");
    }

    /**
     * 编译Shader
     *
     * @param shaderType Shader类型 (VERTEX_SHADER/FRAGMENT_SHADER)
     * @param source     Shader源码
     * @return Shader ID
     */
    public static int compileShader(int shaderType, String source) {
        int shader = GLES20.glCreateShader(shaderType);
        checkGlError("glCreateShader type=" + shaderType);

        GLES20.glShaderSource(shader, source);
        GLES20.glCompileShader(shader);

        int[] compiled = new int[1];
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compiled, 0);
        if (compiled[0] == 0) {
            String info = GLES20.glGetShaderInfoLog(shader);
            GLES20.glDeleteShader(shader);
            throw new RuntimeException("Could not compile shader " + shaderType + ": " + info);
        }

        return shader;
    }

    /**
     * 创建OpenGL程序
     *
     * @param vertexSource   顶点Shader源码
     * @param fragmentSource 片段Shader源码
     * @return 程序ID
     */
    public static int createProgram(String vertexSource, String fragmentSource) {
        int vertexShader = compileShader(GLES20.GL_VERTEX_SHADER, vertexSource);
        int fragmentShader = compileShader(GLES20.GL_FRAGMENT_SHADER, fragmentSource);

        int program = GLES20.glCreateProgram();
        checkGlError("glCreateProgram");

        GLES20.glAttachShader(program, vertexShader);
        checkGlError("glAttachShader");
        GLES20.glAttachShader(program, fragmentShader);
        checkGlError("glAttachShader");

        GLES20.glLinkProgram(program);
        int[] linkStatus = new int[1];
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, linkStatus, 0);
        if (linkStatus[0] != GLES20.GL_TRUE) {
            String info = GLES20.glGetProgramInfoLog(program);
            GLES20.glDeleteProgram(program);
            throw new RuntimeException("Could not link program: " + info);
        }

        // 删除Shader (程序已链接)
        GLES20.glDeleteShader(vertexShader);
        GLES20.glDeleteShader(fragmentShader);

        return program;
    }

    /**
     * 删除程序
     *
     * @param program 程序ID
     */
    public static void deleteProgram(int program) {
        GLES20.glDeleteProgram(program);
        checkGlError("glDeleteProgram");
    }

    /**
     * 创建FloatBuffer
     *
     * @param coords 坐标数组
     * @return FloatBuffer
     */
    public static FloatBuffer createFloatBuffer(float[] coords) {
        ByteBuffer bb = ByteBuffer.allocateDirect(coords.length * 4);
        bb.order(ByteOrder.nativeOrder());
        FloatBuffer buffer = bb.asFloatBuffer();
        buffer.put(coords);
        buffer.position(0);
        return buffer;
    }

    /**
     * 创建顶点坐标Buffer (全屏矩形)
     *
     * @return 顶点坐标 (-1 到 1)
     */
    public static FloatBuffer createFullScreenVertexBuffer() {
        float[] coords = {
                -1.0f, -1.0f,  // 左下
                1.0f, -1.0f,   // 右下
                -1.0f, 1.0f,   // 左上
                1.0f, 1.0f     // 右上
        };
        return createFloatBuffer(coords);
    }

    /**
     * 创建纹理坐标Buffer (标准纹理坐标)
     *
     * @return 纹理坐标 (0 到 1)
     */
    public static FloatBuffer createTextureCoordBuffer() {
        float[] coords = {
                0.0f, 0.0f,  // 左下
                1.0f, 0.0f,  // 右下
                0.0f, 1.0f,  // 左上
                1.0f, 1.0f   // 右上
        };
        return createFloatBuffer(coords);
    }

    /**
     * 创建翻转纹理坐标Buffer (Y轴翻转)
     *
     * @return 纹理坐标
     */
    public static FloatBuffer createFlippedTextureCoordBuffer() {
        float[] coords = {
                0.0f, 1.0f,  // 左上
                1.0f, 1.0f,  // 右上
                0.0f, 0.0f,  // 左下
                1.0f, 0.0f   // 右下
        };
        return createFloatBuffer(coords);
    }

    /**
     * 清空颜色缓冲区
     *
     * @param r 红色 (0-1)
     * @param g 绿色 (0-1)
     * @param b 蓝色 (0-1)
     * @param a 透明度 (0-1)
     */
    public static void clearColor(float r, float g, float b, float a) {
        GLES20.glClearColor(r, g, b, a);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
        checkGlError("glClear");
    }

    /**
     * 清空颜色缓冲区 (黑色)
     */
    public static void clearBlack() {
        clearColor(0.0f, 0.0f, 0.0f, 1.0f);
    }

    /**
     * 设置视口
     *
     * @param width  宽度
     * @param height 高度
     */
    public static void setViewport(int width, int height) {
        GLES20.glViewport(0, 0, width, height);
        checkGlError("glViewport");
    }

    /**
     * 绘制全屏矩形
     *
     * @param program           程序ID
     * @param vertexBuffer      顶点坐标
     * @param texCoordBuffer    纹理坐标
     * @param positionHandle    顶点位置句柄
     * @param texCoordHandle    纹理坐标句柄
     */
    public static void drawArrays(int program, FloatBuffer vertexBuffer,
                                   FloatBuffer texCoordBuffer,
                                   int positionHandle, int texCoordHandle) {
        GLES20.glUseProgram(program);
        checkGlError("glUseProgram");

        // 设置顶点坐标
        GLES20.glEnableVertexAttribArray(positionHandle);
        GLES20.glVertexAttribPointer(positionHandle, 2, GLES20.GL_FLOAT,
                false, 0, vertexBuffer);
        checkGlError("glVertexAttribPointer position");

        // 设置纹理坐标
        GLES20.glEnableVertexAttribArray(texCoordHandle);
        GLES20.glVertexAttribPointer(texCoordHandle, 2, GLES20.GL_FLOAT,
                false, 0, texCoordBuffer);
        checkGlError("glVertexAttribPointer texCoord");

        // 绘制
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
        checkGlError("glDrawArrays");

        // 清理
        GLES20.glDisableVertexAttribArray(positionHandle);
        GLES20.glDisableVertexAttribArray(texCoordHandle);
    }

    /**
     * 启用Alpha混合
     */
    public static void enableBlend() {
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA);
        checkGlError("glBlendFunc");
    }

    /**
     * 禁用Alpha混合
     */
    public static void disableBlend() {
        GLES20.glDisable(GLES20.GL_BLEND);
    }
}
