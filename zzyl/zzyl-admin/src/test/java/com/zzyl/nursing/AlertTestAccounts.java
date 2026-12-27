package com.zzyl.nursing;

import org.springframework.jdbc.core.JdbcTemplate;

/** 仅用于报警内存库，7、8 是有效收件人，9 有处理权限但未收件，10 没有处理权限。 */
final class AlertTestAccounts
{
    static void create(JdbcTemplate db)
    {
        db.execute("create table sys_user(user_id bigint primary key, nick_name varchar, status char default '0', del_flag char default '0')");
        db.execute("create table sys_role(role_id bigint primary key, status char, del_flag char)");
        db.execute("create table sys_user_role(user_id bigint, role_id bigint)");
        db.execute("create table sys_role_menu(role_id bigint, menu_id bigint)");
        db.execute("create table sys_menu(menu_id bigint primary key, perms varchar, status char)");
        db.update("insert into sys_role values (2,'0','0')");
        db.update("insert into sys_user_role values (7,2),(8,2),(9,2)");
        db.update("insert into sys_role_menu values (2,1),(2,2)");
        db.update("insert into sys_menu values(1,?,'0'),(2,?,'0')", "nursing:alertData:list", "nursing:alertData:handle");
        db.update("insert into sys_user(user_id,nick_name) values(1,'主管'),(7,'甲'),(8,'乙'),(9,'丙'),(10,'丁')");
    }
}
