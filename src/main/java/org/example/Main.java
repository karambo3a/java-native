package org.example;

public class Main {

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

    static void main() {
        String libraryPath = System.getProperty("example.library");
        if (libraryPath == null || libraryPath.isBlank()) {
            throw new IllegalArgumentException(
                    "Set -Dexample.library=<library path> or use ./gradlew run"
            );
        }
        ExampleLibrary library = Native.load(libraryPath, ExampleLibrary.class);
        System.out.println(
                "calculate(2, 3.5, 4.0f) = "
                        + library.calculate(2, 3.5, 4.0f)
        );
        System.out.println(
                "renamedCalculate(2, 3.5, 4.0f) = "
                        + library.renamedCalculate(2, 3.5, 4.0f)
        );
        System.out.println(
                "identity64(5_000_000_000L) = "
                        + library.identity64(5_000_000_000L)
        );
        System.out.println(
                "half(-2.5f) = " + library.half(-2.5f)
        );
        library.store_value(42);
        System.out.println(
                "storeValue(42); readValue() = " + library.read_value()
        );

        String systemLibrary = System.getProperty("os.name").startsWith("Mac")
                ? "/usr/lib/libSystem.B.dylib" : "libc.so.6";
        var standard = Native.load(systemLibrary, StandardLibrary.class);
        System.out.println(
                "getpid() = " + standard.getpid()
        );
    }
}