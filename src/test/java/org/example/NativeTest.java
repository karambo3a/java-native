package org.example;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class NativeTest {
    private final String libraryPath = System.getProperty("example.library");

    interface ExampleLibrary {
        double calculate(int a, double b, float c);
        long identity64(long value);
        float half(float value);
        void store_value(int value);
        int read_value();

        @NativeName("calculate")
        double renamedCalculate(int a, double b, float c);
    }

    interface StandardLibrary {
        int abs(int value);
        int getpid();
    }

    interface MissingFunction {
        int missing_function();
    }

    interface UnsupportedParameter {
        double calculate(boolean a, double b, float c);
    }

    interface UnsupportedReturn {
        boolean read_value();
    }

    interface WithDefaultMethod {
        default int read_value() { return 0; }
    }

    interface WithStaticMethod {
        static int read_value() { return 0; }
    }

    @Test
    void rejectsDefaultMethod() {
        var error = assertThrows(IllegalArgumentException.class,
                () -> Native.load(libraryPath, WithDefaultMethod.class));
        assertTrue(error.getMessage().contains("only abstract native methods"));
        assertTrue(error.getMessage().contains("read_value"));
    }

    @Test
    void rejectsStaticMethod() {
        var error = assertThrows(IllegalArgumentException.class,
                () -> Native.load(libraryPath, WithStaticMethod.class));
        assertTrue(error.getMessage().contains("only abstract native methods"));
        assertTrue(error.getMessage().contains("read_value"));
    }

    @Test
    void callsFunctionsWithAllNumericTypes() {
        var library = Native.load(libraryPath, ExampleLibrary.class);

        assertEquals(16.0, library.calculate(2, 3.5, 4.0f));
        assertEquals(5_000_000_000L, library.identity64(5_000_000_000L));
        assertEquals(-1.25f, library.half(-2.5f));
    }

    @Test
    void callsVoidFunctionAndFunctionWithoutArguments() {
        var library = Native.load(libraryPath, ExampleLibrary.class);

        library.store_value(42);
        assertEquals(42, library.read_value());
        library.store_value(-7);
        assertEquals(-7, library.read_value());
    }

    @Test
    void usesNativeNameAnnotation() {
        var library = Native.load(libraryPath, ExampleLibrary.class);

        assertEquals(16.0, library.renamedCalculate(2, 3.5, 4.0f));
    }

    @Test
    void callsSeveralLibrariesRepeatedly() {
        String systemLibrary = System.getProperty("os.name").startsWith("Mac")
                ? "/usr/lib/libSystem.B.dylib" : "libc.so.6";
        var standard = Native.load(systemLibrary, StandardLibrary.class);
        var example = Native.load(libraryPath, ExampleLibrary.class);

        for (int i = 1; i <= 3; i++) {
            assertEquals(i, standard.abs(-i));
            assertEquals(i + 14.0, example.calculate(i, 3.5, 4.0f));
            assertEquals(ProcessHandle.current().pid(), standard.getpid());
        }
    }

    @Test
    void rejectsMissingLibrary(@TempDir Path directory) {
        String missingPath = directory.resolve("missing.dylib").toAbsolutePath().toString();
        var error = assertThrows(IllegalArgumentException.class,
                () -> Native.load(missingPath, ExampleLibrary.class));

        assertTrue(error.getMessage().contains("Cannot open library"));
        assertTrue(error.getMessage().contains(missingPath));
    }

    @Test
    void rejectsInvalidLibrary(@TempDir Path directory) throws IOException {
        Path invalidPath = Files.writeString(directory.resolve("invalid.dylib"), "not a library");
        String invalidLibrary = invalidPath.toAbsolutePath().toString();

        var error = assertThrows(IllegalArgumentException.class,
                () -> Native.load(invalidLibrary, ExampleLibrary.class));

        assertTrue(error.getMessage().contains("Cannot open library"));
        assertTrue(error.getMessage().contains(invalidLibrary));
    }

    @Test
    void rejectsMissingFunction() {
        var error = assertThrows(IllegalArgumentException.class,
                () -> Native.load(libraryPath, MissingFunction.class));

        assertTrue(error.getMessage().contains("missing_function"));
    }

    @Test
    void rejectsUnsupportedTypes() {
        var parameterError = assertThrows(IllegalArgumentException.class,
                () -> Native.load(libraryPath, UnsupportedParameter.class));
        assertTrue(parameterError.getMessage().contains("Unsupported native type: boolean"));

        var returnError = assertThrows(IllegalArgumentException.class,
                () -> Native.load(libraryPath, UnsupportedReturn.class));
        assertTrue(returnError.getMessage().contains("Unsupported native type: boolean"));
    }
}
