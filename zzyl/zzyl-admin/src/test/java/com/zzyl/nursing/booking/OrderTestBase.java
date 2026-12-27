package com.zzyl.nursing.booking;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.test.web.servlet.ResultActions;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

abstract class OrderTestBase extends FamilyBookingTestBase
{
    static final String ORDERS = "/member/orders";
    static final ObjectMapper JSON = new ObjectMapper();

    @BeforeEach
    void seedProjects()
    {
        db.execute("create table if not exists nursing_project(id bigint primary key, name varchar, "
            + "unit varchar, price decimal(10,2), status int)");
        db.execute("create table if not exists care_order(id bigint auto_increment primary key, member_id bigint, "
            + "elder_id bigint, check_in_id bigint, link_id bigint, project_id bigint, project_name varchar, "
            + "unit varchar, amount decimal(10,2), service_time timestamp, status int default 0, request_id varchar, "
            + "create_time timestamp default current_timestamp, completed_at timestamp, completed_by bigint, "
            + "started_at timestamp, started_by bigint, aborted_at timestamp, aborted_by bigint, abort_reason varchar, "
            + "rating int, review_note varchar, reviewed_at timestamp, "
            + "service_note varchar, cancel_time timestamp, cancelled_by bigint, unique(member_id,request_id))");
        db.execute("create table if not exists care_bill(id bigint auto_increment primary key, order_id bigint unique, "
            + "amount decimal(10,2), create_time timestamp default current_timestamp, confirmed_at timestamp)");
        db.update("delete from care_bill");
        db.update("delete from care_order");
        db.update("delete from nursing_project");
        db.update("insert into nursing_project values (8,'合成护理','次',12.50,1),(9,'已下架','次',10.00,0)");
    }

    Map<String, Object> form()
    {
        return new HashMap<>(Map.of("linkId", 88, "elderId", 42, "projectId", 8,
            "serviceTime", day + " 10:30:00", "expectedAmount", "12.50", "expectedName", "合成护理",
            "expectedUnit", "次", "requestId", "synthetic-request-01"));
    }

    ResultActions send(String path, Object body) throws Exception
    {
        return mvc.perform(post(path).contentType("application/json").content(JSON.writeValueAsString(body)));
    }

    JsonNode response(ResultActions actions) throws Exception
    {
        return JSON.readTree(actions.andReturn().getResponse().getContentAsByteArray());
    }

    long create() throws Exception
    {
        return response(send(ORDERS, form()).andExpect(jsonPath("$.code").value(200))).at("/data/id").asLong();
    }
}
