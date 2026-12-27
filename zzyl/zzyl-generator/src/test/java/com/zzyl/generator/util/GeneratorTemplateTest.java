package com.zzyl.generator.util;

import java.io.IOException;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.tools.ToolProvider;
import org.apache.velocity.VelocityContext;
import org.apache.velocity.app.Velocity;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import com.alibaba.druid.DbType;
import com.alibaba.druid.sql.SQLUtils;
import com.alibaba.druid.sql.ast.SQLStatement;
import com.alibaba.druid.sql.ast.statement.SQLColumnDefinition;
import com.alibaba.druid.sql.ast.statement.SQLCreateTableStatement;
import com.zzyl.common.constant.GenConstants;
import com.zzyl.common.utils.poi.ExcelUtil;
import com.zzyl.generator.config.GenConfig;
import com.zzyl.generator.domain.GenTable;
import com.zzyl.generator.domain.GenTableColumn;
import com.zzyl.generator.service.GenTableServiceImpl;

import static org.assertj.core.api.Assertions.assertThat;

class GeneratorTemplateTest
{
    @BeforeAll
    static void initialize()
    {
        new AnnotationConfigApplicationContext(GenConfig.class).close();
        VelocityInitializer.initVelocity();
    }

    @Test
    void mapsMysqlTypesWithoutGuessingFromDisplayWidths()
    {
        for (String type : List.of("int", "int(11)", "tinyint", "tinyint(1)", "mediumint unsigned"))
        {
            assertThat(column("status", type).getJavaType()).as(type).isEqualTo("Integer");
        }
        for (String type : List.of("bigint", "bigint(8)", "bigint(20) unsigned", "INT UNSIGNED",
                "int(10) unsigned", "integer unsigned", "int(11) UNSIGNED ZEROFILL"))
        {
            assertThat(column("id", type).getJavaType()).as(type).isEqualTo("Long");
        }
        assertThat(column("price", "decimal(10,2)").getJavaType()).isEqualTo("BigDecimal");
        assertThat(column("price", "decimal(10,0)").getJavaType()).isEqualTo("Long");
        assertThat(column("count", "number(10)").getJavaType()).isEqualTo("Integer");
        assertThat(column("count", "number(11)").getJavaType()).isEqualTo("Long");
    }

    @Test
    void appliesColumnNameConventionsAfterChoosingTypeDefaults()
    {
        assertThat(column("short_note", "varchar(499)").getHtmlType()).isEqualTo("input");
        assertThat(column("long_note", "varchar(500)").getHtmlType()).isEqualTo("textarea");
        assertThat(column("room_NAME", "varchar(40)").getQueryType()).isEqualTo("LIKE");
        assertThat(column("job_status", "int").getHtmlType()).isEqualTo("radio");
        assertThat(column("room_type", "int").getHtmlType()).isEqualTo("select");
        assertThat(column("sex", "char(1)").getHtmlType()).isEqualTo("select");
        assertThat(column("cover_image", "varchar(500)").getHtmlType()).isEqualTo("imageUpload");
        assertThat(column("attached_file", "varchar(500)").getHtmlType()).isEqualTo("fileUpload");
        assertThat(column("page_content", "text").getHtmlType()).isEqualTo("editor");
    }

    @Test
    void customOutputKeepsOnlyJavaAndMapperXml()
    {
        for (String category : List.of(GenConstants.TPL_CRUD, GenConstants.TPL_TREE, GenConstants.TPL_SUB))
        {
            for (String web : List.of("element-plus", "element-ui"))
            {
                List<String> templates = VelocityUtils.getTemplateList(category, web);
                for (String path : templates)
                {
                    assertThat(VelocityUtils.isBackendTemplate(path)).as(path)
                            .isEqualTo(path.startsWith("vm/java/") || path.startsWith("vm/xml/"));
                }
            }
        }
    }

