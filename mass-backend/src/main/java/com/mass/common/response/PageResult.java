package com.mass.common.response;

import java.util.List;

/** 统一分页响应，包含页码、页大小、总数和当前页数据。 */
public record PageResult<T>(int page, int pageSize, int total, List<T> items) {}
