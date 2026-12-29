import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.security.ProtectionDomain;
import java.util.*;
import jdk.internal.org.objectweb.asm.*;
import jdk.internal.org.objectweb.asm.commons.*;
import static jdk.internal.org.objectweb.asm.Opcodes.*;

/** Stress diagnostic only. Widen the interval after close and before FontManager clears the map. */
public final class FontProbe {
    public static void premain(String args, Instrumentation instrumentation) {
        // Limit the two exports to this probe's own module.
        var access = Set.of(FontProbe.class.getModule());
        instrumentation.redefineModule(Object.class.getModule(), Set.of(),
            Map.of("jdk.internal.org.objectweb.asm", access,
                   "jdk.internal.org.objectweb.asm.commons", access),
            Map.of(), Set.of(), Map.of());
        instrumentation.addTransformer(new Observe());
        System.err.println("[FontProbe] installed");
    }

    static final class Observe implements ClassFileTransformer {
        static final String ROOT = "net/minecraft/client/gui/font/";
        static final String MANAGER = ROOT + "FontManager", SET = ROOT + "FontSet";

        public byte[] transform(ClassLoader loader, String owner, Class<?> type,
                                ProtectionDomain domain, byte[] bytes) {
            boolean mgr = MANAGER.equals(owner);
            if (!mgr && !SET.equals(owner)) return null;
            try {
                ClassReader reader = new ClassReader(bytes);
                ClassWriter out = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
                int[] hooks = new int[4];
                reader.accept(new ClassVisitor(ASM8, out) {
                    public void visitEnd() {}
                    public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                        var delegate = super.visitMethod(access, name, desc, sig, ex);
                        boolean apply = mgr && name.equals("apply") && desc.endsWith(")V");
                        boolean lookup = mgr && name.equals("getFontSetCached");
                        boolean close = !mgr && name.equals("close") && desc.equals("()V");
                        boolean hit = !mgr && name.equals("getGlyph") && desc.startsWith("(I)");
                        boolean bake = !mgr && name.equals("computeBakedGlyph") && desc.startsWith("(I)");
                        if (!(apply || lookup || close || hit || bake)) return delegate;
                        return new MethodVisitor(ASM8, delegate) {
                            void field(String f, String d) {
                                mv.visitVarInsn(ALOAD, 0);
                                mv.visitFieldInsn(GETFIELD, owner, f, d);
                            }
                            void trace(String f, String d) {
                                mv.visitMethodInsn(INVOKESTATIC, owner, f, d, false);
                            }
                            public void visitCode() {
                                super.visitCode();
                                if (lookup) {
                                    trace("fpAccess","()V");
                                } else if (apply) {
                                    hooks[0]++;
                                    field("fontSets","Ljava/util/Map;");
                                    trace("fpBegin","(Ljava/util/Map;)V");
                                } else if (close) {
                                    hooks[0]++;
                                    mv.visitVarInsn(ALOAD,0);
                                    mv.visitInsn(ICONST_1);
                                    mv.visitFieldInsn(PUTFIELD, owner, "fpClosed","Z");
                                } else if (hit || bake) {
                                    hooks[hit?1:2]++;
                                    mv.visitVarInsn(ALOAD,0);
                                    mv.visitVarInsn(ILOAD,1);
                                    mv.visitInsn(bake ? ICONST_1 : ICONST_0);
                                    field("name","Lnet/minecraft/resources/ResourceLocation;");
                                    mv.visitMethodInsn(INVOKESPECIAL, owner, "fpCheck", "(IZLjava/lang/Object;)V",false);
                                }
                            }
                            public void visitFieldInsn(int op, String target, String f, String d) {
                                boolean store = op == PUTFIELD && target.equals(owner) && f.equals("lastFontSetCache");
                                if (store && lookup) mv.visitInsn(DUP_X1);
                                super.visitFieldInsn(op,target,f,d);
                                if (store && lookup) {
                                    hooks[1]++;
                                    mv.visitVarInsn(ALOAD,1);
                                    trace("fpWrite","(Ljava/lang/Object;Ljava/lang/Object;)V");
                                } else if (store && apply) {
                                    hooks[2]++;
                                    mv.visitInsn(ICONST_1);
                                    mv.visitFieldInsn(PUTSTATIC, owner, "fpPhase","I");
                                }
                            }
                            public void visitMethodInsn(int op, String target, String f, String d, boolean itf) {
                                if (apply && target.equals("java/util/Map") && f.equals("clear")) {
                                    trace("fpStress","()V");
                                }
                                super.visitMethodInsn(op,target,f,d,itf);
                                if (apply && target.equals("java/util/Map") && f.equals("clear")) {
                                    mv.visitInsn(ICONST_2);
                                    mv.visitFieldInsn(PUTSTATIC, owner, "fpPhase","I");
                                }
                                if (apply && f.equals("endTick")) {
                                    hooks[3]++;
                                    field("lastFontSetCache","L"+SET+";");
                                    field("missingFontSet","L"+SET+";");
                                    field("fontSets","Ljava/util/Map;");
                                    trace("fpEnd","(Ljava/lang/Object;Ljava/lang/Object;Ljava/util/Map;)V");
                                }
                            }
                        };
                    }
                },0);
                // Insert self-contained JDK-only tracing helpers in the target class.
                // No game class loader access to the agent is required.
                String helper = mgr ? "CacheTrace" : "GlyphTrace";
                try (var stream = FontProbe.class.getResourceAsStream("/" + helper + ".class")) {
                    var inject = new ClassVisitor(ASM8, out) {
                        public void visit(int v, int a, String n, String s, String p, String[] i) {}
                        public void visitEnd() {}
                        public MethodVisitor visitMethod(int a, String n, String d, String s, String[] e) {
                            return n.startsWith("fp") ? super.visitMethod(a,n,d,s,e) : null;
                        }
                    };
                    new ClassReader(stream).accept(new ClassRemapper(inject, new SimpleRemapper(helper, owner)),
                                                   ClassReader.SKIP_DEBUG);
                }
                out.visitEnd();
                if (!Arrays.equals(hooks, new int[]{1,1,1,mgr?1:0}))
                    throw new IllegalStateException("Unexpected hook count " + Arrays.toString(hooks));
                byte[] result = out.toByteArray();
                System.err.println("[FontProbe] observing " + owner + " " + Arrays.toString(hooks));
                return result;
            } catch (Throwable failure) {
                System.err.println("[FontProbe] SKIPPED " + owner + ": " + failure);
                failure.printStackTrace();
                return null;
            }
        }
    }
}

