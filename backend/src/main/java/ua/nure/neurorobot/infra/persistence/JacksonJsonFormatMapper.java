package ua.nure.neurorobot.infra.persistence;

import java.lang.reflect.Type;
import org.hibernate.type.descriptor.WrapperOptions;
import org.hibernate.type.descriptor.java.JavaType;
import org.hibernate.type.format.FormatMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * Makes Hibernate read and write {@code jsonb} columns ({@code @JdbcTypeCode(SqlTypes.JSON)}) with Jackson 3, the
 * JSON library of the application. Registered through {@code hibernate.type.json_format_mapper} in
 * {@code application.yaml}. A {@code String} attribute holds JSON text and is passed through unchanged.
 */
public class JacksonJsonFormatMapper implements FormatMapper {

    private final JsonMapper jsonMapper;

    /** Used by Hibernate, which creates the mapper by class name. */
    public JacksonJsonFormatMapper() {
        this(JsonMapper.builder().build());
    }

    /**
     * @param jsonMapper mapper to use
     */
    public JacksonJsonFormatMapper(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T fromString(CharSequence charSequence, JavaType<T> javaType, WrapperOptions wrapperOptions) {
        Type type = javaType.getJavaType();
        if (type == String.class || type == Object.class) {
            return (T) charSequence.toString();
        }
        return jsonMapper.readValue(charSequence.toString(), jsonMapper.getTypeFactory().constructType(type));
    }

    @Override
    public <T> String toString(T value, JavaType<T> javaType, WrapperOptions wrapperOptions) {
        Type type = javaType.getJavaType();
        if (type == String.class || type == Object.class) {
            return (String) value;
        }
        return jsonMapper.writerFor(jsonMapper.getTypeFactory().constructType(type)).writeValueAsString(value);
    }
}