    @Test
    void distinguishesDatesTimesAndTimestamps()
    {
        assertThat(column("birthday", "DATE").getJavaType()).isEqualTo("LocalDate");
        assertThat(column("visit_time", "time(6)").getJavaType()).isEqualTo("LocalTime");
        for (String type : List.of("datetime", "timestamp(6)"))
        {
            assertThat(column("start_time", type).getJavaType()).as(type).isEqualTo("LocalDateTime");
        }
    }

    @Test
    void exportsClockTimesWithSeconds()
    {
        ExcelUtil<GenTable> excel = new ExcelUtil<>(GenTable.class);
        assertThat(excel.parseDateToStr("HH:mm:ss", LocalTime.of(8, 30))).isEqualTo("08:30:00");
    }

    @Test
    void compilesWhenTheEntityHasTheSameNameAsTheResponse(@TempDir Path output) throws IOException
    {
        GenTable table = table((SQLCreateTableStatement) SQLUtils.parseSingleMysqlStatement(
                "create table api_result (id bigint primary key, name varchar(30)) comment='接口结果'"));
        assertThat(table.getClassName()).isEqualTo("ApiResult");
        render(table, output);
        compile(output);
    }

    @Test
    void rendersDateAndClockFieldsForBothVueVersions(@TempDir Path output) throws IOException
    {
        GenTable table = table((SQLCreateTableStatement) SQLUtils.parseSingleMysqlStatement(
                "create table visit_slot (id bigint primary key, birthday date, visit_time time, "
                        + "end_time time, visits int unsigned) comment='探访时段'"));
        table.getColumns().get(3).setQueryType("BETWEEN");
        for (String web : List.of("element-plus", "element-ui"))
        {
            table.setTplWebType(web);
            Map<String, String> code = render(table, output);
            assertThat(code.get("domain.java.vm")).contains("import java.time.LocalDate;",
                    "import java.time.LocalTime;", "private LocalDate birthday;", "private LocalTime visitTime;",
                    "private Long visits;", "@JsonFormat(pattern = \"yyyy-MM-dd\")",
                    "@DateTimeFormat(pattern = \"HH:mm:ss\")", "dateFormat = \"HH:mm:ss\"")
                    .doesNotContain("LocalDateTime");
            assertThat(code.get("index.vue.vm")).contains("type=\"date\"", "<el-time-picker", "is-range",
                    "value-format=\"HH:mm:ss\"", "daterangeEndTime")
                    .doesNotContain("parseTime(scope.row.visitTime", "type=\"datetime\"");
        }
        compile(output);
    }

    @Test
    void rendersTimePickerForChildRows(@TempDir Path output) throws IOException
    {
        GenTable plan = table((SQLCreateTableStatement) SQLUtils.parseSingleMysqlStatement(
                "create table visit_plan (id bigint primary key, name varchar(30)) comment='探访计划'"));
        GenTable slot = table((SQLCreateTableStatement) SQLUtils.parseSingleMysqlStatement(
                "create table visit_slot (id bigint primary key, plan_id bigint, start_time time) comment='时段'"));
        plan.setTplCategory(GenConstants.TPL_SUB);
        plan.setSubTable(slot);
        plan.setSubTableName(slot.getTableName());
        plan.setSubTableFkName("plan_id");
        for (String web : List.of("element-plus", "element-ui"))
        {
            plan.setTplWebType(web);
            Map<String, String> code = render(plan, output);
            assertThat(code.get("sub-domain.java.vm")).contains("import java.time.LocalTime;", "private LocalTime startTime;");
            assertThat(code.get("index.vue.vm")).contains("<el-time-picker", "scope.row.startTime", "value-format=\"HH:mm:ss\"");
        }
        compile(output);
    }

