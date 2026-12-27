package com.zzyl.generator.service;

import java.util.List;
import java.util.Set;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import com.zzyl.common.annotation.Log;
import com.zzyl.common.core.domain.entity.SysUser;
import com.zzyl.common.core.domain.model.LoginUser;
import com.zzyl.common.exception.ServiceException;
import com.zzyl.generator.config.GenConfig;
import com.zzyl.generator.controller.GenController;
import com.zzyl.generator.domain.GenTable;
import com.zzyl.generator.domain.GenTableColumn;
import com.zzyl.generator.mapper.GenTableColumnMapper;
import com.zzyl.generator.mapper.GenTableMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GenTableImportTest
{
    private static final String TABLE_NAME = "demo_room";
    private final String previousPackage = GenConfig.getPackageName();
    private final GenController controller = new GenController();
    private final GenTable table = new GenTable();
    @Mock private GenTableMapper tables;
    @Mock private GenTableColumnMapper columns;
    @InjectMocks private GenTableServiceImpl service;

    @BeforeEach
    void prepareImport()
    {
        new GenConfig().setPackageName("com.zzyl.demo");
        table.setTableName(TABLE_NAME);
        table.setTableComment("合成房间表");
        SysUser user = new SysUser(2L);
        user.setUserName("合成操作人");
        var login = new LoginUser(user, Set.of());
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(login, null));
        ReflectionTestUtils.setField(controller, "genTableService", service);
    }

    @AfterEach
    void resetConfig()
    {
        new GenConfig().setPackageName(previousPackage);
        SecurityContextHolder.clearContext();
    }

    @Test
    void columnFailureStillAbortsImportWithoutExposingMapperDetail()
    {
        when(tables.selectDbTableListByNames(new String[] { TABLE_NAME })).thenReturn(List.of(table));
        when(tables.insertGenTable(table)).thenReturn(1);
        when(columns.selectDbTableColumnsByName(TABLE_NAME)).thenThrow(new IllegalStateException("合成数据库详情"));
        ServiceException error = assertThrows(ServiceException.class, () -> controller.importTableSave(TABLE_NAME));
        verify(columns).selectDbTableColumnsByName(TABLE_NAME);
        assertThat(error.getMessage()).contains("导入失败", "请").doesNotContain("合成", TABLE_NAME);
    }

    @Test
    void successfulImportPersistsColumnsAndReturnsStandardSuccess()
    {
        when(tables.selectDbTableListByNames(new String[] { TABLE_NAME })).thenReturn(List.of(table));
        when(tables.insertGenTable(table)).thenReturn(1);
        var column = new GenTableColumn();
        column.setColumnName("room_code");
        column.setColumnType("varchar(64)");
        when(columns.selectDbTableColumnsByName(TABLE_NAME)).thenReturn(List.of(column));
        var result = controller.importTableSave(TABLE_NAME);
        assertThat(result).containsEntry("code", 200).containsEntry("msg", "操作成功");
        verify(columns).insertGenTableColumn(column);
        assertThat(column.getCreateBy()).isEqualTo("合成操作人");
    }

    @Test
    void createThenImportFailureKeepsStatementsAndExceptionsOutOfLogs() throws Exception
    {
        when(tables.createTable(anyString())).thenReturn(0);
        when(tables.selectDbTableListByNames(new String[] { TABLE_NAME })).thenReturn(List.of(table));
        when(tables.insertGenTable(table)).thenThrow(new IllegalStateException("合成数据库详情"));
        Logger logger = (Logger) LoggerFactory.getLogger("com.zzyl.generator");
        var events = new ListAppender<ILoggingEvent>();
        events.start();
        logger.addAppender(events);
        try
        {
            var result = controller.createTableSave("CREATE TABLE demo_room (id INT)");
            verify(tables).insertGenTable(table);
            assertThat(result).containsEntry("code", 500);
            assertThat(result.get("msg").toString()).contains("请").doesNotContain("合成", TABLE_NAME);
            assertThat(events.list).isNotEmpty().allSatisfy(event -> {
                assertThat(event.getFormattedMessage()).doesNotContain("合成", TABLE_NAME);
                assertThat(event.getThrowableProxy()).isNull();
            });
            for (String method : List.of("importTableSave", "createTableSave"))
            {
                Log audit = GenController.class.getMethod(method, String.class).getAnnotation(Log.class);
                assertThat(audit.isSaveRequestData()).isFalse();
            }
        }
        finally
        {
            logger.detachAppender(events);
            events.stop();
        }
    }
}
