package com.zzyl.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration;
import org.springframework.boot.autoconfigure.data.redis.RedisRepositoriesAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.quartz.QuartzAutoConfiguration;
import org.springframework.boot.autoconfigure.security.servlet.SecurityAutoConfiguration;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import com.alibaba.druid.spring.boot.autoconfigure.DruidDataSourceAutoConfigure;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zzyl.common.config.RuoYiConfig;
import com.zzyl.nursing.controller.NursingProjectController;
import com.zzyl.nursing.service.DashboardService;
import com.zzyl.nursing.service.FacilityService;
import com.zzyl.nursing.service.ICheckInService;
import com.zzyl.nursing.service.IHealthAssessmentService;
import com.zzyl.nursing.service.INursingLevelService;
import com.zzyl.nursing.service.INursingPlanService;
import com.zzyl.nursing.service.INursingProjectService;
import com.zzyl.nursing.service.StayLifecycleService;
import com.zzyl.web.core.config.SwaggerConfig;

/** 仅加载文档和护理控制器，使用独立配置名避开本机 application.yml 和 .env。 */
@SpringBootTest(classes = Knife4jSmokeTest.DocumentationOnly.class,
    webEnvironment = SpringBootTest.WebEnvironment.MOCK,
    properties = { "spring.config.name=zzyl-knife4j-test", "ruoyi.name=栖巡照护管理平台", "ruoyi.version=3.8.9",
        "swagger.enabled=true", "swagger.pathMapping=/dev-api", "knife4j.enable=true" })
@AutoConfigureMockMvc
@MockBean({ DashboardService.class, FacilityService.class, ICheckInService.class, IHealthAssessmentService.class,
    INursingLevelService.class, INursingPlanService.class, INursingProjectService.class, StayLifecycleService.class })
class Knife4jSmokeTest
{
    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration(exclude = { DataSourceAutoConfiguration.class, DruidDataSourceAutoConfigure.class,
        RedisAutoConfiguration.class, RedisRepositoriesAutoConfiguration.class, QuartzAutoConfiguration.class,
        SecurityAutoConfiguration.class, UserDetailsServiceAutoConfiguration.class })
    @Import({ RuoYiConfig.class, SwaggerConfig.class })
    @ComponentScan(basePackageClasses = NursingProjectController.class)
    static class DocumentationOnly { }

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ObjectMapper json;
    @Autowired
    private RequestMappingHandlerMapping mappings;

    @Test
    void loadsKnife4jAndDiscoversOpenApi() throws Exception
    {
        String page = mvc.perform(get("/doc.html")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertTrue(page.contains("webjars/js/"), "缺少 Knife4j 页面脚本");
        JsonNode resources = readJson("/swagger-resources");
        assertTrue(resources.isArray() && resources.toString().contains("/v3/api-docs"), resources::toString);
    }

    @Test
    void documentsAllNursingRoutesAndProjectSchemas() throws Exception
    {
        JsonNode api = readJson("/v3/api-docs");
        assertTrue(api.path("openapi").asText().startsWith("3."));
        assertEquals("栖巡照护管理平台接口文档", api.at("/info/title").asText());
        JsonNode paths = api.path("paths");
        assertTrue(paths.has("/nursing/project/list"));
        assertTrue(paths.has("/nursing/checkIn/{id}/timeline"));
        JsonNode proxied = json.readTree(mvc.perform(get("/v3/api-docs").header("X-Forwarded-Prefix", "/dev-api"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray());
        assertTrue(proxied.path("paths").has("/dev-api/nursing/project/list"));
        assertTrue(readJson("/v3/api-docs").path("paths").has("/nursing/project/list"));
        Set<Class<?>> controllers = new HashSet<>();
        mappings.getHandlerMethods().forEach((mapping, handler) -> {
            if (handler.getBeanType().getPackageName().equals(NursingProjectController.class.getPackageName()))
            {
                controllers.add(handler.getBeanType());
                for (String path : mapping.getPatternValues())
                {
                    mapping.getMethodsCondition().getMethods().forEach(method ->
                        assertTrue(paths.path(path).has(method.name().toLowerCase(Locale.ROOT)),
                                method + " " + path));
                }
            }
        });
        assertTrue(controllers.size() >= 9, "护理控制器未完整加载");

        JsonNode auth = api.at("/components/securitySchemes/Authorization");
        assertEquals("header", auth.path("in").asText());
        assertEquals("Authorization", auth.path("name").asText());
        JsonNode list = paths.path("/nursing/project/list").path("get");
        JsonNode detail = paths.path("/nursing/project/{id}").path("get");
        assertEquals("护理项目管理", list.at("/tags/0").asText());
        Set<String> parameters = new HashSet<>();
        list.path("parameters").forEach(p -> parameters.add(p.path("name").asText()));
        assertTrue(parameters.containsAll(Set.of("pageNum", "pageSize", "name", "status")));
        assertTrue(list.at("/security/0").has("Authorization"));
        assertTrue(detail.at("/security/0").has("Authorization"));
        JsonNode page = responseProperties(api, list);
        assertTrue(page.has("total"));
        assertEquals("array", page.at("/rows/type").asText());
        JsonNode row = resolve(api, page.at("/rows/items"));
        JsonNode data = resolve(api, responseProperties(api, detail).path("data"));
        assertEquals("护理项目名称", row.at("/properties/name/description").asText());
        assertTrue(row.at("/properties").has("nursingRequirement"));
        assertEquals(row, data, "列表行和详情数据应指向同一个护理项目模型");
    }

    private JsonNode readJson(String url) throws Exception
    {
        return json.readTree(mvc.perform(get(url)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray());
    }

    private JsonNode responseProperties(JsonNode api, JsonNode operation)
    {
        JsonNode content = operation.at("/responses/200/content");
        assertTrue(content.size() > 0, operation::toString);
        return resolve(api, content.elements().next().path("schema")).path("properties");
    }

    private JsonNode resolve(JsonNode api, JsonNode schema)
    {
        String ref = schema.path("$ref").asText();
        return ref.startsWith("#/") ? api.at(ref.substring(1)) : schema;
    }
}
