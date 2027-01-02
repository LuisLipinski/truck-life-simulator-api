package com.luislipinski.trucklife.shared.error;

import java.util.Map;
import org.springframework.http.HttpStatus;

public class ApiProblemException extends RuntimeException {

    private final HttpStatus status;
    private final String code;
    private final String title;
    private final transient Map<String, Object> properties;

    public ApiProblemException(HttpStatus status, String code, String title, String detail) {
        this(status, code, title, detail, Map.of());
    }

    public ApiProblemException(
            HttpStatus status,
            String code,
            String title,
            String detail,
            Map<String, Object> properties
    ) {
        super(detail);
        this.status = status;
        this.code = code;
        this.title = title;
        this.properties = Map.copyOf(properties);
    }

    public HttpStatus status() {
        return status;
    }

    public String code() {
        return code;
    }

    public String title() {
        return title;
    }

    /** Extra facts about the problem that a client can show, such as the highest amount allowed. */
    public Map<String, Object> properties() {
        return properties == null ? Map.of() : properties;
    }
}
