package tw.com.c_trec.rtmr.compat.script;

import groovy.lang.GroovyClassLoader;
import org.codehaus.groovy.ast.ClassHelper;
import org.codehaus.groovy.control.ClassNodeResolver;
import org.codehaus.groovy.control.CompilationUnit;
import org.codehaus.groovy.control.CompilerConfiguration;

import java.security.CodeSource;

/**
 * {@code groovy.lang.GroovyClassLoader} as pack scripts get it (class alias, see {@link LegacyMappings}): Groovy source
 * compiled by a pack script sees the legacy class names the script itself sees. port (user decision 2026-12-05): the
 * CR400AF-2001 JS pack (26.11.14) compiles three Groovy classes with {@code new GroovyClassLoader(loader).parseClass(src)}
 * (vertex math, and render batches that draw with LWJGL2 client arrays, VBOs and display lists); without the Groovy
 * runtime its body was not drawn, only the bogies.
 * <p>
 * Groovy compiles against real classes, not through the Nashorn class lookup, so every compilation unit of this loader
 * (all {@code parseClass} overloads go through {@link #createCompilationUnit}) gets a class resolver that answers the
 * names of {@link LegacyClassAliases} first: {@code org.lwjgl.opengl.GL11} / {@code GL13} / {@code GL15} resolve to the
 * legacy GL layer's classes (tw.com.c_trec.rtmr.ngtlib.renderer.compat), and the compiled bytecode calls those. Real
 * LWJGL3 legacy GL (glVertexPointer, glPushClientAttrib, glNewList ...) has no function in the 1.20.1 core profile and
 * aborts the JVM. A compile error is thrown to the calling script like any other script error (reported once, the game
 * goes on). {@code .groovy} model scripts stay unsupported ({@code jp.apple.appleextended.script.ScriptLoader}).
 */
public class LegacyGroovyClassLoader extends GroovyClassLoader {
    public LegacyGroovyClassLoader() {
        super(LegacyGroovyClassLoader.class.getClassLoader());
    }

    public LegacyGroovyClassLoader(ClassLoader parent) {
        super(parent);
    }

    public LegacyGroovyClassLoader(GroovyClassLoader parent) {
        super(parent);
    }

    public LegacyGroovyClassLoader(ClassLoader parent, CompilerConfiguration config) {
        super(parent, config);
    }

    public LegacyGroovyClassLoader(ClassLoader parent, CompilerConfiguration config, boolean useConfigurationClasspath) {
        super(parent, config, useConfigurationClasspath);
    }

    @Override
    protected CompilationUnit createCompilationUnit(CompilerConfiguration config, CodeSource source) {
        CompilationUnit unit = super.createCompilationUnit(config, source);
        unit.setClassNodeResolver(new AliasResolver());
        return unit;
    }

    /**
     * Legacy names first; the class node is made from the alias target class itself (not read from its class file:
     * the compat GL11 extends org.lwjgl.opengl.GL11, which as a name would resolve to the compat class again).
     */
    private static final class AliasResolver extends ClassNodeResolver {
        @Override
        public LookupResult findClassNode(String name, CompilationUnit compilationUnit) {
            Class<?> alias = LegacyClassAliases.resolve(name);
            if (alias != null) return new LookupResult(null, ClassHelper.make(alias));
            return super.findClassNode(name, compilationUnit);
        }
    }
}
