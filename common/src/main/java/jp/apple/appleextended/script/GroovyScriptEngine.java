package jp.apple.appleextended.script;

import tw.com.c_trec.rtmr.appleextended.script.GroovyScriptSelfTest;

import groovy.lang.GroovyClassLoader;
import jp.ngt.ngtlib.io.NGTFileLoader;
import jp.ngt.ngtlib.io.NGTLog;
import tw.com.c_trec.rtmr.compat.script.GroovyLegacyNames;
import jp.ngt.rtm.modelpack.ModelPackManager;
import org.codehaus.groovy.jsr223.GroovyScriptEngineImpl;

import javax.script.ScriptEngine;
import java.io.File;
import java.net.URL;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class GroovyScriptEngine {

    /**
     * port: parent of every pack GroovyClassLoader (1.12.2: GroovyScriptEngine.class.getClassLoader()). It answers
     * the legacy class names of the Nashorn alias table first, so Groovy scripts written for 1.12.2 compile.
     */
    private static final ClassLoader PARENT = GroovyLegacyNames.aliasLoader(GroovyScriptEngine.class.getClassLoader());

    private static final Map<String, GroovyClassLoader> LOADER_CACHE =
            new ConcurrentHashMap<>();

    private GroovyScriptEngine() {
    }

    public static ScriptEngine getEngineForScript(String scriptPath) {
        // port: legacy (1.7.10 / 1.12.2) member names for Groovy scripts, see GroovyLegacyNames (here, not in a static
        // initializer: clearCache runs after every model load and must not start the Groovy runtime for JS-only packs)
        GroovyLegacyNames.install();
        GroovyClassLoader gcl = resolveClassLoader(scriptPath);
        return new GroovyScriptEngineImpl(gcl);
    }

    /** port (self-test): an engine with the pack loader setup but no pack root (GroovyScriptSelfTest) */
    public static ScriptEngine newEngineWithoutPack() {
        GroovyLegacyNames.install();
        return new GroovyScriptEngineImpl(new GroovyClassLoader(PARENT));
    }

    public static void clearCache() {
        for (GroovyClassLoader gcl : LOADER_CACHE.values()) {
            try {
                gcl.close();
            } catch (Exception e) {
                NGTLog.debug("[GroovyScriptEngine] Failed to close GroovyClassLoader: " + e.getMessage());
            }
        }
        LOADER_CACHE.clear();
        NGTLog.debug("[GroovyScriptEngine] ClassLoader cache cleared.");
    }

    private static String stripDomain(String scriptPath) {
        String p = scriptPath.replace("\\", "/");
        return p.contains(":") ? p.substring(p.indexOf(":") + 1) : p;
    }

    private static GroovyClassLoader resolveClassLoader(String scriptPath) {
        File scriptFile = resolveScriptFile(scriptPath);
        String packRootKey = getPackRootKey(scriptFile, scriptPath);

        return LOADER_CACHE.computeIfAbsent(packRootKey, key -> {
            try {
                URL rootUrl = getPackRootUrl(scriptFile, scriptPath);
                NGTLog.debug("[GroovyScriptEngine] Creating ClassLoader for: " + rootUrl);

                GroovyClassLoader gcl = new GroovyClassLoader(
                        PARENT // port: 1.12.2 GroovyScriptEngine.class.getClassLoader(), see PARENT
                );
                gcl.addURL(rootUrl);

                final File rootDirFinal = ("file".equals(rootUrl.getProtocol())) ? new File(rootUrl.getPath()) : null;
                if (rootDirFinal != null) {
                    gcl.setResourceLoader(filename -> {
                        String relativePath = filename.replace('.', '/') + ".groovy";
                        File f = new File(rootDirFinal, relativePath);
                        NGTLog.debug("[GroovyScriptEngine] resourceLoader lookup: " + filename + " -> " + f.getAbsolutePath());
                        boolean exists = f.exists();
                        if (exists) {
                            try {
                                return f.toURI().toURL();
                            } catch (Exception e) {
                                return null;
                            }
                        }
                        return null;
                    });
                }

                return gcl;
            } catch (Exception e) {
                throw new RuntimeException("Failed to create GroovyClassLoader for: " + scriptPath, e);
            }
        });
    }

    private static File resolveScriptFile(String scriptPath) {
        String normalized = stripDomain(scriptPath);
        for (File f : ModelPackManager.INSTANCE.fileCache) {
            String absPath = f.getAbsolutePath().replace("\\", "/");
            if (absPath.endsWith(normalized)) {
                return f;
            }
        }
        throw new RuntimeException("Script file not found in fileCache: " + scriptPath);
    }

    private static URL getPackRootUrl(File scriptFile, String scriptPath) throws Exception {
        String absPath = scriptFile.getAbsolutePath().replace("\\", "/");
        String normalized = stripDomain(scriptPath);
        String scriptRelative = "assets/minecraft/" + normalized;
        int idx = absPath.indexOf(scriptRelative);
        if (idx < 0) {
            throw new RuntimeException("Cannot determine pack root from: " + absPath);
        }

        String suffix = NGTFileLoader.getArchiveSuffix(absPath);
        if (!suffix.isEmpty()) {
            String zipPath = NGTFileLoader.getArchivePath(absPath, suffix);
            String inZipRoot = absPath.substring(zipPath.length() + 1, idx + "assets/minecraft/".length());
            return new URL("jar:file:" + zipPath + "!/" + inZipRoot);
        } else {
            String rootPath = absPath.substring(0, idx) + "assets/minecraft/";
            File rootDir = new File(rootPath);

            if (!rootDir.exists() || !rootDir.isDirectory()) {
                NGTLog.debug("[GroovyScriptEngine] WARNING: computed pack root does not exist as directory: " + rootDir.getAbsolutePath());
            }
            String rawPath = rootDir.getAbsolutePath().replace(File.separatorChar, '/');
            if (!rawPath.startsWith("/")) {
                rawPath = "/" + rawPath;
            }
            if (!rawPath.endsWith("/")) {
                rawPath = rawPath + "/";
            }
            return new URL("file", "", rawPath);
        }
    }

    private static String getPackRootKey(File scriptFile, String scriptPath) {
        String absPath = scriptFile.getAbsolutePath().replace("\\", "/");
        String normalized = stripDomain(scriptPath);
        String scriptRelative = "assets/minecraft/" + normalized;
        int idx = absPath.indexOf(scriptRelative);
        if (idx < 0) return absPath;
        return absPath.substring(0, idx + "assets/minecraft/".length());
    }
}