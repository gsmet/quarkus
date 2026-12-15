package io.quarkus.deployment.index;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

import org.jboss.jandex.ClassInfo;
import org.jboss.jandex.Index;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.quarkus.paths.OpenPathTree;
import io.quarkus.paths.PathTree;

public class IndexingUtilTest {

    private static final String CLASS_RESOURCE = IndexingUtilTest.class.getName().replace('.', '/') + ".class";
    // a service descriptor is named after the service interface, and `demo.class` is a valid binary name
    private static final String SERVICE_DESCRIPTOR = "META-INF/services/demo.class";
    private static final String VERSIONED_CLASS_RESOURCE = "META-INF/versions/9/" + CLASS_RESOURCE;

    @TempDir
    Path tempDir;

    @Test
    public void classFiles() {
        assertThat(IndexingUtil.isClassFile("Foo.class")).isTrue();
        assertThat(IndexingUtil.isClassFile("org/acme/Foo.class")).isTrue();
        assertThat(IndexingUtil.isClassFile("org/acme/META-INF/Foo.class")).isTrue();
        assertThat(IndexingUtil.isClassFile("META-INF/versions/9/org/acme/Foo.class")).isTrue();

        assertThat(IndexingUtil.isClassFile("")).isFalse();
        assertThat(IndexingUtil.isClassFile("org/acme/Foo.properties")).isFalse();
        assertThat(IndexingUtil.isClassFile("META-INF/services/demo.class")).isFalse();
        assertThat(IndexingUtil.isClassFile("META-INF/demo.class")).isFalse();
    }

    @Test
    public void indexDirectoryIgnoresMetaInfResources() throws IOException {
        Path dir = tempDir.resolve("classes");
        try (InputStream classContent = classContent()) {
            Path classFile = dir.resolve(CLASS_RESOURCE);
            Files.createDirectories(classFile.getParent());
            Files.copy(classContent, classFile);
        }
        try (InputStream classContent = classContent()) {
            Path versionedClassFile = dir.resolve(VERSIONED_CLASS_RESOURCE);
            Files.createDirectories(versionedClassFile.getParent());
            Files.copy(classContent, versionedClassFile);
        }
        Path serviceDescriptor = dir.resolve(SERVICE_DESCRIPTOR);
        Files.createDirectories(serviceDescriptor.getParent());
        Files.writeString(serviceDescriptor, "demo.Impl\n");

        try (OpenPathTree tree = PathTree.ofDirectoryOrArchive(dir).open()) {
            assertIndexed(IndexingUtil.indexTree(tree, null));
        }
    }

    @Test
    public void indexJarIgnoresMetaInfResources() throws IOException {
        Path jar = tempDir.resolve("test.jar");
        try (OutputStream out = Files.newOutputStream(jar); JarOutputStream jarOut = new JarOutputStream(out)) {
            jarOut.putNextEntry(new JarEntry(SERVICE_DESCRIPTOR));
            jarOut.write("demo.Impl\n".getBytes(StandardCharsets.UTF_8));
            jarOut.closeEntry();
            jarOut.putNextEntry(new JarEntry(CLASS_RESOURCE));
            try (InputStream classContent = classContent()) {
                classContent.transferTo(jarOut);
            }
            jarOut.closeEntry();
        }

        assertIndexed(IndexingUtil.indexJar(jar));
        try (OpenPathTree tree = PathTree.ofDirectoryOrArchive(jar).open()) {
            assertIndexed(IndexingUtil.indexTree(tree, null));
        }
    }

    private static void assertIndexed(Index index) {
        assertThat(index.getKnownClasses()).extracting(ClassInfo::name)
                .extracting(Object::toString)
                .containsExactly(IndexingUtilTest.class.getName());
    }

    private static InputStream classContent() {
        return IndexingUtilTest.class.getClassLoader().getResourceAsStream(CLASS_RESOURCE);
    }
}