class CacheTrace {
    private static volatile int fpPhase, fpCycle, fpSamples;
    private static volatile java.util.Set<String> fpThreads;
    private static void fpStress() {
        if (fpCycle > 1) {
            System.err.println("[FontProbe] stress cycle=" + fpCycle + " pause=150ms before Map.clear");
            java.util.concurrent.locks.LockSupport.parkNanos(150_000_000L);
        }
    }
    private static void fpAccess() {
        Thread caller=Thread.currentThread();
        var names=fpThreads;
        if (names==null || caller==fpRender || names.size()>=20) return;
        if(names.add(caller.getName()))
            new Throwable("[FontProbe] lookup cycle="+fpCycle+" thread="+caller.getName()+" phase="+fpPhase).printStackTrace(System.err);
    }
    private static volatile Thread fpRender;
    private static volatile Map<?,?> fpPrevious;
    private static String fpId(Object set) {
        return Integer.toHexString(System.identityHashCode(set));
    }
    private static void fpBegin(Map<?,?> sets) {
        fpCycle++;
        fpSamples = 0;
        fpRender = Thread.currentThread();
        fpThreads = java.util.concurrent.ConcurrentHashMap.newKeySet();
        fpPrevious = new HashMap<>(sets);
        fpPhase = -1;
    }
    private static void fpWrite(Object set, Object key) {
        int phase = fpPhase;
        var thread = Thread.currentThread();
        if (phase == 0 && thread == fpRender) return;
        Map<?,?> old = fpPrevious;
        boolean prior = old != null && old.get(key) == set;
        if (fpSamples++ >= 4 && !prior) return;
        new Throwable("[FontProbe] write cycle=" + fpCycle + " phase=" + phase + " thread=" + thread.getName()
            + " key=" + key + " set=" + fpId(set) + " prior=" + prior).printStackTrace(System.err);
    }
    private static void fpEnd(Object cache, Object missing, Map<?,?> sets) {
        fpPhase = 0;
        Map<?,?> old = fpPrevious;
        fpPrevious = null;
        String state = cache == null ? "EMPTY" : cache == missing ? "MISSING" :
            sets.containsValue(cache) ? "LIVE" : old.containsValue(cache) ? "CLOSED" : "DETACHED";
        String key = "-";
        if (cache != null) {
            for (var entry : old.entrySet()) if (entry.getValue() == cache) key = entry.getKey().toString();
            for (var entry : sets.entrySet()) if (entry.getValue() == cache) key = entry.getKey().toString();
        }
        System.err.println("[FontProbe] apply cycle=" + fpCycle + " thread=" + Thread.currentThread().getName()
            + " state=" + state + " set=" + fpId(cache) + " key=" + key + " sets=" + sets.size());
    }
}

class GlyphTrace {
    private volatile boolean fpClosed;
    private boolean fpHit, fpBaked;
    private void fpCheck(int code, boolean bake, Object name) {
        if (!fpClosed || (bake ? fpBaked : fpHit)) return;
        if (bake) fpBaked = true;
        else fpHit = true;
        new Throwable("[FontProbe] CLOSED " + (bake ? "bake" : "getGlyph") + " font=" + name
            + " set=" + Integer.toHexString(System.identityHashCode(this)) + " codepoint=" + code
            + " thread=" + Thread.currentThread().getName()).printStackTrace(System.err);
    }
}