    @Test
    void rendersAndCompilesNursingTables(@TempDir Path output) throws IOException
    {
        // 只解析项目建表语句，不连接数据库，也不执行 SQL。
        Map<String, GenTable> tables = new HashMap<>();
        for (String file : List.of("03-nursing-project.sql", "05-nursing-plan-level.sql"))
        {
            String sql = Files.readString(Path.of("..", "sql", file));
            for (SQLStatement statement : SQLUtils.parseStatements(sql, DbType.mysql))
            {
                if (statement instanceof SQLCreateTableStatement)
                {
                    GenTable table = table((SQLCreateTableStatement) statement);
                    tables.put(table.getTableName(), table);
                }
            }
        }

        for (String name : List.of("nursing_project", "nursing_plan", "nursing_level"))
        {
            GenTable table = tables.get(name);
            assertThat(table.getPackageName()).isEqualTo("com.zzyl.nursing");
            assertThat(table.getModuleName()).isEqualTo("nursing");
            Map<String, String> code = render(table, output);
            String entity = table.getClassName();
            assertThat(code.get("domain.java.vm")).contains("@Data", "@NoArgsConstructor", "@AllArgsConstructor",
                    "@ApiModel(", "@ApiModelProperty(", "@TableId(value = \"id\", type = IdType.AUTO)",
                    "extends BaseEntity", "private Long id;", "private Integer status;")
                    .doesNotContain("private LocalDateTime createTime", "excludeProperty");
            assertThat(code.get("mapper.java.vm")).contains("extends BaseMapper<" + entity + ">");
            assertThat(code.get("service.java.vm")).contains("extends IService<" + entity + ">");
            assertThat(code.get("serviceImpl.java.vm")).contains("extends ServiceImpl<" + entity + "Mapper, " + entity + ">",
                    "getById(id)", "save(", "updateById(", "removeByIds(Arrays.asList(ids))", "removeById(id)",
                    "baseMapper.select" + entity + "List(").doesNotContain("setCreateTime(", "setUpdateTime(");
            assertThat(code.get("mapper.xml.vm")).contains("select" + entity + "List", " like concat(")
                    .doesNotContain("<insert ", "<update ", "<delete ");
            assertThat(code.get("controller.java.vm")).contains("@Api(tags =", "@ApiOperation", "@ApiParam",
                    "TableDataInfo<" + entity + "> list(", "startPage();", "ApiResult<" + entity + "> getInfo(", "ApiResult.ok(");
        }
        compile(output);

        GenTable plan = tables.get("nursing_plan");
        plan.setTplCategory(GenConstants.TPL_SUB);
        plan.setSubTable(tables.get("nursing_project_plan"));
        plan.setSubTableName("nursing_project_plan");
        plan.setSubTableFkName("plan_id");
        Map<String, String> sub = render(plan, output);
        assertThat(sub.get("domain.java.vm")).contains("@TableField(exist = false)", "List<NursingProjectPlan>");
        assertThat(sub.get("sub-domain.java.vm")).contains("@Data", "private Long planId;");
        String service = sub.get("serviceImpl.java.vm");
        assertThat(service).contains("baseMapper.batchNursingProjectPlan(");
        assertThat(service.lines().map(String::trim).filter(line -> line.startsWith("@Transactional")))
                .hasSize(4).containsOnly("@Transactional(rollbackFor = Exception.class)");
        assertThat(sub.get("mapper.xml.vm")).contains("<collection ", "insert into nursing_project_plan");
        compile(output);
    }

