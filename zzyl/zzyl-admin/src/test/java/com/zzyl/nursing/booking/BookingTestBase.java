package com.zzyl.nursing.booking;

import com.github.pagehelper.PageHelper;
import com.github.pagehelper.PageInterceptor;
import com.zzyl.common.core.domain.entity.SysUser;
import com.zzyl.common.core.domain.model.LoginUser;
import com.zzyl.framework.web.service.PermissionService;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import javax.sql.DataSource;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** 用真实控制器、方法授权、事务和 XML 访问本测试私有的内存库。 */
@SpringJUnitWebConfig(BookingTestBase.Config.class)
abstract class BookingTestBase
{
    @TestConfiguration
    @EnableWebMvc
    @EnableMethodSecurity
    @EnableTransactionManagement
    @Import(PermissionService.class)
    @ComponentScan("com.zzyl.nursing.booking")
    @MapperScan("com.zzyl.nursing.booking.mapper")
    static class Config implements WebMvcConfigurer
    {
        @Bean
        DataSource dataSource()
        {
            return new DriverManagerDataSource("jdbc:h2:mem:familyBooking;MODE=MySQL;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=5000");
        }

        @Bean
        DataSourceTransactionManager transactions(DataSource source)
        {
            return new DataSourceTransactionManager(source);
        }

        @Bean
        SqlSessionFactory sqlSessionFactory(DataSource source) throws Exception
        {
            var factory = new SqlSessionFactoryBean();
            factory.setDataSource(source);
            factory.setMapperLocations(new PathMatchingResourcePatternResolver()
                .getResources("classpath*:mapper/nursing/Booking*.xml"));
            var paging = new PageInterceptor();
            var properties = new Properties();
            properties.setProperty("helperDialect", "mysql");
            paging.setProperties(properties);
            factory.setPlugins(paging);
            return factory.getObject();
        }

        @Override
        public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers)
        {
            resolvers.add(new AuthenticationPrincipalArgumentResolver());
        }
    }

    JdbcTemplate db;
    MockMvc mvc;

    @BeforeEach
    void initialize(@Autowired WebApplicationContext context, @Autowired DataSource source)
    {
        db = new JdbcTemplate(source);
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    @AfterEach
    void clear()
    {
        SecurityContextHolder.clearContext();
        PageHelper.clearPage();
    }

    void member(long id)
    {
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(id, null, List.of(new SimpleGrantedAuthority("MEMBER"))));
    }

    void employee(String... permissions)
    {
        employeeAs(7L, permissions);
    }

    void employeeAs(long id, String... permissions)
    {
        SysUser user = new SysUser(id);
        LoginUser login = new LoginUser(id, 1L, user, Set.of(permissions));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(login, null));
    }
}
