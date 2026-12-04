package com.solaris.backend.architecture;

import com.solaris.backend.BackendApplication;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

import java.io.IOException;
import java.lang.classfile.ClassFile;
import java.lang.classfile.constantpool.Utf8Entry;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class LayerBoundariesTest {
    private static final String BASE = "com/solaris/backend/";
    private static final List<String> PERSISTENCE = List.of(
            BASE + "repository/", "jakarta/persistence/", "java/sql/", "javax/sql/",
            "org/springframework/data/jpa/", "org/springframework/data/redis/",
            "org/springframework/jdbc/", "org/springframework/orm/");
    private static final List<String> WEB = List.of(
            BASE + "controller/", BASE + "command/", BASE + "security/JwtAuthenticationFilter",
            BASE + "security/SecurityErrorWriter", "jakarta/servlet/", "org/springframework/web/",
            "org/springframework/http/");

    @Test
    void entryPointsCannotBypassTheServiceLayer() throws IOException {
        for (String pattern : List.of("controller/**/*.class", "command/**/*.class",
                "security/JwtAuthenticationFilter.class", "config/SecurityConfig.class",
                "service/AlertMonitoringJob.class")) {
            assertNoDependencies(pattern, PERSISTENCE);
        }
    }

    @Test
    void servicesCannotDependOnWebAndCommandAdapters() throws IOException {
        assertNoDependencies("service/**/*.class", WEB);
    }

    private void assertNoDependencies(String pattern, List<String> forbiddenPrefixes) throws IOException {
        String classes = BackendApplication.class.getProtectionDomain().getCodeSource().getLocation().toExternalForm();
        var resources = new PathMatchingResourcePatternResolver().getResources(classes + BASE + pattern);
        assertThat(resources).as("Production classes scanned for %s", pattern).isNotEmpty()
                .allMatch(Resource::exists);

        var violations = new ArrayList<String>();
        for (var resource : resources) {
            var type = ClassFile.of().parse(resource.getContentAsByteArray());
            // The constant pool includes method calls, field descriptors and generic signatures.
            for (var entry : type.constantPool()) {
                if (entry instanceof Utf8Entry reference && forbiddenPrefixes.stream().anyMatch(prefix ->
                        reference.stringValue().startsWith(prefix) || reference.stringValue().contains("L" + prefix))) {
                    violations.add(type.thisClass().asInternalName() + " references " + reference.stringValue());
                }
            }
        }
        assertThat(violations).as("Forbidden layer dependencies for %s", pattern).isEmpty();
    }
}
