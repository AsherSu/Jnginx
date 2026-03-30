package com.jnginx.config;

import org.yaml.snakeyaml.introspector.Property;
import org.yaml.snakeyaml.introspector.PropertyUtils;

/**
 * Converts snake_case YAML keys (e.g. worker_threads) to camelCase
 * Java property names (e.g. workerThreads) before delegating to the
 * standard SnakeYAML property lookup.
 */
public class SnakeCasePropertyUtils extends PropertyUtils {

    @Override
    public Property getProperty(Class<?> type, String name) {
        return super.getProperty(type, toCamelCase(name));
    }

    private static String toCamelCase(String snake) {
        if (!snake.contains("_")) {
            return snake;
        }
        StringBuilder sb = new StringBuilder(snake.length());
        boolean upper = false;
        for (int i = 0; i < snake.length(); i++) {
            char c = snake.charAt(i);
            if (c == '_') {
                upper = true;
            } else {
                sb.append(upper ? Character.toUpperCase(c) : c);
                upper = false;
            }
        }
        return sb.toString();
    }
}
