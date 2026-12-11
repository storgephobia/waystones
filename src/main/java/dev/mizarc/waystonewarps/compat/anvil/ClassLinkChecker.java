package dev.mizarc.waystonewarps.compat.anvil;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Checks, without running any of its code, that everything a class file refers to still exists:
 * every class, field and method in its constant pool is resolved by reflection against the classes
 * that are loaded now. This is what turns "NoSuchMethodError on the first anvil click" into a clear
 * line at startup when Mojang or Paper rename something that {@link FixedAnvilInventoryImpl} uses.
 * <p>
 * Pure JDK on purpose (no NMS, no Bukkit), so it can be tested on its own. Nested classes of the
 * root (member, local and anonymous) are followed; other classes are only resolved, not read.
 * Access is checked for private and package-private members, protected is not.
 *
 * @since 1.9.2
 */
final class ClassLinkChecker {

    /** What a check found. {@code problems} are definite breaks; {@code unverified} could not be read. */
    static final class Report {
        final List<String> problems = new ArrayList<>();
        final List<String> unverified = new ArrayList<>();
    }

    private ClassLinkChecker() {}

    static Report check(Class<?> root) {
        Report report = new Report();
        ClassLoader loader = root.getClassLoader();
        String nestPrefix = root.getName() + "$";
        Map<String, Class<?>> resolved = new HashMap<>();
        Set<String> done = new HashSet<>();
        Deque<Class<?>> queue = new ArrayDeque<>();
        queue.add(root);

        while (!queue.isEmpty()) {
            Class<?> current = queue.poll();
            if (!done.add(current.getName())) continue;

            Pool pool;
            try {
                pool = readPool(current);
            } catch (IOException | RuntimeException exception) {
                report.unverified.add(current.getName() + ": " + exception);
                continue;
            }
            if (pool == null) {
                report.unverified.add(current.getName() + ": class file not readable");
                continue;
            }

            for (String internalName : pool.classNames()) {
                String name = internalName.replace('/', '.');
                Class<?> target = loadClass(name, loader, resolved, report);
                if (target != null && name.startsWith(nestPrefix)) queue.add(target);
            }
            for (Ref ref : pool.refs) {
                String owner = ref.owner.replace('/', '.');
                Class<?> target = loadClass(owner, loader, resolved, report);
                if (target == null) continue;
                String problem = ref.field
                        ? checkField(current, target, ref)
                        : checkMethod(current, target, ref);
                if (problem != null) report.problems.add(current.getName() + " -> " + problem);
            }
        }
        return report;
    }

    // ---------- resolution ----------

    private static Class<?> loadClass(String name, ClassLoader loader, Map<String, Class<?>> cache, Report report) {
        if (name.startsWith("[")) return null; // array types: their element class is a separate entry or a JDK class
        if (cache.containsKey(name)) return cache.get(name);
        Class<?> found = null;
        try {
            found = Class.forName(name, false, loader);
        } catch (ClassNotFoundException | LinkageError error) {
            report.problems.add("class " + name + " cannot be loaded (" + error.getClass().getSimpleName()
                    + ": " + error.getMessage() + ")");
        }
        cache.put(name, found);
        return found;
    }

    private static String checkField(Class<?> from, Class<?> owner, Ref ref) {
        for (Class<?> type : hierarchy(owner)) {
            for (Field field : declaredFields(type)) {
                if (field.getName().equals(ref.name) && descriptor(field.getType()).equals(ref.descriptor)) {
                    return accessProblem(from, type, field.getModifiers(), "field " + describe(ref));
                }
            }
        }
        return "field " + describe(ref) + " does not exist" + alternatives(owner, ref);
    }

