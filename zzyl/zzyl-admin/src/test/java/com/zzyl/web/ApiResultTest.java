package com.zzyl.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zzyl.common.core.domain.ApiResult;
import java.io.IOException;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ApiResultTest
{
    private final ObjectMapper json = new ObjectMapper();

    @Test
    void preservesBusinessCodeMessageAndOptionalData() throws IOException
    {
        assertBody(Map.of("code", 200, "msg", "操作成功", "data", Map.of("total", 0)),
            ApiResult.ok(Map.of("total", 0)));
        assertBody(Map.of("code", 200, "msg", "操作成功"), ApiResult.ok());
        assertBody(Map.of("code", 403, "msg", "请联系管理员授权。"), ApiResult.fail(403, "请联系管理员授权。"));
    }

    private void assertBody(Map<String, Object> expected, ApiResult<?> result) throws IOException
    {
        assertEquals(expected, json.readValue(json.writeValueAsString(result), Map.class));
    }
}
