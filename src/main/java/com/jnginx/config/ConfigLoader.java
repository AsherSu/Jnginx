package com.jnginx.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.Constructor;
import org.yaml.snakeyaml.introspector.BeanAccess;

import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;

public class ConfigLoader {
    private static final Logger log = LoggerFactory.getLogger(ConfigLoader.class);

    public static JnginxConfig load(String path) {
        Yaml yaml = buildYaml();
        try (InputStream in = openStream(path)) {
            JnginxConfig config = yaml.load(in);
            if (config == null) {
                config = new JnginxConfig();
            }
            validate(config);
            log.info("Configuration loaded from {}", path);
            return config;
        } catch (IOException e) {
            throw new RuntimeException("Failed to load config: " + path, e);
        }
    }

    private static Yaml buildYaml() {
        Constructor constructor = new Constructor(JnginxConfig.class, new org.yaml.snakeyaml.LoaderOptions());
        constructor.getPropertyUtils().setSkipMissingProperties(true);
        constructor.getPropertyUtils().setBeanAccess(BeanAccess.FIELD);
        Yaml yaml = new Yaml(constructor);
        return yaml;
    }

    private static InputStream openStream(String path) throws IOException {
        // Try as file path first, then classpath
        try {
            return new FileInputStream(path);
        } catch (IOException e) {
            InputStream is = ConfigLoader.class.getClassLoader().getResourceAsStream(path);
            if (is != null) {
                return is;
            }
            throw e;
        }
    }

    private static void validate(JnginxConfig config) {
        if (config.getServers() == null || config.getServers().isEmpty()) {
            log.warn("No server blocks defined in configuration");
        }
        config.getServers().forEach(server -> {
            if (server.getLocations() == null || server.getLocations().isEmpty()) {
                log.warn("Server block on port {} has no locations", server.getListen());
            }
        });
    }
}
