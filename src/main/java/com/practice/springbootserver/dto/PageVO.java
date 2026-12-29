package com.practice.springbootserver.dto;

import java.util.List;

/** 简单分页返回结构 */
public record PageVO<T>(long total, List<T> list) {
}
