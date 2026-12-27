package com.zzyl.common.utils;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 校验监控计算使用的十进制运算、舍入和异常边界。
 *
 * @author zzyl
 */
class ArithTest
{
    @Test
    void calculatesWithDecimalValuesOfDoubles()
    {
        assertEquals(0.3, Arith.add(0.1, 0.2));
        assertEquals(0.1, Arith.sub(0.3, 0.2));
        assertEquals(0.02, Arith.mul(0.1, 0.2));
        assertEquals(1.0e-8, Arith.mul(1.0e-7, 0.1));
    }

    @Test
    void roundsHalfUpAtDefaultAndExplicitScales()
    {
        assertEquals(0.6666666667, Arith.div(2, 3));
        assertEquals(1.01, Arith.div(2.01, 2, 2));
        assertEquals(1.01, Arith.round(1.005, 2));
        assertEquals(-1.01, Arith.round(-1.005, 2));
        assertEquals(-3, Arith.div(-5, 2, 0));
    }

    @Test
    void preservesZeroDividendAndInvalidInputHandling()
    {
        // 监控尚未采集到总量时，已用量与总量都可能为零。
        assertEquals(0.0, Arith.div(0, 0));
        assertThrows(ArithmeticException.class, () -> Arith.div(1, 0));
        assertThrows(IllegalArgumentException.class, () -> Arith.div(0, 1, -1));
        assertThrows(IllegalArgumentException.class, () -> Arith.round(1, -1));
        assertThrows(NumberFormatException.class, () -> Arith.add(Double.NaN, 1));
        assertThrows(NumberFormatException.class, () -> Arith.div(0, Double.POSITIVE_INFINITY));
    }
}
