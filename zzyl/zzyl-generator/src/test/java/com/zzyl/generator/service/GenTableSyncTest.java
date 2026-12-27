package com.zzyl.generator.service;

import java.util.List;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import com.zzyl.generator.domain.GenTable;
import com.zzyl.generator.domain.GenTableColumn;
import com.zzyl.generator.mapper.GenTableColumnMapper;
import com.zzyl.generator.mapper.GenTableMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 同步表结构时，仅可用的表单字段需要沿用已配置的必填标记和控件。
 *
 * @author zzyl
 */
@ExtendWith(MockitoExtension.class)
class GenTableSyncTest
{
    @Mock private GenTableMapper tables;
    @Mock private GenTableColumnMapper columns;
    @InjectMocks private GenTableServiceImpl service;

    @ParameterizedTest
    @CsvSource({
        "room_code, 0, 1, true",
        "room_code, 0,  , false",
        "remark,    0, 0, true",
        "create_by, 0, 1, false",
        "id,        1, 1, false"
    })
    void retainsFormOptionsOnlyForEligibleFields(String name, String primaryKey, String required, boolean retained)
    {
        GenTableColumn previous = new GenTableColumn();
        previous.setColumnName(name);
        previous.setIsRequired(required);
        previous.setHtmlType("textarea");
        GenTable table = new GenTable();
        table.setColumns(List.of(previous));
        when(tables.selectGenTableByName("demo_room")).thenReturn(table);

        GenTableColumn current = new GenTableColumn();
        current.setColumnName(name);
        current.setColumnType("varchar(64)");
        current.setIsPk(primaryKey);
        when(columns.selectDbTableColumnsByName("demo_room")).thenReturn(List.of(current));

        service.synchDb("demo_room");

        verify(columns).updateGenTableColumn(current);
        assertThat(current.getIsRequired()).isEqualTo(retained ? required : null);
        assertThat(current.getHtmlType()).isEqualTo(retained ? "textarea" : "input");
    }
}