    @Test
    void treeKeepsTimePrecisionAndSupportsExistingDateFields(@TempDir Path output) throws IOException
    {
        GenTable tree = table((SQLCreateTableStatement) SQLUtils.parseSingleMysqlStatement(
                "create table demo_tree (id bigint primary key, parent_id bigint, name varchar(30), "
                        + "start_time datetime, end_time timestamp, legacy_date date, opening_time time) comment='树形表'"));
        tree.setTplCategory(GenConstants.TPL_TREE);
        tree.setOptions("{\"treeCode\":\"id\",\"treeParentCode\":\"parent_id\",\"treeName\":\"name\"}");
        tree.getColumns().get(4).setQueryType("BETWEEN");
        tree.getColumns().get(5).setJavaType("Date");
        Map<String, String> code = render(tree, output);
        assertThat(code.get("domain.java.vm")).contains("extends TreeEntity", "excludeProperty = {", "\"createTime\"",
                "import java.time.LocalDateTime;", "import java.util.Date;", "private LocalDateTime startTime;",
                "private Date legacyDate;", "@JsonFormat(pattern = \"yyyy-MM-dd HH:mm:ss\")",
                "@DateTimeFormat(pattern = \"yyyy-MM-dd HH:mm:ss\")", "dateFormat = \"yyyy-MM-dd\"")
                .doesNotContain("\"parentId\"");
        assertThat(code.get("index-tree.vue.vm")).contains("type=\"datetime\"", "type=\"datetimerange\"",
                "value-format=\"YYYY-MM-DD HH:mm:ss\"", "value-format=\"YYYY-MM-DD\"", "{y}-{m}-{d} {h}:{i}:{s}",
                "<el-time-picker", "value-format=\"HH:mm:ss\"").doesNotContain("parseTime(scope.row.openingTime");
        tree.setTplWebType("element-ui");
        assertThat(render(tree, output).get("index-tree.vue.vm")).contains("<el-time-picker", "value-format=\"HH:mm:ss\"")
                .doesNotContain("parseTime(scope.row.openingTime");
        assertThat(code.get("controller.java.vm")).contains("return success(list);").doesNotContain("startPage();");
        compile(output);
    }

    private static GenTable table(SQLCreateTableStatement ddl)
    {
        GenTable table = new GenTable();
        table.setTableName(ddl.getTableName());
        table.setTableComment(ddl.getComment().toString().replace("'", ""));
        table.setTplCategory(GenConstants.TPL_CRUD);
        table.setTplWebType("element-plus");
        GenUtils.initTable(table, "test");
        List<GenTableColumn> columns = new ArrayList<>();
        for (SQLColumnDefinition def : ddl.getColumnDefinitions())
        {
            GenTableColumn column = new GenTableColumn();
            column.setColumnName(def.getColumnName());
            column.setColumnType(def.getDataType().toString());
            column.setColumnComment(def.getComment() == null ? "" : def.getComment().toString().replace("'", ""));
            column.setIsPk(ddl.getPrimaryKeyNames().contains(def.getColumnName()) ? "1" : "0");
            column.setIsIncrement(def.isAutoIncrement() ? "1" : "0");
            column.setDictType("");
            GenUtils.initColumnField(column, table);
            columns.add(column);
        }
        table.setColumns(columns);
        return table;
    }

    private static GenTableColumn column(String name, String type)
    {
        GenTableColumn column = new GenTableColumn();
        column.setColumnName(name);
        column.setColumnType(type);
        GenUtils.initColumnField(column, new GenTable());
        return column;
    }

    private static Map<String, String> render(GenTable table, Path output) throws IOException
    {
        new GenTableServiceImpl().setPkColumn(table);
        VelocityContext context = VelocityUtils.prepareContext(table);
        Map<String, String> code = new HashMap<>();
        for (String template : VelocityUtils.getTemplateList(table.getTplCategory(), table.getTplWebType()))
        {
            StringWriter content = new StringWriter();
            Velocity.getTemplate(template, "UTF-8").merge(context, content);
            String source = content.toString();
            code.put(Path.of(template).getFileName().toString(), source);
            Path file = output.resolve(VelocityUtils.getFileName(template, table));
            Files.createDirectories(file.getParent());
            Files.writeString(file, source);
        }
        return code;
    }

    private static void compile(Path output) throws IOException
    {
        List<String> args = new ArrayList<>(List.of("--release", "11", "-encoding", "UTF-8", "-proc:full",
                "-d", output.toString(), "-classpath", System.getProperty("java.class.path")));
        try (var files = Files.walk(output))
        {
            files.filter(file -> file.toString().endsWith(".java")).map(Path::toString).forEach(args::add);
        }
        assertThat(ToolProvider.getSystemJavaCompiler().run(null, null, null, args.toArray(new String[0]))).isZero();
    }
}
