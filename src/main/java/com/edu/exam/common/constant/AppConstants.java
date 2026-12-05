package com.edu.exam.common.constant;

/**
 * Chứa các hằng số dùng chung trong toàn bộ ứng dụng.
 */
public final class AppConstants {

    private AppConstants() {
    }

    public static final String API_V1_PREFIX = "/api/v1";

    public static final String REQUEST_ID_HEADER = "X-Request-Id";
    public static final String AUTHORIZATION_HEADER = "Authorization";
    public static final String BEARER_PREFIX = "Bearer ";

    public static final int DEFAULT_PAGE = 0;
    public static final int DEFAULT_SIZE = 20;
    public static final int MAX_SIZE = 100;
    public static final String DEFAULT_SORT_BY = "createdAt";
    public static final String DEFAULT_SORT_DIRECTION = "DESC";

    public static final String UTC_ZONE = "UTC";
}