    private static String checkMethod(Class<?> from, Class<?> owner, Ref ref) {
        if (owner.isArray()) return null;
        for (Class<?> type : hierarchy(owner)) {
            if (ref.name.equals("<init>")) {
                if (type != owner) continue;
                for (Constructor<?> constructor : declaredConstructors(type)) {
                    if (methodDescriptor(constructor.getParameterTypes(), void.class).equals(ref.descriptor)) {
                        return accessProblem(from, type, constructor.getModifiers(), "constructor " + describe(ref));
                    }
                }
                return "constructor " + describe(ref) + " does not exist" + alternatives(owner, ref);
            }
            for (Method method : declaredMethods(type)) {
                if (method.getName().equals(ref.name)
                        && methodDescriptor(method.getParameterTypes(), method.getReturnType()).equals(ref.descriptor)) {
                    return accessProblem(from, type, method.getModifiers(), "method " + describe(ref));
                }
            }
        }
        return "method " + describe(ref) + " does not exist" + alternatives(owner, ref);
    }

    /** What the owner has under that name now (its new signatures), so the warning says what to change to. */
    private static String alternatives(Class<?> owner, Ref ref) {
        List<String> found = new ArrayList<>();
        for (Class<?> type : hierarchy(owner)) {
            if (ref.field) {
                for (Field field : declaredFields(type)) {
                    if (field.getName().equals(ref.name)) found.add(descriptor(field.getType()));
                }
            } else if (ref.name.equals("<init>")) {
                if (type != owner) continue;
                for (Constructor<?> constructor : declaredConstructors(type)) {
                    found.add(methodDescriptor(constructor.getParameterTypes(), void.class)
                            + (Modifier.isPublic(constructor.getModifiers()) ? "" : " non-public"));
                }
            } else {
                for (Method method : declaredMethods(type)) {
                    if (method.getName().equals(ref.name)) {
                        found.add(methodDescriptor(method.getParameterTypes(), method.getReturnType()));
                    }
                }
            }
        }
        if (found.isEmpty()) return " (nothing with that name)" + (Modifier.isAbstract(owner.getModifiers()) ? "; the class is abstract" : "");
        return " (now: " + String.join(", ", found.subList(0, Math.min(found.size(), 6))) + ")";
    }

    private static String accessProblem(Class<?> from, Class<?> declaring, int modifiers, String what) {
        if (Modifier.isPublic(modifiers) || Modifier.isProtected(modifiers)) return null;
        if (Modifier.isPrivate(modifiers)) {
            return from.getNestHost() == declaring.getNestHost() ? null : what + " is private";
        }
        boolean samePackage = from.getPackageName().equals(declaring.getPackageName())
                && from.getClassLoader() == declaring.getClassLoader();
        return samePackage ? null : what + " is not accessible (package-private)";
    }

    /** The class, its superclasses, then every interface, then Object (interface refs may call Object methods). */
    private static List<Class<?>> hierarchy(Class<?> start) {
        List<Class<?>> out = new ArrayList<>();
        Set<Class<?>> seen = new HashSet<>();
        Deque<Class<?>> queue = new ArrayDeque<>();
        for (Class<?> type = start; type != null; type = type.getSuperclass()) queue.add(type);
        while (!queue.isEmpty()) {
            Class<?> type = queue.poll();
            if (!seen.add(type)) continue;
            out.add(type);
            for (Class<?> parent : type.getInterfaces()) queue.add(parent);
        }
        if (seen.add(Object.class)) out.add(Object.class);
        return out;
    }

    // Reading members resolves every type in their signatures. A type that is gone throws here;
    // that is reported as "cannot be inspected" instead of crashing the whole check.
    private static Field[] declaredFields(Class<?> type) {
        try { return type.getDeclaredFields(); } catch (LinkageError error) { return new Field[0]; }
    }

    private static Method[] declaredMethods(Class<?> type) {
        try { return type.getDeclaredMethods(); } catch (LinkageError error) { return new Method[0]; }
    }

    private static Constructor<?>[] declaredConstructors(Class<?> type) {
        try { return type.getDeclaredConstructors(); } catch (LinkageError error) { return new Constructor<?>[0]; }
    }

    // ---------- descriptors ----------

    private static String describe(Ref ref) {
        return ref.owner.replace('/', '.') + "." + ref.name + " " + ref.descriptor;
    }

