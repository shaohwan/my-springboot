package com.demo.daniel.util;

import lombok.experimental.UtilityClass;

@UtilityClass
public class AppConstants {

    public static final Long REFRESH_EXPIRY_REMEMBER = 7L;

    public static final Long REFRESH_EXPIRY_NOT_REMEMBER = 1L;

    public static final String IP2REGION_DB_PATH = "classpath:ip2region.xdb";

    public static final String FILE_PREFIX = "my-upload/";

    public static final String USER_EXCEL = "user_excel";

    public static final String LOG_LOGIN_EXCEL = "log_Login_excel";

    public static final String DEFAULT_SHEET_NAME = "sheet1";

    public static final String BAR = "bar";

    /**
     * 图表展现形式,前端按这个选 echarts 系列配置
     */
    public static final String BAR_HORIZONTAL = "barH";

    public static final String LINE = "line";

    public static final String PIE = "pie";

    public static final String ROSE = "rose";

    public static final String GAUGE = "gauge";

    // 柱线组合,双 Y 轴用
    public static final String COMBO = "combo";

    public static final Integer RESULT_MESSAGE_LENGTH_LIMIT = 255;

    /**
     * 请求参数入库长度上限,富文本正文整段都在里面,不截会让日志表无限膨胀
     */
    public static final Integer REQUEST_PARAMETERS_LENGTH_LIMIT = 2000;

    /**
     * 日志表里仍是 varchar(255) 的字段统一按这个截,超长会被 MySQL 直接拒掉
     */
    public static final Integer LOG_TEXT_LENGTH_LIMIT = 255;
}
