package com.autoai.sentrymode.core.statemachine.events;

import com.autoai.sentrymode.core.statemachine.SentryEvent;

/**
 * 高压上电超时事件
 * <p>
 * 触发时机:
 * - PowerManager 请求上高压后 30 秒仍未就绪
 * - 表示高压系统异常,无法继续激活哨兵模式
 * <p>
 * 处理逻辑:
 * - 状态机收到此事件后强制退出到 INACTIVE 状态
 * - 上报错误到云端
 * - 通知用户高压系统故障
 *
 * @author ICC Team
 * @version 1.0
 */
public class HvTimeoutEvent extends SentryEvent {

    public HvTimeoutEvent() {
        super(EventSource.SYSTEM);
    }

    @Override
    public String getEventName() {
        return "HvTimeoutEvent";
    }
}