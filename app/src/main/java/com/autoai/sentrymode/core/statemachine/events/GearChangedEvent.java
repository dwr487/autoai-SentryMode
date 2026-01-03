package com.autoai.sentrymode.core.statemachine.events;

import com.autoai.sentrymode.core.statemachine.SentryEvent;

/**
 * 档位变化事件
 * <p>
 * 当车辆档位发生变化时触发此事件
 * <p>
 * 应用场景:
 * 1. 哨兵模式运行期间检测到非P档 → 强制退出
 * 2. 预开启状态检测到非P档 → 取消开启
 * <p>
 * 档位定义 (VehicleGear):
 * - GEAR_PARK (4): P档 (驻车档)
 * - GEAR_DRIVE (8): D档 (前进档)
 * - GEAR_NEUTRAL (1): N档 (空档)
 * - GEAR_REVERSE (2): R档 (倒车档)
 * <p>
 * 异常处理:
 * - 非P档 → 立即退出哨兵模式 (安全考虑)
 *
 * @author ICC Team
 * @version 1.0
 */
public class GearChangedEvent extends SentryEvent {

    /**
     * 档位常量 (android.car.VehicleGear)
     */
    public static final int GEAR_NEUTRAL = 1;   // N档
    public static final int GEAR_REVERSE = 2;   // R档
    public static final int GEAR_PARK = 4;      // P档
    public static final int GEAR_DRIVE = 8;     // D档
    public static final int GEAR_1 = 16;        // 1档
    public static final int GEAR_2 = 32;        // 2档
    public static final int GEAR_3 = 64;        // 3档
    public static final int GEAR_4 = 128;       // 4档
    public static final int GEAR_5 = 256;       // 5档
    public static final int GEAR_6 = 512;       // 6档
    public static final int GEAR_7 = 1024;      // 7档
    public static final int GEAR_8 = 2048;      // 8档
    public static final int GEAR_9 = 4096;      // 9档

    private final int gear;
    private final int previousGear;

    /**
     * 构造函数
     *
     * @param gear         当前档位
     * @param previousGear 之前档位
     */
    public GearChangedEvent(int gear, int previousGear) {
        super(EventSource.CAR_SIGNAL);
        this.gear = gear;
        this.previousGear = previousGear;
    }

    /**
     * 简化构造函数 (无之前档位信息)
     *
     * @param gear 当前档位
     */
    public GearChangedEvent(int gear) {
        this(gear, -1);
    }

    /**
     * 获取当前档位
     *
     * @return 档位值
     */
    public int getGear() {
        return gear;
    }

    /**
     * 获取之前档位
     *
     * @return 之前档位值, -1表示未知
     */
    public int getPreviousGear() {
        return previousGear;
    }

    /**
     * 检查是否为P档
     *
     * @return true=P档, false=非P档
     */
    public boolean isInParkGear() {
        return gear == GEAR_PARK;
    }

    /**
     * 检查是否为驾驶档位 (D/R/1-9档)
     *
     * @return true=驾驶档位, false=非驾驶档位
     */
    public boolean isInDriveGear() {
        return gear == GEAR_DRIVE ||
               gear == GEAR_REVERSE ||
               (gear >= GEAR_1 && gear <= GEAR_9);
    }

    /**
     * 检查是否为空档
     *
     * @return true=空档, false=非空档
     */
    public boolean isInNeutralGear() {
        return gear == GEAR_NEUTRAL;
    }

    /**
     * 获取档位描述
     *
     * @return 档位字符串 (P/D/N/R/1-9)
     */
    public String getGearDescription() {
        return gearToString(gear);
    }

    @Override
    public String getEventName() {
        return "GearChanged(" + getGearDescription() + ")";
    }

    /**
     * 获取之前档位描述
     *
     * @return 之前档位字符串
     */
    public String getPreviousGearDescription() {
        if (previousGear < 0) {
            return "UNKNOWN";
        }
        return gearToString(previousGear);
    }

    /**
     * 将档位值转换为字符串
     *
     * @param gearValue 档位值
     * @return 档位字符串
     */
    public static String gearToString(int gearValue) {
        switch (gearValue) {
            case GEAR_PARK:
                return "P";
            case GEAR_DRIVE:
                return "D";
            case GEAR_NEUTRAL:
                return "N";
            case GEAR_REVERSE:
                return "R";
            case GEAR_1:
                return "1";
            case GEAR_2:
                return "2";
            case GEAR_3:
                return "3";
            case GEAR_4:
                return "4";
            case GEAR_5:
                return "5";
            case GEAR_6:
                return "6";
            case GEAR_7:
                return "7";
            case GEAR_8:
                return "8";
            case GEAR_9:
                return "9";
            default:
                return "UNKNOWN(" + gearValue + ")";
        }
    }

    @Override
    public String toString() {
        if (previousGear >= 0) {
            return "GearChangedEvent{" +
                   "gear=" + getGearDescription() +
                   ", previousGear=" + getPreviousGearDescription() +
                   ", source=" + getSource() +
                   '}';
        } else {
            return "GearChangedEvent{" +
                   "gear=" + getGearDescription() +
                   ", source=" + getSource() +
                   '}';
        }
    }
}
