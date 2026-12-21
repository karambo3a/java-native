package org.example;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;

import static java.lang.foreign.ValueLayout.JAVA_DOUBLE;
import static java.lang.foreign.ValueLayout.JAVA_FLOAT;
import static java.lang.foreign.ValueLayout.JAVA_INT;
import static java.lang.foreign.ValueLayout.JAVA_LONG;

public final class Native {

    private static final Map<Class<?>, ValueLayout> TO_LAYOUT = Map.of(
            int.class, JAVA_INT,
            long.class, JAVA_LONG,
            double.class, JAVA_DOUBLE,
            float.class, JAVA_FLOAT
    );

    private Native() {
    }

    public static <T> T load(String name, Class<T> clazz) {
        if (!clazz.isInterface()) {
            throw new IllegalArgumentException("argument clazz must be interface");
        }

        Arena arena = Arena.ofAuto();
        SymbolLookup library = SymbolLookup.libraryLookup(name, arena);
        return createProxy(clazz, arena, library);
    }

    private static <T> T createProxy(Class<T> clazz, Arena arena, SymbolLookup library) {
        NativeInvocationHandler handler = new NativeInvocationHandler(arena, collectMethods(clazz, library));
        Object proxy = Proxy.newProxyInstance(clazz.getClassLoader(), new Class<?>[]{clazz}, handler);
        return clazz.cast(proxy);
    }

    private static Map<Method, MethodHandle> collectMethods(Class<?> clazz, SymbolLookup library) {
        Map<Method, MethodHandle> handles = new HashMap<>();
        Linker linker = Linker.nativeLinker();
        for (var method : clazz.getMethods()) {
            if (Modifier.isStatic(method.getModifiers()) || method.isDefault()) {
                throw new IllegalArgumentException(
                        "Native interface must contain only abstract native methods: " + method.getName()
                );
            }
            FunctionDescriptor functionDescriptor = functionDescriptor(method);
            String name = nativeNameOf(method);
            MemorySegment address = library.find(name)
                    .orElseThrow(() -> new IllegalArgumentException("Native function not found: " + name));
            MethodHandle methodHandle = linker.downcallHandle(address, functionDescriptor);
            handles.put(method, methodHandle);
        }

        return handles;
    }

    private static FunctionDescriptor functionDescriptor(Method method) {
        Class<?> returnType = method.getReturnType();
        Class<?>[] parameterTypes = method.getParameterTypes();
        ValueLayout[] argLayouts = new ValueLayout[parameterTypes.length];
        for (int i = 0; i < parameterTypes.length; ++i) {
            argLayouts[i] = layoutOf(parameterTypes[i]);
        }

        if (returnType == void.class) {
            return FunctionDescriptor.ofVoid(argLayouts);
        }

        return FunctionDescriptor.of(layoutOf(returnType), argLayouts);
    }

    private static ValueLayout layoutOf(Class<?> type) {
        ValueLayout layout = TO_LAYOUT.get(type);
        if (layout == null) {
            throw new IllegalArgumentException("Unsupported native type: " + type.getTypeName());
        }
        return layout;
    }

    private static String nativeNameOf(Method method) {
        NativeName annotation = method.getAnnotation(NativeName.class);
        return annotation == null ? method.getName() : annotation.value();
    }

    private record NativeInvocationHandler(Arena arena,
                                           Map<Method, MethodHandle> methods) implements InvocationHandler {

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
            if (method.getDeclaringClass() != Object.class) {
                return methods.get(method).invokeWithArguments(args);
            }

            return switch (method.getName()) {
                case "toString" -> "NativeProxy@" + Integer.toHexString(
                        System.identityHashCode(proxy));
                case "hashCode" -> System.identityHashCode(proxy);
                case "equals" -> proxy == args[0];
                default -> throw new IllegalStateException("Unexpected Object method: " + method);
            };
        }
    }
}

