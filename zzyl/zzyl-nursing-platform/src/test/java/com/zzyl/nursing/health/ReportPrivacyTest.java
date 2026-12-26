package com.zzyl.nursing.health;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ReportPrivacyTest
{
    @Test
    void removesLabelsAndMixedWidthIdentifiersWithoutDiscardingReadings()
    {
        String card = "000000" + "19500101" + "000X";
        String input = "姓 名：模拟甲\n家属电话：合成联系方式\n家庭住址：合成街道 1 号\n"
                + "联系 家属乙 １３０-００００-００００ / demo@example.invalid\n"
                + "模拟甲 " + card.toLowerCase(java.util.Locale.ROOT) + " 000000 19700101 000x\n"
                + "检查日期 2026-01-01\n教学指标 120/80 mmHg  5.60 mmol/L";
        String result = ReportPrivacy.forModel(input, "模拟甲", card);
        for (String value : new String[]{ "模拟甲", "合成联系方式", "合成街道", "１３０", "demo@",
                "19500101", "19700101", "家属乙" })
            assertFalse(result.contains(value), value);
        assertTrue(result.contains("检查日期 2026-01-01"));
        assertTrue(result.contains("教学指标 120/80 mmHg  5.60 mmol/L"));
    }

    @Test
    void stripsLabeledHospitalNumbersAndLongStringsWithoutDroppingOtherLines()
    {
        var input = "病案号: ABC123\n电子邮箱: demo@example.invalid\n" + "7".repeat(30000) + "\n教学指标 0";
        String clean = ReportPrivacy.beforeCache(input, "000000" + "19500101" + "000X");
        assertFalse(clean.contains("ABC123"));
        assertFalse(clean.contains("demo@"));
        assertFalse(clean.contains("7777777"));
        assertTrue(clean.endsWith("教学指标 0"));
    }
}
