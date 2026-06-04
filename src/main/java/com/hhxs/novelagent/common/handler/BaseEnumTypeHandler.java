package com.hhxs.novelagent.common.handler;

import com.hhxs.novelagent.common.entity.enums.BaseEnum;
import org.apache.ibatis.type.BaseTypeHandler;
import org.apache.ibatis.type.JdbcType;
import org.apache.ibatis.type.MappedTypes;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.sql.CallableStatement;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 通用 BaseEnum 类型处理器
 * <p>自动处理所有实现 {@link BaseEnum} 接口的枚举类型与数据库整数之间的转换。
 * 无需在每个枚举上添加 {@code @EnumValue} 注解，MyBatis-Plus 自动为所有
 * BaseEnum 子类匹配此处理器。</p>
 *
 * <p>使用方式：在 YML 中配置：</p>
 * <pre>{@code
 * mybatis-plus:
 *   type-handlers-package: com.hhxs.novelagent.common.handler
 * }</pre>
 *
 * @param <E> 具体枚举类型（必须同时继承 Enum 和实现 BaseEnum）
 * @author NovelAgent
 * @since 2026-06-04
 */
@MappedTypes(BaseEnum.class)
public class BaseEnumTypeHandler<E extends Enum<E> & BaseEnum> extends BaseTypeHandler<E> {

    /** 枚举类型 */
    private final Class<E> type;

    /**
     * 缓存各枚举类的 {@code of(Integer)} 反射方法，避免重复查找
     */
    private static final Map<Class<?>, Method> OF_METHOD_CACHE = new ConcurrentHashMap<>();

    /**
     * MyBatis 要求的构造函数
     *
     * @param type 枚举类型
     */
    public BaseEnumTypeHandler(Class<E> type) {
        if (type == null) {
            throw new IllegalArgumentException("Type argument cannot be null");
        }
        this.type = type;
    }

    // ==================== 写入参数（枚举 → 数据库 int） ====================

    @Override
    public void setNonNullParameter(PreparedStatement ps, int i, E parameter, JdbcType jdbcType)
            throws SQLException {
        ps.setInt(i, parameter.getValue());
    }

    // ==================== 读取结果集（数据库 int → 枚举） ====================

    @Override
    public E getNullableResult(ResultSet rs, String columnName) throws SQLException {
        int value = rs.getInt(columnName);
        return rs.wasNull() ? null : valueOf(type, value);
    }

    @Override
    public E getNullableResult(ResultSet rs, int columnIndex) throws SQLException {
        int value = rs.getInt(columnIndex);
        return rs.wasNull() ? null : valueOf(type, value);
    }

    @Override
    public E getNullableResult(CallableStatement cs, int columnIndex) throws SQLException {
        int value = cs.getInt(columnIndex);
        return cs.wasNull() ? null : valueOf(type, value);
    }

    // ==================== 内部方法：通过反射调用 of(Integer) ====================

    /**
     * 通过缓存反射调用枚举的 {@code of(Integer)} 静态方法将整数值转为枚举常量
     *
     * @param enumClass 枚举类型
     * @param value     数据库中的整数值
     * @return 对应的枚举常量，找不到时返回 {@code null}
     */
    private E valueOf(Class<E> enumClass, int value) {
        Method method = OF_METHOD_CACHE.computeIfAbsent(enumClass, clz -> {
            try {
                return clz.getMethod("of", Integer.class);
            } catch (NoSuchMethodException e) {
                throw new RuntimeException("枚举类 " + clz.getName() + " 缺少静态方法 of(Integer)", e);
            }
        });

        try {
            return enumClass.cast(method.invoke(null, value));
        } catch (IllegalAccessException | InvocationTargetException e) {
            throw new RuntimeException(
                    "调用 " + enumClass.getName() + ".of(" + value + ") 失败", e);
        }
    }
}
