package com.xh.bi.framework.config;

import com.baomidou.dynamic.datasource.DynamicRoutingDataSource;
import com.xh.bi.framework.datasource.DataSourceNames;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import javax.sql.DataSource;

import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class DynamicDataSourceSmokeTest {

    @Autowired
    private DataSource dataSource;

    @Test
    void registersMasterUserAndAuthDataSources() {
        DynamicRoutingDataSource routing = (DynamicRoutingDataSource) dataSource;
        assertTrue(routing.getDataSources().containsKey(DataSourceNames.MASTER));
        assertTrue(routing.getDataSources().containsKey(DataSourceNames.USER));
        assertTrue(routing.getDataSources().containsKey(DataSourceNames.AUTH));
    }
}
