package com.zzyl.common.utils;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.List;
import com.zzyl.common.annotation.Excel;
import com.zzyl.common.core.domain.entity.SysDept;
import com.zzyl.common.core.domain.entity.SysUser;
import com.zzyl.common.utils.poi.ExcelUtil;
import lombok.Setter;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 使用内存工作簿核对用户导入、导出和模板的表格约定。
 *
 * @author zzyl
 */
class ExcelUtilTest
{
    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void importsNamedSheetByHeaderAndSkipsBlankRows(boolean xlsx) throws Exception
    {
        try (Workbook book = xlsx ? new XSSFWorkbook() : new HSSFWorkbook())
        {
            book.createSheet("说明");
            Sheet sheet = book.createSheet("用户数据");
            Row headers = sheet.createRow(1);
            String[] names = {"帐号状态", "登录名称", "部门编号", "用户序号", "登录名称"};
            for (int i = 0; i < names.length; i++)
            {
                headers.createCell(i).setCellValue(names[i]);
            }
            sheet.createRow(2).createCell(0);
            Row row = sheet.createRow(4);
            row.createCell(0).setCellValue("停用");
            row.createCell(1).setCellValue("旧列");
            row.createCell(2).setCellValue(38);
            row.createCell(3).setCellValue(40);
            row.createCell(4).setCellValue("123.0");
            List<SysUser> users = new ExcelUtil<>(SysUser.class).importExcel("用户数据", input(book), 1);
            assertEquals(1, users.size());
            SysUser user = users.get(0);
            assertEquals("1", user.getStatus());
            assertEquals("123", user.getUserName());
            assertEquals(38L, user.getDeptId());
            assertNull(user.getUserId());
        }
    }

    @Test
    void keepsMissingSheetAndUnmappedRowBehavior() throws Exception
    {
        try (Workbook book = new HSSFWorkbook())
        {
            Sheet sheet = book.createSheet("空表");
            ExcelUtil<SysUser> util = new ExcelUtil<>(SysUser.class);
            assertTrue(util.importExcel(input(book)).isEmpty());
            assertThrows(IOException.class, () -> util.importExcel("缺失", input(book), 0));
            sheet.createRow(0).createCell(0).setCellValue("未知列");
            sheet.createRow(1).createCell(0).setCellValue("内容");
            List<SysUser> values = util.importExcel(input(book));
            assertEquals(1, values.size());
            assertNull(values.get(0));
        }
    }

    @Test
    void convertsNumericAndBooleanCellsBeforeSettingFields() throws Exception
    {
        try (Workbook book = new XSSFWorkbook())
        {
            Sheet sheet = book.createSheet();
            Row headers = sheet.createRow(0);
            headers.createCell(0).setCellValue("数量");
            headers.createCell(1).setCellValue("金额");
            headers.createCell(2).setCellValue("启用");
            Row data = sheet.createRow(1);
            data.createCell(0).setCellValue("12");
            data.createCell(1).setCellValue(3.25);
            data.createCell(2).setCellValue(true);
            ExampleRow result = new ExcelUtil<>(ExampleRow.class).importExcel(input(book)).get(0);
            assertEquals(12, result.count);
            assertEquals(new BigDecimal("3.25"), result.amount);
            assertTrue(result.enabled);
        }
    }

    @Test
    void exportsOnlyRequestedNestedColumnAndEscapesFormulaPrefix() throws Exception
    {
        SysDept dept = new SysDept();
        dept.setDeptName("示例部门");
        SysUser user = new SysUser();
        user.setUserName("=1+2");
        user.setDept(dept);
        ExcelUtil<SysUser> util = new ExcelUtil<>(SysUser.class);
        util.showColumn("userName", "dept.deptName");
        MockHttpServletResponse response = new MockHttpServletResponse();
        util.exportExcel(response, List.of(user), "用户数据");
        try (Workbook book = new XSSFWorkbook(new ByteArrayInputStream(response.getContentAsByteArray())))
        {
            Sheet sheet = book.getSheetAt(0);
            assertEquals(2, sheet.getRow(0).getPhysicalNumberOfCells());
            assertEquals("\t=1+2", sheet.getRow(1).getCell(0).getStringCellValue());
            assertEquals("示例部门", sheet.getRow(1).getCell(1).getStringCellValue());
        }
    }

    @Test
    void usesHiddenSheetOnlyForMoreThanFifteenOptions() throws Exception
    {
        MockHttpServletResponse response = new MockHttpServletResponse();
        new ExcelUtil<>(ExampleRow.class).importTemplateExcel(response, "模板");
        try (Workbook book = new XSSFWorkbook(new ByteArrayInputStream(response.getContentAsByteArray())))
        {
            assertEquals(2, book.getNumberOfSheets());
            assertTrue(book.isSheetHidden(1));
            assertEquals("combo_1_1", book.getSheetName(1));
            assertEquals(16, book.getSheetAt(1).getPhysicalNumberOfRows());
            assertEquals(2, book.getSheetAt(0).getDataValidations().size());
            assertEquals("combo_1_1!$A$1:$A$16", book.getName("combo_1_1_data").getRefersToFormula());
        }
    }

    private ByteArrayInputStream input(Workbook book) throws IOException
    {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        book.write(bytes);
        return new ByteArrayInputStream(bytes.toByteArray());
    }

    /**
     * 以相邻选项数覆盖下拉框切换边界。
     *
     * @author zzyl
     */
    @Setter
    public static class ExampleRow
    {
        @Excel(name = "数量", combo = {"1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "11", "12", "13", "14", "15"})
        private int count;

        @Excel(name = "金额", combo = {"1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "11", "12", "13", "14", "15", "16"})
        private BigDecimal amount;

        @Excel(name = "启用")
        private Boolean enabled;
    }
}
