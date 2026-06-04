package com.hhxs.novelagent.common.handler.jsonb;

import org.apache.ibatis.type.BaseTypeHandler;
import org.apache.ibatis.type.JdbcType;

import java.sql.CallableStatement;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;

/**
 * PostgreSQL jsonb 类型处理器
 * <p>通过 JDBC {@link Types#OTHER} 将 Java String 写入 PostgreSQL {@code jsonb} 列，
 * 驱动会根据目标列类型自动转换，避免 {@code varchar → jsonb} 类型不匹配。</p>
 *
 * <p>本类不在 {@code type-handlers-package} 扫描范围（在子包 {@code handler.jsonb}），
 * 仅通过 {@code @TableField(typeHandler = JsonbTypeHandler.class)} 按需声明使用，
 * 不会影响其他 String 列的读写。</p>
 *
 * @author NovelAgent
 * @since 2026-06-04
 */
public class JsonbTypeHandler extends BaseTypeHandler<String> {

    @Override
    public void setNonNullParameter(PreparedStatement ps, int i, String parameter, JdbcType jdbcType)
            throws SQLException {
        // Types.OTHER 告诉 PostgreSQL JDBC 驱动按列的原始类型（jsonb）处理参数
        ps.setObject(i, parameter, Types.OTHER);
    }

    @Override
    public String getNullableResult(ResultSet rs, String columnName) throws SQLException {
        return rs.getString(columnName);
    }

    @Override
    public String getNullableResult(ResultSet rs, int columnIndex) throws SQLException {
        return rs.getString(columnIndex);
    }

    @Override
    public String getNullableResult(CallableStatement cs, int columnIndex) throws SQLException {
        return cs.getString(columnIndex);
    }
}