    static String descriptor(Class<?> type) {
        if (type.isArray()) return "[" + descriptor(type.getComponentType());
        if (type == void.class) return "V";
        if (type == int.class) return "I";
        if (type == long.class) return "J";
        if (type == boolean.class) return "Z";
        if (type == byte.class) return "B";
        if (type == char.class) return "C";
        if (type == short.class) return "S";
        if (type == float.class) return "F";
        if (type == double.class) return "D";
        return "L" + type.getName().replace('.', '/') + ";";
    }

    static String methodDescriptor(Class<?>[] parameters, Class<?> returns) {
        StringBuilder builder = new StringBuilder("(");
        for (Class<?> parameter : parameters) builder.append(descriptor(parameter));
        return builder.append(')').append(descriptor(returns)).toString();
    }

    // ---------- class file reading ----------

    private static final class Ref {
        final boolean field;
        final String owner;
        final String name;
        final String descriptor;

        Ref(boolean field, String owner, String name, String descriptor) {
            this.field = field;
            this.owner = owner;
            this.name = name;
            this.descriptor = descriptor;
        }
    }

    private static final class Pool {
        final Set<String> classes = new HashSet<>();
        final List<Ref> refs = new ArrayList<>();

        Set<String> classNames() {
            return classes;
        }
    }

    /** Reads the constant pool of a class file; null when the class file cannot be found. */
    private static Pool readPool(Class<?> type) throws IOException {
        String resource = type.getName().replace('.', '/') + ".class";
        ClassLoader loader = type.getClassLoader();
        InputStream stream = loader == null ? ClassLoader.getSystemResourceAsStream(resource)
                : loader.getResourceAsStream(resource);
        if (stream == null) return null;

        try (DataInputStream in = new DataInputStream(stream)) {
            if (in.readInt() != 0xCAFEBABE) throw new IOException("not a class file");
            in.readUnsignedShort();
            in.readUnsignedShort();
            int count = in.readUnsignedShort();

            String[] utf8 = new String[count];
            int[] classNameIndex = new int[count];
            int[][] memberRef = new int[count][];   // {isField(0/1), classIndex, nameAndTypeIndex}
            int[][] nameAndType = new int[count][]; // {nameIndex, descriptorIndex}

            for (int index = 1; index < count; index++) {
                int tag = in.readUnsignedByte();
                switch (tag) {
                    case 1: utf8[index] = in.readUTF(); break;
                    case 3: case 4: in.readInt(); break;
                    case 5: case 6: in.readLong(); index++; break;
                    case 7: classNameIndex[index] = in.readUnsignedShort(); break;
                    case 8: case 16: case 19: case 20: in.readUnsignedShort(); break;
                    case 9: case 10: case 11:
                        memberRef[index] = new int[] {tag == 9 ? 1 : 0, in.readUnsignedShort(), in.readUnsignedShort()};
                        break;
                    case 12: nameAndType[index] = new int[] {in.readUnsignedShort(), in.readUnsignedShort()}; break;
                    case 15: in.readUnsignedByte(); in.readUnsignedShort(); break;
                    case 17: case 18: in.readUnsignedShort(); in.readUnsignedShort(); break;
                    default: throw new IOException("unknown constant pool tag " + tag);
                }
            }

            Pool pool = new Pool();
            for (int index = 1; index < count; index++) {
                if (classNameIndex[index] != 0) {
                    String name = utf8[classNameIndex[index]];
                    if (name.startsWith("[")) {
                        // Array class: only the element class matters, and only for object arrays.
                        int dims = name.lastIndexOf('[') + 1;
                        if (name.charAt(dims) == 'L') pool.classes.add(name.substring(dims + 1, name.length() - 1));
                    } else {
                        pool.classes.add(name);
                    }
                }
                int[] member = memberRef[index];
                if (member != null) {
                    int[] nt = nameAndType[member[2]];
                    String owner = utf8[classNameIndex[member[1]]];
                    if (nt == null || owner == null || owner.startsWith("[")) continue;
                    pool.refs.add(new Ref(member[0] == 1, owner, utf8[nt[0]], utf8[nt[1]]));
                }
            }
            return pool;
        }
    }
}
